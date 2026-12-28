package com.drdisagree.teledrive.presentation.preview

import io.github.yuroyami.archivekodec.ArchiveKodec
import io.github.yuroyami.archivekodec.archive.ArchiveFormat
import io.github.yuroyami.archivekodec.io.FileRandomAccessSource

internal object ArchiveListing {

    fun read(path: String): PreviewContent.Archive {
        val source = FileRandomAccessSource(path)
        try {
            val reader = ArchiveKodec.open(source)
            try {
                val listed = reader.entries().take(5001)
                require(listed.size <= 5000) { "Archive has too many entries for inline preview" }
                val entries = listed.map { entry ->
                    ArchiveEntry(
                        name = entry.name,
                        sizeBytes = entry.size,
                        compressedBytes = entry.compressedSize,
                        isDirectory = entry.isDirectory
                    )
                }
                return PreviewContent.Archive(entries, labelOf(reader.format))
            } finally {
                reader.close()
            }
        } finally {
            source.close()
        }
    }

    private fun labelOf(format: ArchiveFormat): String =
        if (format == ArchiveFormat.SEVEN_ZIP) "7Z" else format.name
}
