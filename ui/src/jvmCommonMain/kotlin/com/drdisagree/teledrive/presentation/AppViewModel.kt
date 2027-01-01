package com.drdisagree.teledrive.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.logging.DebugLogRecorder
import com.drdisagree.teledrive.core.security.AppLockManager
import com.drdisagree.teledrive.core.transfer.MaintenanceScheduler
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.transfer.DamagedUploads
import com.drdisagree.teledrive.core.update.AppRelease
import com.drdisagree.teledrive.core.update.UpdateChecker
import com.drdisagree.teledrive.core.update.UpdateNotices
import com.drdisagree.teledrive.data.repository.LocalDataWiper
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.model.LayoutDensity
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import com.drdisagree.teledrive.presentation.platform.PowerSaveMonitor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(
    private val settingsRepository: SettingsRepository,
    private val telegramAuthRepository: TelegramAuthRepository,
    private val syncRepository: SyncRepository,
    private val backupRepository: BackupRepository,
    private val channelRepository: ChannelRepository,
    private val appLockManager: AppLockManager,
    private val localDataWiper: LocalDataWiper,
    private val updateChecker: UpdateChecker,
    private val damagedUploads: DamagedUploads,
    private val powerSaveMonitor: PowerSaveMonitor,
    private val updateNotices: UpdateNotices,
    private val maintenanceScheduler: MaintenanceScheduler,
    private val debugLogRecorder: DebugLogRecorder
) : ViewModel() {

    val damagedUploadNames: StateFlow<List<String>> = damagedUploads.pending

    private val _sessionBroken = MutableStateFlow(false)
    val sessionBroken: StateFlow<Boolean> = _sessionBroken.asStateFlow()

    private val _sessionRevoked = MutableStateFlow(false)
    val sessionRevoked: StateFlow<Boolean> = _sessionRevoked.asStateFlow()

    private val _driveMissing = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val driveMissing = _driveMissing.asSharedFlow()

    private val _pendingUpdate = MutableStateFlow<AppRelease?>(null)
    val pendingUpdate: StateFlow<AppRelease?> = _pendingUpdate.asStateFlow()

    @Volatile
    private var driveReady = false
    private var following: Job? = null
    private var updateCheckJob: Job? = null
    private val foregroundUpdateGate = ForegroundUpdateCheckGate()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val glassPaused: Flow<Boolean> = settingsRepository.preferences
        .map { it.liquidGlass && it.liquidGlassBatterySaver }
        .distinctUntilChanged()
        .flatMapLatest { watch -> if (watch) powerSaveMonitor.powerSaving else flowOf(false) }

    val uiState: StateFlow<AppUiState> = combine(
        settingsRepository.preferences,
        appLockManager.locked,
        appLockManager.initialized,
        glassPaused
    ) { prefs, locked, lockInitialized, paused ->
        AppUiState(
            loading = false,
            onboardingComplete = prefs.onboardingComplete,
            theme = prefs.theme,
            language = prefs.language,
            themeColor = prefs.themeColor,
            themeStyle = prefs.themeStyle,
            accentPreset = prefs.accentPreset,
            customAccentArgb = prefs.customAccentArgb,
            pureBlack = prefs.pureBlack,
            liquidGlass = prefs.liquidGlass && !paused,
            compactLayout = prefs.layoutDensity == LayoutDensity.COMPACT,
            // Fail closed until the first lock-state read resolves.
            locked = prefs.appLockEnabled && (!lockInitialized || locked)
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

    init {
        viewModelScope.launch {
            appLockManager.onAppStarted()
            backupRepository.refreshActiveSession()
            val started = telegramAuthRepository.startFromStoredCredentials()
            if (started is AppResult.Failure) _sessionBroken.value = true
        }
        if (!updateChecker.checkOnForeground) checkForUpdate()
        updateNotices.found
            .onEach { release -> _pendingUpdate.value = release }
            .launchIn(viewModelScope)
        telegramAuthRepository.sessionRevoked
            .onEach { if (uiState.value.onboardingComplete) _sessionRevoked.value = true }
            .launchIn(viewModelScope)
        combine(telegramAuthRepository.authState, uiState) { auth, ui ->
            !ui.loading && ui.onboardingComplete && auth == TelegramAuthState.WaitingForPhoneNumber
        }
            .filter { it }
            .onEach { _sessionRevoked.value = true }
            .launchIn(viewModelScope)
        combine(
            telegramAuthRepository.authState.map { it == TelegramAuthState.Ready },
            uiState.map { it.onboardingComplete }
        ) { ready, onboarded -> ready && onboarded }
            .distinctUntilChanged()
            .onEach { ready ->
                if (!ready) {
                    driveReady = false
                    stopFollowing()
                }
            }
            .filter { it }
            .onEach {
                channelRepository.refreshKnown()
                if (channelRepository.activeDriveMissing()) {
                    _driveMissing.tryEmit(Unit)
                    return@onEach
                }
                driveReady = true
                syncRepository.syncOnStart()
                catchUpBackup()
                viewModelScope.launch { syncRepository.catchUpWithRemote() }
                startFollowing()
            }
            .launchIn(viewModelScope)
    }

    /** Folders live with each drive, so the check has to ask every channel. */
    private suspend fun catchUpBackup() {
        if (!settingsRepository.preferences.first().autoBackupEnabled) return
        val channels = channelRepository.observeChannels().first()
        if (channels.all { it.backingUpFolders.isEmpty() }) return
        if (!backupRepository.canStartAutomaticBackup(BackupTrigger.SCHEDULED)) return
        backupRepository.startBackup(BackupTrigger.SCHEDULED)
    }

    fun onAppStopped() {
        appLockManager.onAppStopped()
        stopFollowing()
    }

    fun onAppStarted() {
        viewModelScope.launch { appLockManager.onAppStarted() }
        if (updateChecker.checkOnForeground) checkForUpdate()
        if (driveReady) {
            viewModelScope.launch { syncRepository.catchUpWithRemote() }
            startFollowing()
        }
    }

    private fun startFollowing() {
        if (following?.isActive == true) return
        following = viewModelScope.launch { syncRepository.followRemoteChanges() }
    }

    private fun stopFollowing() {
        following?.cancel()
        following = null
    }

    /**
     * Android checks whenever it enters the foreground, independently of the
     * daily background worker. A short per-process cooldown avoids duplicate
     * requests during quick app switches. Desktop keeps its daily check.
     */
    fun checkForUpdate(force: Boolean = false) {
        if (updateCheckJob?.isActive == true) return
        updateCheckJob = viewModelScope.launch {
            val prefs = settingsRepository.preferences.first()
            if (!prefs.onboardingComplete) return@launch
            if (!force && !prefs.updateCheckEnabled) return@launch

            if (updateChecker.checkOnForeground) {
                if (!force && _pendingUpdate.value != null) return@launch
                if (!foregroundUpdateGate.tryBegin(force)) return@launch
            } else {
                val elapsed = System.currentTimeMillis() - prefs.lastUpdateCheckAt
                if (!force && elapsed < UPDATE_CHECK_INTERVAL_MS) return@launch
            }

            settingsRepository.update { it.copy(lastUpdateCheckAt = System.currentTimeMillis()) }
            val release = updateChecker.newerRelease().getOrElse { return@launch }
            if (!force && release?.version == prefs.skippedUpdateVersion) return@launch
            _pendingUpdate.value = release
        }
    }

    fun resetSession() {
        viewModelScope.launch {
            withContext(NonCancellable) {
                maintenanceScheduler.cancelAutomaticWork()
                telegramAuthRepository.logout()
                localDataWiper.wipe()
                debugLogRecorder.clear()
                settingsRepository.clearTelegramCredentials()
                settingsRepository.update {
                    it.copy(
                        onboardingComplete = false,
                        autoBackupEnabled = false,
                        instantBackupEnabled = false,
                        encryptFiles = false,
                        keyBackupCreated = false,
                        storageChatId = null,
                        backupFolders = emptySet(),
                        debugLogging = false
                    )
                }
            }
            _sessionBroken.value = false
            _sessionRevoked.value = false
        }
    }

    fun dismissUpdate() {
        _pendingUpdate.value = null
    }

    fun dismissDamagedUploads() = damagedUploads.dismiss()

    fun unlock() = appLockManager.unlock()

    private companion object {
        const val UPDATE_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    }
}
