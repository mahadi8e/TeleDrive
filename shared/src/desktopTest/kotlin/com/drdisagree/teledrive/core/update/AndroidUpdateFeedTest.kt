package com.drdisagree.teledrive.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlinx.coroutines.CancellationException

class AndroidUpdateFeedTest {
    private val api = "https://api.github.com/repos/mahadi8e/TeleDrive/releases/latest"
    private val feed = """
        {"tag_name":"v1.8.10","html_url":"https://github.com/mahadi8e/TeleDrive/releases/tag/v1.8.10",
         "draft":false,"prerelease":false,"assets":[{"name":"TeleDrive-1.8.10-universal.apk",
         "browser_download_url":"https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.10/TeleDrive-1.8.10-universal.apk",
         "size":107000000,"digest":"sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}]}
    """.trimIndent()

    @Test fun releaseAssetAvoidsRestQuota() {
        val calls = mutableListOf<String>()
        val release = loadLatestRelease(true, api) {
            calls += it
            feed
        }
        assertEquals(listOf(AppLinks.ANDROID_UPDATE_ASSET_FEED), calls)
        assertEquals("v1.8.10", release.tag)
        assertEquals("1.8.10", selectAndroidUpdateAsset(release)?.version)
    }

    @Test fun fallsBackToPagesWhenAssetUnavailable() {
        val calls = mutableListOf<String>()
        val release = loadLatestRelease(true, api) {
            calls += it
            if (it == AppLinks.ANDROID_UPDATE_ASSET_FEED) error("HTTP 404")
            feed
        }
        assertEquals(listOf(AppLinks.ANDROID_UPDATE_ASSET_FEED, AppLinks.ANDROID_UPDATE_PAGES_FEED), calls)
        assertEquals("v1.8.10", release.tag)
    }

    @Test fun rejectsMalformedStaticSourcesThenUsesApi() {
        val calls = mutableListOf<String>()
        val release = loadLatestRelease(true, api) {
            calls += it
            when (it) {
                AppLinks.ANDROID_UPDATE_ASSET_FEED -> "not JSON"
                AppLinks.ANDROID_UPDATE_PAGES_FEED -> feed.replace("github.com/mahadi8e", "example.org/mahadi8e")
                else -> feed
            }
        }
        assertEquals(listOf(AppLinks.ANDROID_UPDATE_ASSET_FEED, AppLinks.ANDROID_UPDATE_PAGES_FEED, api), calls)
        assertEquals("v1.8.10", release.tag)
    }

    @Test fun rejectsDraftAndMissingDigest() {
        assertThrows(Exception::class.java) {
            loadLatestRelease(true, api) { feed.replace("\"draft\":false", "\"draft\":true") }
        }
        assertThrows(Exception::class.java) {
            loadLatestRelease(true, api) { feed.replace("sha256:", "md5:") }
        }
    }

    @Test fun desktopKeepsOriginalApi() {
        val calls = mutableListOf<String>()
        val release = loadLatestRelease(false, api) {
            calls += it
            """{"tag_name":"v2.0.0","html_url":"https://example.org/release"}"""
        }
        assertEquals(listOf(api), calls)
        assertEquals("v2.0.0", release.tag)
    }

    @Test fun cancellationDoesNotTryOtherSources() {
        var calls = 0
        assertThrows(CancellationException::class.java) {
            loadLatestRelease(true, api) {
                calls++
                throw CancellationException()
            }
        }
        assertEquals(1, calls)
    }
}
