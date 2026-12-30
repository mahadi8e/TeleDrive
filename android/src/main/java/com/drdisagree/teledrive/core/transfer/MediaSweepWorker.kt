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
 * The system batches media trigger jobs and can drop a replaced one, so this hourly sweep also
 * re-arms the trigger.
 */
class MediaSweepWorker(
    appContext: Context,
    params: WorkerParameters,
    private val backupRepository: BackupRepository,
    private val telegramAuthRepository: TelegramAuthRepository,
    private val settingsRepository: SettingsRepository,
    private val mediaTriggerScheduler: MediaTriggerScheduler
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = settingsRepository.preferences.first()
        if (!prefs.onboardingComplete || !prefs.autoBackupEnabled || !prefs.instantBackupEnabled) {
            return Result.success()
        }

        mediaTriggerScheduler.schedule()

        if (!backupRepository.canStartAutomaticBackup(BackupTrigger.AUTOMATIC)) return Result.success()
        val started = telegramAuthRepository.startFromStoredCredentials()
        if (started is AppResult.Failure) {
            return if (shouldRetryAutomaticBackup(started.error, runAttemptCount)) Result.retry() else Result.success()
        }
        if (started.getOrNull() != true) return Result.success()

        val ready = withTimeoutOrNull(AUTH_TIMEOUT_MS.milliseconds) {
            telegramAuthRepository.authState.first { it == TelegramAuthState.Ready }
        } != null
        if (!ready) return if (runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()

        val result = backupRepository.startBackup(BackupTrigger.AUTOMATIC)
        if (result is AppResult.Failure && shouldRetryAutomaticBackup(result.error, runAttemptCount)) {
            return Result.retry()
        }
        SafeLog.d(TAG, "Hourly backup sweep finished")
        return Result.success()
    }

    companion object {
        private const val TAG = "MediaSweepWorker"
        private const val AUTH_TIMEOUT_MS = 45_000L
        const val UNIQUE_NAME = "media_sweep"
        private const val MAX_ATTEMPTS = 3
    }
}
