package com.drdisagree.teledrive.presentation.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import com.drdisagree.teledrive.core.update.AndroidUpdateAsset
import com.drdisagree.teledrive.core.update.AppLinks
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Downloads only on request; no worker, wake lock, periodic polling or extra storage permission. */
class AndroidAppUpdateInstaller(private val context: Context) : AppUpdateInstaller {
    private val lock = Mutex()
    private val directory get() = File(context.cacheDir, "app-updates")
    @Volatile private var verifiedPath: String? = null

    override suspend fun download(asset: AndroidUpdateAsset, onProgress: (Long) -> Unit): String =
        lock.withLock {
            withContext(Dispatchers.IO) {
                require(asset.version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")))
                require(asset.sizeBytes in 1L..AndroidUpdateAsset.MAX_BYTES)
                require(asset.sha256.matches(Regex("[0-9a-f]{64}")))
                val name = "TeleDrive-${asset.version}-universal.apk"
                require(asset.downloadUrl == "${AppLinks.REPOSITORY}/releases/download/v${asset.version}/$name")
                check(directory.isDirectory || directory.mkdirs())
                verifiedPath = null
                val part = File(directory, "$name.part")
                val apk = File(directory, name)
                // Reuse an already downloaded APK, but validate its bytes and signer again.
                if (apk.isFile && apk.length() == asset.sizeBytes) {
                    val cached = runCatching {
                        val digest = MessageDigest.getInstance("SHA-256")
                        apk.inputStream().buffered().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                digest.update(buffer, 0, count)
                            }
                        }
                        check(digest.digest().hex() == asset.sha256)
                        verifyApk(apk, asset.version)
                    }
                    ensureActive()
                    if (cached.isSuccess) {
                        withContext(Dispatchers.Main) { onProgress(asset.sizeBytes) }
                        verifiedPath = apk.absolutePath
                        return@withContext apk.absolutePath
                    }
                }
                // Only the dedicated private update directory is cleaned, never user files.
                directory.listFiles()?.forEach { it.delete() }
                check(directory.usableSpace >= asset.sizeBytes + 16L * 1024 * 1024)
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val connection = openOfficialDownload(asset.downloadUrl)
                    try {
                        val announcedSize = connection.contentLengthLong
                        check(announcedSize < 0 || announcedSize == asset.sizeBytes)
                        var done = 0L
                        var lastUpdate = 0L
                        connection.inputStream.buffered().use { input ->
                            part.outputStream().buffered().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    done += count
                                    check(done <= asset.sizeBytes)
                                    output.write(buffer, 0, count)
                                    digest.update(buffer, 0, count)
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastUpdate >= 150 || done == asset.sizeBytes) {
                                        lastUpdate = now
                                        withContext(Dispatchers.Main) { onProgress(done) }
                                    }
                                }
                            }
                        }
                        check(done == asset.sizeBytes)
                    } finally {
                        connection.disconnect()
                    }
                    ensureActive()
                    val actual = digest.digest().hex()
                    check(actual == asset.sha256) { "Update checksum mismatch" }
                    check(part.renameTo(apk))
                    verifyApk(apk, asset.version)
                    ensureActive()
                    verifiedPath = apk.absolutePath
                    apk.absolutePath
                } catch (error: Throwable) {
                    part.delete()
                    apk.delete()
                    throw error
                }
            }
        }

    private fun openOfficialDownload(address: String): HttpURLConnection {
        var url = URL(address)
        repeat(6) {
            check(url.protocol == "https" && url.port in listOf(-1, 443) && url.userInfo == null)
            check(url.host.lowercase() in OFFICIAL_HOSTS)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "TeleDrive")
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> return connection
                    301, 302, 303, 307, 308 -> {
                        val redirect = connection.getHeaderField("Location") ?: error("Missing redirect")
                        url = URL(url, redirect)
                        connection.disconnect()
                    }
                    else -> error("Update download HTTP $code")
                }
            } catch (failure: Throwable) {
                connection.disconnect()
                throw failure
            }
        }
        error("Too many update redirects")
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(apk: File, version: String) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
                    else PackageManager.GET_SIGNATURES
        val candidate = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: error("Invalid APK")
        val installed = pm.getPackageInfo(context.packageName, flags)
        check(candidate.packageName == context.packageName)
        check(candidate.versionName == version)
        check(versionCode(candidate) > versionCode(installed))
        val expected = signerDigests(installed)
        check(expected.isNotEmpty() && signerDigests(candidate) == expected) { "Update signer mismatch" }
    }

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners
                         else info.signatures
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).hex()
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    override fun install(verifiedPath: String): UpdateInstallResult {
        if (verifiedPath != this.verifiedPath || !File(verifiedPath).isFile) return UpdateInstallResult.FAILED
        return runCatching {
            if (!context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                UpdateInstallResult.PERMISSION_REQUIRED
            } else {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(verifiedPath))
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
                UpdateInstallResult.LAUNCHED
            }
        }.getOrDefault(UpdateInstallResult.FAILED)
    }

    fun removeInstalledUpdate(version: String) {
        if (!version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+"))) return
        File(directory, "TeleDrive-$version-universal.apk").delete()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private companion object {
        val OFFICIAL_HOSTS = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
    }
}
