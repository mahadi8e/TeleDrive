package com.drdisagree.teledrive.core.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Only notifies; tapping opens the app, which checks again, so release notes never come from a
 * stale copy.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
    private val updateChecker: UpdateChecker,
    private val settingsRepository: SettingsRepository,
    private val notificationDispatcher: UpdateNotificationDispatcher
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = settingsRepository.preferences.first()
        if (!prefs.canPostUpdateNotifications) return Result.success()

        val release = updateChecker.newerRelease().getOrElse {
            return if (runAttemptCount == 0) Result.retry() else Result.success()
        }
        settingsRepository.update { it.copy(lastUpdateCheckAt = System.currentTimeMillis()) }
        notificationDispatcher.notifyIfNeeded(release)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "update-check"
    }
}
