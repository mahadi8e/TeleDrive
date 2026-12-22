package com.drdisagree.teledrive.core.transfer

import android.app.job.JobParameters
import android.app.job.JobService
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * JobScheduler directly with a fixed job id: WorkManager churns job ids on re-arm and loses
 * triggers. A stale trigger left over from when instant backup was on does nothing and
 * does not re-arm itself.
 */
class MediaTriggerService : JobService() {

    private val mediaTriggerScheduler: MediaTriggerScheduler by inject()
    private val settingsRepository: SettingsRepository by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        scope.launch {
            val prefs = settingsRepository.preferences.first()
            if (!prefs.onboardingComplete || !prefs.autoBackupEnabled ||
                !prefs.instantBackupEnabled
            ) {
                jobFinished(params, false)
                return@launch
            }
            SafeLog.d(TAG, "Media change reported")
            mediaTriggerScheduler.schedule()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (prefs.backupWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .setRequiresCharging(prefs.backupChargingOnly)
                .setRequiresBatteryNotLow(true)
                .build()
            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                MediaWatchWorker.UNIQUE_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<MediaWatchWorker>()
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
            )
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    private companion object {
        const val TAG = "MediaTriggerService"
    }
}
