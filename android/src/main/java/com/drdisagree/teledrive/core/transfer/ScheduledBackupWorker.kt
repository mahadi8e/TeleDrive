package com.drdisagree.teledrive.core.transfer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

class ScheduledBackupWorker(
    appContext: Context,
    params: WorkerParameters,
    private val backupRepository: BackupRepository,
    private val telegramAuthRepository: TelegramAuthRepository,
    private val settingsRepository: SettingsRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = settingsRepository.preferences.first()
        if (!prefs.onboardingComplete || !prefs.autoBackupEnabled ||
            prefs.backupIntervalHours <= 0
        ) {
            return Result.success()
        }

        if (!backupRepository.canStartAutomaticBackup(BackupTrigger.SCHEDULED)) return Result.success()
        val started = telegramAuthRepository.startFromStoredCredentials()
        if (started is AppResult.Failure) {
            return if (shouldRetryAutomaticBackup(started.error, runAttemptCount)) Result.retry() else Result.success()
        }
        if (started.getOrNull() != true) return Result.success()

        val ready = withTimeoutOrNull(AUTH_TIMEOUT_MS.milliseconds) {
            telegramAuthRepository.authState.first { it == TelegramAuthState.Ready }
        } != null
        if (!ready) {
            return if (runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
        }

        return when (val result = backupRepository.startBackup(BackupTrigger.SCHEDULED)) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure ->
                if (shouldRetryAutomaticBackup(result.error, runAttemptCount)) Result.retry() else Result.success()
        }
    }

    companion object {
        const val UNIQUE_NAME = "scheduled_backup"
        private const val AUTH_TIMEOUT_MS = 45_000L
        private const val MAX_ATTEMPTS = 3
    }
}
