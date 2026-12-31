package com.drdisagree.teledrive.core.telegram

import java.io.File

/** TDLib's completed flag is not proof that its local bytes still exist. */
internal fun completedPlaybackPath(path: String?, completed: Boolean, size: Long): String? {
    if (!completed || path.isNullOrEmpty()) return null
    val file = File(path)
    return path.takeIf { file.isFile && (size <= 0 || file.length() == size) }
}
