package com.drdisagree.teledrive.presentation.preview

import java.io.File
import java.io.IOException

/** File metadata can be visible even when scoped storage denies opening its contents. */
internal object LocalMediaReadability {
    fun canOpen(
        file: File,
        probe: (File) -> Unit = { candidate -> candidate.inputStream().use { it.read() } }
    ): Boolean = try {
        if (!file.isFile) false else {
            probe(file)
            true
        }
    } catch (_: SecurityException) {
        false
    } catch (_: IOException) {
        false
    }
}
