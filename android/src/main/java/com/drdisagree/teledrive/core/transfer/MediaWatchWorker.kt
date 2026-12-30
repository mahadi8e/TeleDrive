package com.drdisagree.teledrive.core.transfer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/**
 * Only scans; the trigger belongs to MediaTriggerService, so a run can never cancel the work that
 * woke it.
 */
class MediaWatchWorker(
    appContext: Context,
    params: WorkerParameters,
    private val backupRepository: BackupRepository,
    private val telegramAuthRepository: TelegramAuthRepository,
    private val settingsRepository: SettingsRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = settingsRepository.preferences.first()
        SafeLog.d(
            TAG,
            "Media change seen: auto=${prefs.autoBackupEnabled} " +
                    "instant=${prefs.instantBackupEnabled} wifiOnly=${prefs.backupWifiOnly}"
        )
        if (!prefs.onboardingComplete || !prefs.autoBackupEnabled || !prefs.instantBackupEnabled) {
            return Result.success()
        }

        if (!backupRepository.canStartAutomaticBackup(BackupTrigger.AUTOMATIC)) return Result.success()
        val started = telegramAuthRepository.startFromStoredCredentials()
        if (started is AppResult.Failure) {
            return if (shouldRetryAutomaticBackup(started.error, runAttemptCount)) Result.retry() else Result.success()
        }
        if (started.getOrNull() != true) return Result.success()

        val ready = withTimeoutOrNull(AUTH_TIMEOUT_MS.milliseconds) {
            telegramAuthRepository.authState.first { it == TelegramAuthState.Ready }
        } != null
        if (!ready) {
            SafeLog.d(TAG, "Telegram not ready yet")
            return if (runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
        }

        val result = backupRepository.startBackup(BackupTrigger.AUTOMATIC)
        if (result is AppResult.Failure && shouldRetryAutomaticBackup(result.error, runAttemptCount)) {
            return Result.retry()
        }
        SafeLog.d(TAG, "Instant backup scan finished")

        return Result.success()
    }

    companion object {
        private const val TAG = "MediaWatchWorker"
        private const val AUTH_TIMEOUT_MS = 45_000L
        const val UNIQUE_NAME = "media_watch"
        private const val MAX_ATTEMPTS = 3
    }
}
