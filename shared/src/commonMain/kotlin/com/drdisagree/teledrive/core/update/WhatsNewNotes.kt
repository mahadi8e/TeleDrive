package com.drdisagree.teledrive.core.update

/** Show changes, not installation instructions or technical APK verification metadata. */
fun whatsNewNotes(notes: String): String {
    val technicalHeading = Regex("^#{1,6}\\s+(updating|installation|verification|checksums?|build verification)(?:\\s.*)?$", RegexOption.IGNORE_CASE)
    val changesHeading = Regex("^#{1,6}\\s+(what['’]s new|changes|changelog|release notes)\\s*$", RegexOption.IGNORE_CASE)
    return notes.lineSequence()
        .takeWhile { !technicalHeading.matches(it.trim()) }
        .filterNot { changesHeading.matches(it.trim()) }
        .joinToString("\n").trim()
}

/** Keep the current changelog available even when no update is pending or the device is offline. */
fun selectWhatsNewRelease(available: AppRelease?, pending: AppRelease?, installed: AppRelease): AppRelease =
    available ?: pending ?: installed
