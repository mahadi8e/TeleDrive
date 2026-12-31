package com.drdisagree.teledrive.presentation.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.drdisagree.teledrive.BuildConfig
import com.drdisagree.teledrive.core.update.AndroidUpdateAsset
import com.drdisagree.teledrive.core.update.AppLinks
import com.drdisagree.teledrive.core.update.AppRelease
import com.drdisagree.teledrive.core.update.UpdateDownloadWorker
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The UI only controls a persisted, unique WorkManager request. */
class AndroidAppUpdateInstaller(private val context: Context) : AppUpdateInstaller {
    private val lock = Mutex()
    private val prefs = context.getSharedPreferences("app_update_download", Context.MODE_PRIVATE)
    private val workManager get() = WorkManager.getInstance(context)
    private val directory get() = File(context.filesDir, "app-updates")

    private data class Pending(val id: UUID, val asset: AndroidUpdateAsset)

    override suspend fun pendingRelease(): AppRelease? = withContext(Dispatchers.IO) {
        val pending = readPending() ?: return@withContext null
        val asset = pending.asset
        if (!newerThanInstalled(asset.version, BuildConfig.VERSION_NAME)) return@withContext null
        AppRelease(asset.version, prefs.getString("notes", "").orEmpty(), "${AppLinks.RELEASES}/tag/v${asset.version}", asset)
    }

    override suspend fun status(asset: AndroidUpdateAsset): UpdateDownloadState = withContext(Dispatchers.IO) {
        statusInternal(asset)
    }

    override suspend fun snapshot(asset: AndroidUpdateAsset): UpdateDownloadSnapshot = withContext(Dispatchers.IO) {
        val state = statusInternal(asset)
        val percent = when (state) {
            UpdateDownloadState.READY -> 100
            UpdateDownloadState.DOWNLOADING -> updateDownloadPercent(
                maxOf(apk(asset).length(), File(directory, "partial-${apk(asset).name}").length()),
                asset.sizeBytes
            )
            else -> null
        }
        UpdateDownloadSnapshot(state, percent)
    }

    private fun statusInternal(asset: AndroidUpdateAsset): UpdateDownloadState {
        val pending = readPending()?.takeIf { it.asset == asset } ?: return UpdateDownloadState.NOT_STARTED
        val state = workManager.getWorkInfoById(pending.id).get()?.state
        return classifyUpdateWork(state, apk(asset).isFile && apk(asset).length() == asset.sizeBytes)
    }

    override suspend fun start(asset: AndroidUpdateAsset): UpdateDownloadState = start(asset, "")

    // Once tapped, complete the enqueue even if the screen/activity closes immediately.
    override suspend fun start(asset: AndroidUpdateAsset, notes: String): UpdateDownloadState =
        withContext(NonCancellable + Dispatchers.IO) {
            lock.withLock {
                if (!validAsset(asset)) return@withLock UpdateDownloadState.FAILED
                try {
                    val current = statusInternal(asset)
                    if (current == UpdateDownloadState.DOWNLOADING || current == UpdateDownloadState.READY) {
                        if (notes.isNotBlank()) prefs.edit().putString("notes", notes).apply()
                        return@withLock current
                    }
                    readPending()?.takeIf { it.asset != asset }?.let { old ->
                        workManager.cancelWorkById(old.id).result.get()
                        apk(old.asset).delete()
                        File(directory, "partial-${apk(old.asset).name}").delete()
                    }
                    val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
                        .setInputData(UpdateDownloadWorker.input(asset))
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .keepResultsForAtLeast(7, TimeUnit.DAYS)
                        .build()
                    check(prefs.edit()
                        .putString("id", request.id.toString())
                        .putString("version", asset.version)
                        .putString("url", asset.downloadUrl)
                        .putLong("size", asset.sizeBytes)
                        .putString("sha256", asset.sha256)
                        .putString("notes", notes)
                        .commit())
                    workManager.enqueueUniqueWork(
                        UpdateDownloadWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request
                    ).result.get()
                    UpdateDownloadState.DOWNLOADING
                } catch (_: Exception) {
                    UpdateDownloadState.FAILED
                }
            }
        }

    override suspend fun install(asset: AndroidUpdateAsset): UpdateInstallResult {
        if (!validAsset(asset)) return UpdateInstallResult.FAILED
        try {
            if (status(asset) != UpdateDownloadState.READY) return UpdateInstallResult.FAILED
            if (!context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return UpdateInstallResult.PERMISSION_REQUIRED
            }
            // Recheck the private APK before handing it to Android.
            val verified = VerifiedUpdateDownloader(context).verifyExisting(asset)
            if (!verified) {
                withContext(Dispatchers.IO) { apk(asset).delete() }
                return UpdateInstallResult.FAILED
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk(asset))
            context.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
            return UpdateInstallResult.LAUNCHED
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return UpdateInstallResult.FAILED
        }
    }

    fun removeInstalledUpdate(version: String) {
        if (!version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+"))) return
        File(directory, "TeleDrive-$version-universal.apk").delete()
        val pending = readPending() ?: return
        if (!newerThanInstalled(pending.asset.version, version)) {
            workManager.cancelWorkById(pending.id)
            apk(pending.asset).delete()
            File(directory, "partial-${apk(pending.asset).name}").delete()
            prefs.edit().clear().apply()
        }
    }

    private fun readPending(): Pending? {
        val id = prefs.getString("id", null) ?: return null
        val version = prefs.getString("version", null) ?: return null
        val url = prefs.getString("url", null) ?: return null
        val sha = prefs.getString("sha256", null) ?: return null
        val asset = AndroidUpdateAsset(version, url, prefs.getLong("size", 0L), sha)
        if (!validAsset(asset)) return null
        return runCatching { Pending(UUID.fromString(id), asset) }.getOrNull()
    }

    private fun apk(asset: AndroidUpdateAsset) = File(directory, "TeleDrive-${asset.version}-universal.apk")

    private fun validAsset(asset: AndroidUpdateAsset): Boolean =
        asset.version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")) &&
            asset.sizeBytes in 1L..AndroidUpdateAsset.MAX_BYTES &&
            asset.sha256.matches(Regex("[0-9a-f]{64}")) &&
            asset.downloadUrl == "${AppLinks.REPOSITORY}/releases/download/v${asset.version}/TeleDrive-${asset.version}-universal.apk"

    private fun newerThanInstalled(candidate: String, installed: String): Boolean {
        val a = candidate.split('.').map { it.toLongOrNull() ?: return false }
        val b = installed.split('.').map { it.toLongOrNull() ?: return false }
        for (index in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(index) { 0L }
            val y = b.getOrElse(index) { 0L }
            if (x != y) return x > y
        }
        return false
    }
}

/** WorkManager may prune old successful work; the private, verified APK is retained. */
internal fun classifyUpdateWork(state: WorkInfo.State?, readyFile: Boolean): UpdateDownloadState = when {
    state == WorkInfo.State.SUCCEEDED || state == null ->
        if (readyFile) UpdateDownloadState.READY else UpdateDownloadState.NOT_STARTED
    state == WorkInfo.State.FAILED || state == WorkInfo.State.CANCELLED -> UpdateDownloadState.FAILED
    else -> UpdateDownloadState.DOWNLOADING
}

/** 100% is reserved for the verified, ready APK. */
internal fun updateDownloadPercent(bytes: Long, total: Long): Int? =
    if (total <= 0) null else (bytes.coerceIn(0, total) * 100 / total).toInt().coerceIn(0, 99)
