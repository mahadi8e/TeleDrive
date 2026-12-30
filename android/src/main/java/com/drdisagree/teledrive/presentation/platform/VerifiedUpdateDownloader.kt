package com.drdisagree.teledrive.presentation.platform

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.drdisagree.teledrive.core.update.AndroidUpdateAsset
import com.drdisagree.teledrive.core.update.AppLinks
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Private, streamed download with strict release URL, checksum and signing validation. */
internal class VerifiedUpdateDownloader(private val context: Context) {
    private val directory get() = File(context.filesDir, "app-updates")

    suspend fun download(asset: AndroidUpdateAsset, onProgress: suspend (Long) -> Unit): String =
        withContext(Dispatchers.IO) {
            require(asset.version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")))
            require(asset.sizeBytes in 1L..AndroidUpdateAsset.MAX_BYTES)
            require(asset.sha256.matches(Regex("[0-9a-f]{64}")))
            val name = "TeleDrive-${asset.version}-universal.apk"
            require(asset.downloadUrl == "${AppLinks.REPOSITORY}/releases/download/v${asset.version}/$name")
            check(directory.isDirectory || directory.mkdirs())
            val part = File(directory, "partial-$name")
            val apk = File(directory, name)
            if (verifyFile(apk, asset)) {
                onProgress(asset.sizeBytes)
                return@withContext apk.absolutePath
            }
            apk.delete()
            if (part.length() == asset.sizeBytes) {
                if (verifyFile(part, asset)) {
                    check(part.renameTo(apk))
                    onProgress(asset.sizeBytes)
                    return@withContext apk.absolutePath
                }
                part.delete()
            } else if (part.length() > asset.sizeBytes) {
                part.delete()
            }
            check(directory.usableSpace + part.length() >= asset.sizeBytes + 16L * 1024 * 1024)
            try {
                var offset = part.length().coerceIn(0L, asset.sizeBytes)
                val connection = openOfficialDownload(asset.downloadUrl, offset)
                val digest = MessageDigest.getInstance("SHA-256")
                try {
                    if (connection.responseCode == HttpURLConnection.HTTP_PARTIAL) {
                        check(offset > 0)
                        check(connection.getHeaderField("Content-Range") ==
                            "bytes $offset-${asset.sizeBytes - 1}/${asset.sizeBytes}")
                        check(part.length() == offset)
                        part.inputStream().buffered().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                digest.update(buffer, 0, count)
                            }
                        }
                    } else {
                        // A server may ignore Range. Safely restart instead of appending.
                        offset = 0L
                    }
                    val announcedSize = connection.contentLengthLong
                    check(announcedSize < 0 || announcedSize == asset.sizeBytes - offset)
                    var done = offset
                    var lastUpdate = 0L
                    onProgress(done)
                    connection.inputStream.buffered().use { input ->
                        FileOutputStream(part, offset > 0).buffered().use { output ->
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
                                if (now - lastUpdate >= 1_000 || done == asset.sizeBytes) {
                                    lastUpdate = now
                                    onProgress(done)
                                }
                            }
                        }
                    }
                    if (done != asset.sizeBytes) throw IOException("Incomplete update download")
                } finally {
                    connection.disconnect()
                }
                ensureActive()
                check(digest.digest().hex() == asset.sha256) { "Update checksum mismatch" }
                verifyApk(part, asset.version)
                check(part.renameTo(apk))
                ensureActive()
                apk.absolutePath
            } catch (cancelled: CancellationException) {
                // A system interruption must not discard a resumable partial download.
                throw cancelled
            } catch (network: IOException) {
                throw network
            } catch (error: Throwable) {
                part.delete()
                apk.delete()
                throw error
            }
        }

    suspend fun verifyExisting(asset: AndroidUpdateAsset): Boolean = withContext(Dispatchers.IO) {
        verifyFile(File(directory, "TeleDrive-${asset.version}-universal.apk"), asset)
    }

    private suspend fun verifyFile(apk: File, asset: AndroidUpdateAsset): Boolean {
        if (!apk.isFile || apk.length() != asset.sizeBytes) return false
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            apk.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            check(digest.digest().hex() == asset.sha256)
            verifyApk(apk, asset.version)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private fun openOfficialDownload(address: String, offset: Long): HttpURLConnection {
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
                if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
            }
            try {
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL -> return connection
                    301, 302, 303, 307, 308 -> {
                        val redirect = connection.getHeaderField("Location") ?: error("Missing redirect")
                        url = URL(url, redirect)
                        connection.disconnect()
                    }
                    else -> if (code >= 500 || code == 429) throw IOException("Update download HTTP $code")
                            else error("Update download HTTP $code")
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

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private companion object {
        val OFFICIAL_HOSTS = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
    }
}
