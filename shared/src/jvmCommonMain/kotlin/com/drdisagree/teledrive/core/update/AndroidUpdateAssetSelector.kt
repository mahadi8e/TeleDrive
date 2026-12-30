package com.drdisagree.teledrive.core.update

/** Reject missing, ambiguous, missing-integrity or non-official release assets. */
internal fun selectAndroidUpdateAsset(release: GitHubRelease): AndroidUpdateAsset? {
    if (release.draft || release.preRelease) return null
    val version = release.tag.removePrefix("v")
    if (!version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")) || release.tag != "v$version") return null
    val filename = "TeleDrive-$version-universal.apk"
    val asset = release.assets.singleOrNull { it.name == filename } ?: return null
    val expectedUrl = "${AppLinks.REPOSITORY}/releases/download/v$version/$filename"
    if (asset.downloadUrl != expectedUrl || asset.size !in 1L..AndroidUpdateAsset.MAX_BYTES) return null
    val digest = asset.digest ?: return null
    if (!digest.matches(Regex("sha256:[0-9a-fA-F]{64}"))) return null
    return AndroidUpdateAsset(version, expectedUrl, asset.size, digest.removePrefix("sha256:").lowercase())
}
