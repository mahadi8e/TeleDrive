package com.drdisagree.teledrive.core.transfer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import java.io.File
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * The WorkManager trigger covers the background but the system can hold it for minutes; this
 * catches a new shot at once while the app runs. The observer is only registered while
 * onboarding is complete and both automatic and instant backup are on, and scans are
 * coalesced to at most one per minute.
 */
class MediaStoreWatcher(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val backupRepository: Lazy<BackupRepository>,
    private val channels: Lazy<ChannelRepository>,
    private val maintenance: WorkMaintenanceScheduler
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val accessChanges = MutableStateFlow(0L)
    fun refreshAccess() = accessChanges.update { it + 1 }

    private var pending: Job? = null
    private val scanLock = Mutex()
    private var registered = false
    private var lastScanAt = 0L

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            pending?.cancel()
            pending = scope.launch {
                delay(SETTLE_MS)
                // The debounce job can be cancelled by the next media event; an active scan cannot.
                scope.launch { scanIfEnabled() }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun start() {
        scope.launch {
            settingsRepository.preferences
                .map { it.onboardingComplete && it.autoBackupEnabled }
                .distinctUntilChanged()
                .flatMapLatest { enabled ->
                    if (!enabled) flowOf(false)
                    else channels.value.observeChannels().combine(accessChanges) { drives, _ ->
                        drives.any { drive ->
                            drive.uploadModeReady &&
                                    drive.backingUpFolders.any { File(it).run { isDirectory && canRead() } }
                        }
                    }
                }
                .distinctUntilChanged()
                .combine(settingsRepository.preferences.map { it.instantBackupEnabled }.distinctUntilChanged()) {
                    active, instant -> active to instant
                }
                .collect { (active, instant) ->
                    val prefs = settingsRepository.preferences.first()
                    val eligible = active && prefs.onboardingComplete && prefs.autoBackupEnabled
                    maintenance.updateBackupTargets(eligible, prefs)
                    if (eligible && instant) register() else unregister()
                }
        }
    }

    @Synchronized
    private fun register() {
        if (registered) return
        runCatching {
            for (collection in WATCHED) {
                context.contentResolver.registerContentObserver(collection, true, observer)
            }
            registered = true
        }.onFailure {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
            SafeLog.w(TAG, "Could not watch MediaStore", it)
        }
    }

    @Synchronized
    private fun unregister() {
        pending?.cancel()
        if (!registered) return
        runCatching { context.contentResolver.unregisterContentObserver(observer) }
        registered = false
    }

    private suspend fun scanIfEnabled() {
        if (!scanLock.tryLock()) return
        try {
            val prefs = settingsRepository.preferences.first()
            if (!prefs.onboardingComplete || !prefs.autoBackupEnabled ||
                !prefs.instantBackupEnabled
            ) return
            val now = System.currentTimeMillis()
            if (now - lastScanAt < MIN_SCAN_INTERVAL_MS) return
            if (!backupRepository.value.canStartAutomaticBackup(BackupTrigger.AUTOMATIC)) return
            lastScanAt = now
            backupRepository.value.startBackup(BackupTrigger.AUTOMATIC)
        } finally {
            scanLock.unlock()
        }
    }

    private companion object {
        const val TAG = "MediaStoreWatcher"

        /** One capture writes several rows, so let them settle before scanning. */
        const val SETTLE_MS = 2_000L
        const val MIN_SCAN_INTERVAL_MS = 60_000L

        val WATCHED = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
    }
}
