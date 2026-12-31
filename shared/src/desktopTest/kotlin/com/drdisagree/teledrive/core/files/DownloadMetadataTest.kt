package com.drdisagree.teledrive.core.files

import java.io.File
import java.io.OutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadMetadataTest {
    private val writer = object : DownloadWriter {
        override fun write(fileName: String, mimeType: String, folderPath: String?,
            body: (OutputStream) -> Unit): String? = error("Not used")

        override fun openPartial(fileName: String, mimeType: String, folderPath: String?,
            token: String?): PartialDownload? = error("Not used")

        override fun freeBytes(folderPath: String?): Long? = null
    }

    @Test
    fun restoresOriginalModificationDateWithoutChangingBytes() {
        val file = File.createTempFile("download-metadata", ".jpg")
        try {
            val original = byteArrayOf(-1, -40, 69, 120, 105, 102, 1, 2, -1, -39)
            val originalDate = 1_600_000_000_000L
            file.writeBytes(original)
            writer.restoreOriginalMetadata(file.path, "image/jpeg", originalDate)
            assertEquals(originalDate, file.lastModified())
            assertArrayEquals(original, file.readBytes())
        } finally {
            file.delete()
        }
    }

    @Test
    fun unknownDateDoesNotOverwriteFileTimestamp() {
        val file = File.createTempFile("download-metadata", ".mp4")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            val before = file.lastModified()
            writer.restoreOriginalMetadata(file.path, "video/mp4", 0)
            assertEquals(before, file.lastModified())
        } finally {
            file.delete()
        }
    }
}
