package com.drdisagree.teledrive.presentation.preview

import com.drdisagree.teledrive.core.media.ApkIconExtractor
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal data class PackageMetadata(val name: String?, val packageName: String?, val version: String?)
internal expect fun platformPackageMetadata(file: File): PackageMetadata?
internal expect fun platformRawPreview(file: File): ByteArray?

internal object SplitPackagePreview {
    private const val BASE_LIMIT = 48L * 1024 * 1024
    private const val MAX_ENTRIES = 256
    private const val MANIFEST_LIMIT = 128 * 1024

    fun read(file: File): PreviewContent = runCatching {
        ZipFile(file).use { zip ->
            val apks = zip.entries().asSequence().filter {
                !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true)
            }.take(MAX_ENTRIES + 1).toList()
            require(apks.isNotEmpty()) { "No APK files in this package" }
            val manifest = runCatching {
                val entry = zip.getEntry("manifest.json") ?: return@runCatching null
                require(entry.size in 0L..MANIFEST_LIMIT.toLong())
                val bytes = zip.getInputStream(entry).use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        require(output.size() + read <= MANIFEST_LIMIT)
                        output.write(buffer, 0, read)
                    }
                    output.toByteArray()
                }
                Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
            }.getOrNull()
            fun field(key: String) = runCatching {
                manifest?.get(key)?.jsonPrimitive?.contentOrNull?.take(256)
            }.getOrNull()
            val base = apks.firstOrNull { it.name.substringAfterLast('/').equals("base.apk", true) }
                ?: apks.firstOrNull { it.name.substringAfterLast('/').equals("base-master.apk", true) }
                ?: apks.firstOrNull { it.name.substringAfterLast('/').equals(field("package_name") + ".apk", true) }
                ?: apks.singleOrNull()
            var metadata: PackageMetadata? = null
            var icon: ByteArray? = null
            if (base != null && base.size in 1L..BASE_LIMIT) {
                val temp = File.createTempFile("teledrive-preview-", ".apk")
                try {
                    zip.getInputStream(base).use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= BASE_LIMIT)
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                    metadata = platformPackageMetadata(temp)
                    icon = ApkIconExtractor.extractIconBytes(temp)?.takeIf { it.size <= 1024 * 1024 }
                } finally {
                    temp.delete()
                }
            }
            val details = buildString {
                appendLine(metadata?.name ?: field("name") ?: file.name)
                (metadata?.packageName ?: field("package_name"))?.let { appendLine("Package: $it") }
                (metadata?.version ?: field("version_name"))?.let { appendLine("Version: $it") }
                appendLine()
                appendLine("APK files (${if (apks.size > MAX_ENTRIES) "${MAX_ENTRIES}+" else apks.size}):")
                apks.take(MAX_ENTRIES).forEach { appendLine(it.name.take(512)) }
            }.trimEnd()
            PreviewContent.PackageInfo(icon, details)
        }
    }.getOrElse { PreviewContent.OpenExternally(file.absolutePath) }
}
