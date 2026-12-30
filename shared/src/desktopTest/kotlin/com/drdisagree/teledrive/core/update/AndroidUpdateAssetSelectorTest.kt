package com.drdisagree.teledrive.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AndroidUpdateAssetSelectorTest {
    private val url = "${AppLinks.REPOSITORY}/releases/download/v1.9.0/TeleDrive-1.9.0-universal.apk"
    private val apk = GitHubAsset("TeleDrive-1.9.0-universal.apk", url, 107_000_000, "sha256:${"a".repeat(64)}")
    private val release = GitHubRelease("v1.9.0", "${AppLinks.RELEASES}/tag/v1.9.0", assets = listOf(apk))

    @Test fun selectsOfficialUniversalApkWithDigest() {
        val result = selectAndroidUpdateAsset(release)!!
        assertEquals("1.9.0", result.version)
        assertEquals(url, result.downloadUrl)
        assertEquals(107_000_000L, result.sizeBytes)
        assertEquals("a".repeat(64), result.sha256)
    }

    @Test fun rejectsUnofficialOrAmbiguousAssets() {
        assertNull(selectAndroidUpdateAsset(release.copy(assets = listOf(apk.copy(downloadUrl = "https://example.com/update.apk")))))
        assertNull(selectAndroidUpdateAsset(release.copy(assets = listOf(apk, apk))))
        assertNull(selectAndroidUpdateAsset(release.copy(assets = listOf(apk.copy(name = "TeleDrive-1.9.0-arm64.apk")))))
    }

    @Test fun rejectsMissingOrInvalidIntegrityInformation() {
        for (digest in listOf(null, "", "sha256:bad", "md5:${"a".repeat(64)}")) {
            assertNull(selectAndroidUpdateAsset(release.copy(assets = listOf(apk.copy(digest = digest)))))
        }
        for (size in listOf(0L, -1L, AndroidUpdateAsset.MAX_BYTES + 1)) {
            assertNull(selectAndroidUpdateAsset(release.copy(assets = listOf(apk.copy(size = size)))))
        }
    }

    @Test fun rejectsDraftPrereleaseAndInvalidTag() {
        assertNull(selectAndroidUpdateAsset(release.copy(draft = true)))
        assertNull(selectAndroidUpdateAsset(release.copy(preRelease = true)))
        assertNull(selectAndroidUpdateAsset(release.copy(tag = "v1.9.0-beta")))
        assertNull(selectAndroidUpdateAsset(release.copy(tag = "v../1.9.0")))
    }
}
