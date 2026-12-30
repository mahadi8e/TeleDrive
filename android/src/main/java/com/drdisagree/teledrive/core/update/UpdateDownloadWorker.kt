package com.drdisagree.teledrive.core.update

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.core.common.AppNotifications
import com.drdisagree.teledrive.presentation.platform.VerifiedUpdateDownloader
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** One user-initiated download; WorkManager owns its lifetime, not the update dialog. */
class UpdateDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
    private val appNotifications: AppNotifications
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val asset = inputData.toUpdateAsset() ?: return Result.failure()
        return try {
            appNotifications.createChannels()
            var foreground = showForeground(getForegroundInfo())
            var lastPercent = -1
            VerifiedUpdateDownloader(applicationContext).download(asset) { bytes ->
                val percent = (bytes * 100 / asset.sizeBytes).toInt().coerceIn(0, 100)
                if (foreground && percent != lastPercent) {
                    lastPercent = percent
                    foreground = showForeground(notification(percent))
                }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        } catch (_: Exception) {
            Result.failure()
        }
    }

    // An OEM may temporarily disallow starting the foreground service. The persisted
    // Worker can still run as a normal constrained job rather than losing the request.
    private suspend fun showForeground(info: ForegroundInfo): Boolean {
        return try {
            setForeground(info)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // WorkManager still owns the job and its constraints.
            false
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = notification(null)

    private fun notification(percent: Int?): ForegroundInfo {
        val n = NotificationCompat.Builder(applicationContext, AppNotifications.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(applicationContext.getString(R.string.notification_downloading_one))
            .setContentText("TeleDrive " + inputData.getString(KEY_VERSION).orEmpty())
            .setContentIntent(appNotifications.screenIntent(AppNotifications.DESTINATION_UPDATE, 108))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent ?: 0, percent == null)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(1008, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(1008, n)
    }

    companion object {
        const val UNIQUE_NAME = "app_update_download"
        const val KEY_VERSION = "version"
        const val KEY_URL = "url"
        const val KEY_SIZE = "size"
        const val KEY_SHA256 = "sha256"

        fun input(asset: AndroidUpdateAsset): Data = Data.Builder()
            .putString(KEY_VERSION, asset.version)
            .putString(KEY_URL, asset.downloadUrl)
            .putLong(KEY_SIZE, asset.sizeBytes)
            .putString(KEY_SHA256, asset.sha256)
            .build()

        private fun Data.toUpdateAsset(): AndroidUpdateAsset? {
            val version = getString(KEY_VERSION) ?: return null
            val url = getString(KEY_URL) ?: return null
            val size = getLong(KEY_SIZE, 0)
            val sha = getString(KEY_SHA256) ?: return null
            if (size !in 1L..AndroidUpdateAsset.MAX_BYTES) return null
            return AndroidUpdateAsset(version, url, size, sha)
        }
    }
}
