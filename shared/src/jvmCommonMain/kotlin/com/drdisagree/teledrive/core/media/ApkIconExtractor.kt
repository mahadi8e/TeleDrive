package com.drdisagree.teledrive.core.media

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal expect fun platformApkIconBytes(file: File): ByteArray?

object ApkIconExtractor {
    private const val MAX_ICON_BYTES = 2 * 1024 * 1024

    /**
     * The platform renders the true adaptive icon where it can; elsewhere the best-scoring image in
     * the archive stands in.
     */
    fun extractIconBytes(file: File): ByteArray? {
        if (!file.exists() || !file.isFile) return null
        platformApkIconBytes(file)?.takeIf { it.isNotEmpty() }?.let { return it }
        return zipEntryIconBytes(file)
    }

    private fun zipEntryIconBytes(file: File): ByteArray? = runCatching {
        ZipFile(file).use { zip ->
            var bestEntry: ZipEntry? = null
            var maxScore = -1L
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val name = entry.name.lowercase()
                val isImage = name.endsWith(".png") || name.endsWith(".webp") ||
                        name.endsWith(".jpg") || name.endsWith(".jpeg")
                if (!isImage || entry.size !in 1L..MAX_ICON_BYTES.toLong()) continue

                val priority = when {
                    name.contains("ic_launcher") -> 100
                    name.contains("app_icon") -> 50
                    name.contains("icon") -> 20
                    name.contains("res/mipmap") || name.contains("res/drawable") -> 10
                    else -> 1
                }
                val score = priority * 1_000_000L + entry.size
                if (score > maxScore) {
                    maxScore = score
                    bestEntry = entry
                }
            }
            bestEntry?.let { entry ->
                zip.getInputStream(entry).use { stream ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        require(output.size() + count <= MAX_ICON_BYTES)
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            }
        }
    }.getOrNull()
}
