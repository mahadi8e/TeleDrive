package com.drdisagree.teledrive.core.update

import com.drdisagree.teledrive.core.common.SafeLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * An anonymous read of a public endpoint, so a check reveals no more than visiting the releases
 * page.
 */
class UpdateChecker(
    private val currentVersion: String,
    // Desktop keeps its own release feed. Android supplies the TeleDrive project.
    private val project: String = "Mahmud0808/TeleDrive",
    val checkOnForeground: Boolean = false
) {
    private val releasesUrl = "https://api.github.com/repos/$project/releases/latest"


    suspend fun newerRelease(): Result<AppRelease?> = withContext(Dispatchers.IO) {
        val release = runCatching {
            loadLatestRelease(project.equals(AppLinks.ANDROID_PROJECT, ignoreCase = true), releasesUrl, ::fetchLatest)
        }.getOrElse {
            if (it is CancellationException) throw it
            SafeLog.w(TAG, "Update check failed", it)
            return@withContext Result.failure(it)
        }

        if (release.draft || release.preRelease) return@withContext Result.success(null)
        val latest = release.tag.removePrefix("v").trim()
        if (!isNewer(latest, currentVersion)) return@withContext Result.success(null)

        Result.success(
            AppRelease(
                version = latest,
                notes = release.body.orEmpty().trim(),
                pageUrl = release.pageUrl,
                androidApk = if (project.equals(AppLinks.ANDROID_PROJECT, ignoreCase = true)) {
                    selectAndroidUpdateAsset(release)
                } else null
            )
        )
    }

    private fun fetchLatest(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                error("HTTP ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { reader ->
                val body = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    check(body.length + count <= MAX_FEED_CHARS) { "Update response too large" }
                    body.append(buffer, 0, count)
                }
                body.toString()
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Compares dotted numbers so 1.10 counts as newer than 1.9. */
    private fun isNewer(candidate: String, current: String): Boolean {
        val left = candidate.numbers()
        val right = current.removePrefix("v").numbers()
        if (left.isEmpty()) return false
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun String.numbers(): List<Int> = split('.', '-', '_')
        .mapNotNull { part -> part.takeWhile(Char::isDigit).toIntOrNull() }

    private companion object {
        const val TAG = "UpdateChecker"
        const val USER_AGENT = "TeleDrive"
        const val TIMEOUT_MS = 15_000
        const val MAX_FEED_CHARS = 512 * 1024
    }
}

/** Android prefers public CDN files, which do not use the anonymous REST API quota.
 * A valid current release is authoritative; do not waste requests on additional sources.
 * Desktop keeps its existing upstream API.
 */
internal fun loadLatestRelease(
    android: Boolean,
    apiUrl: String,
    fetch: (String) -> String
): GitHubRelease {
    val json = Json { ignoreUnknownKeys = true }
    val sources = if (android) listOf(
        AppLinks.ANDROID_UPDATE_ASSET_FEED,
        AppLinks.ANDROID_UPDATE_PAGES_FEED,
        apiUrl
    ) else listOf(apiUrl)
    var failure: Throwable? = null
    for (source in sources) {
        try {
            val release = json.decodeFromString(GitHubRelease.serializer(), fetch(source))
            if (android) {
                check(selectAndroidUpdateAsset(release) != null) { "Invalid Android update release" }
                check(release.pageUrl == AppLinks.RELEASES + "/tag/" + release.tag) { "Invalid Android release page" }
            }
            return release
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e
        }
    }
    throw failure ?: IllegalStateException("No update source available")
}
