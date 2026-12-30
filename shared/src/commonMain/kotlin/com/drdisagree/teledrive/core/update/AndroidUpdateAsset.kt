package com.drdisagree.teledrive.core.update

/** A single release APK selected from the official Android release feed. */
data class AndroidUpdateAsset(
    val version: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String
) {
    companion object {
        const val MAX_BYTES = 500L * 1024 * 1024
    }
}
