package com.drdisagree.teledrive.core.transfer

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

/**
 * The WorkManager trigger covers the background but the system can hold it for minutes; this
 * catches a new shot at once while the app runs. The observer is only registered while
 * onboarding is complete and both automatic and instant backup are on, and scans are
 * coalesced to at most one per minute.
 */
class MediaStoreWatcher(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val backupRepository: Lazy<BackupRepository>
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null
    private var registered = false
    private var lastScanAt = 0L

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            pending?.cancel()
            pending = scope.launch {
                delay(SETTLE_MS)
                scanIfEnabled()
            }
        }
    }

    fun start() {
        scope.launch {
            settingsRepository.preferences
                .map { it.onboardingComplete && it.autoBackupEnabled && it.instantBackupEnabled }
                .distinctUntilChanged()
                .collect { enabled -> if (enabled) register() else unregister() }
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
        }.onFailure { SafeLog.w(TAG, "Could not watch MediaStore", it) }
    }

    @Synchronized
    private fun unregister() {
        pending?.cancel()
        if (!registered) return
        runCatching { context.contentResolver.unregisterContentObserver(observer) }
        registered = false
    }

    private suspend fun scanIfEnabled() {
        val prefs = settingsRepository.preferences.first()
        if (!prefs.onboardingComplete || !prefs.autoBackupEnabled ||
            !prefs.instantBackupEnabled
        ) {
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastScanAt < MIN_SCAN_INTERVAL_MS) return
        lastScanAt = now
        SafeLog.d(TAG, "New media seen while running, scanning")
        backupRepository.value.startBackup(BackupTrigger.AUTOMATIC)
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
