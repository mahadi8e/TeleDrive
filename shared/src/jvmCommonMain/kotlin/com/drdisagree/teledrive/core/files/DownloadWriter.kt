package com.drdisagree.teledrive.core.files

import java.io.File
import java.io.OutputStream

interface DownloadWriter {

    fun write(
        fileName: String,
        mimeType: String,
        folderPath: String? = null,
        body: (OutputStream) -> Unit
    ): String?

    fun openPartial(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        token: String?
    ): PartialDownload?

    fun freeBytes(folderPath: String?): Long?

    fun findCopy(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = null

    /**
     * The original embedded metadata is already in the copied bytes. Restore the filesystem
     * modification time separately, without rewriting the content or failing a valid download
     * on filesystems that do not allow timestamp changes.
     */
    fun restoreOriginalMetadata(path: String, mimeType: String, modifiedAt: Long) {
        if (modifiedAt <= 0L) return
        runCatching {
            File(path).takeIf { it.isFile }?.setLastModified(modifiedAt)
        }
    }

    fun downloadRoot(): File? = null
}
