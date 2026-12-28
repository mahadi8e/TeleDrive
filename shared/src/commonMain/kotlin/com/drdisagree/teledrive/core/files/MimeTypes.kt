package com.drdisagree.teledrive.core.files

object MimeTypes {

    const val GENERIC = "application/octet-stream"

    val byExtension: Map<String, String> = mapOf(
        "ts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "mts" to "video/mp2t",
        "m2t" to "video/mp2t",
        "avi" to "video/x-msvideo",
        "wmv" to "video/x-ms-wmv",
        "flv" to "video/x-flv",
        "f4v" to "video/x-f4v",
        "asf" to "video/x-ms-asf",
        "vob" to "video/mpeg",
        "3gp" to "video/3gpp",
        "3g2" to "video/3gpp2",
        "mkv" to "video/x-matroska",
        "mka" to "audio/x-matroska",
        "wma" to "audio/x-ms-wma",
        "amr" to "audio/amr",
        "mid" to "audio/midi",
        "midi" to "audio/midi",
        "aif" to "audio/aiff",
        "aiff" to "audio/aiff",
        "m4b" to "audio/mp4",
        "flac" to "audio/flac",
        "opus" to "audio/opus",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "md" to "text/markdown",
        "json" to "application/json",
        "yml" to "application/yaml",
        "yaml" to "application/yaml",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "apk" to "application/vnd.android.package-archive",
        "apks" to "application/zip",
        "xapk" to "application/zip",
        "apkm" to "application/zip",
        "svg" to "image/svg+xml",
        "tif" to "image/tiff",
        "tiff" to "image/tiff",
        "dng" to "image/x-adobe-dng",
        "cr2" to "image/x-canon-cr2",
        "cr3" to "image/x-canon-cr3",
        "nef" to "image/x-nikon-nef",
        "arw" to "image/x-sony-arw",
        "raf" to "image/x-fuji-raf",
        "rw2" to "image/x-panasonic-rw2",
        "orf" to "image/x-olympus-orf",
        "pef" to "image/x-pentax-pef",
        "raw" to "image/x-raw",
        "cbz" to "application/vnd.comicbook+zip",
        "cbr" to "application/vnd.comicbook-rar",
        "cb7" to "application/x-7z-compressed",
        "tgz" to "application/gzip",
        "bz2" to "application/x-bzip2",
        "tbz2" to "application/x-bzip2",
        "xz" to "application/x-xz",
        "txz" to "application/x-xz",
        "zst" to "application/zstd"
    )

    fun fromFileName(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) return GENERIC
        return byExtension[extension] ?: platformMimeTypeFromExtension(extension) ?: GENERIC
    }

    fun effective(mimeType: String?, fileName: String): String =
        mimeType?.takeIf { it.isNotBlank() && it != GENERIC } ?: fromFileName(fileName)

    fun isImage(mimeType: String): Boolean = mimeType.startsWith("image/")

    fun isVideo(mimeType: String): Boolean = mimeType.startsWith("video/")

    fun isAudio(mimeType: String): Boolean = mimeType.startsWith("audio/")

    fun isPdf(mimeType: String): Boolean = mimeType == "application/pdf"

    fun isMarkdown(mimeType: String): Boolean = mimeType == "text/markdown"

    fun isApk(mimeType: String, fileName: String? = null): Boolean =
        mimeType == "application/vnd.android.package-archive" ||
                fileName?.lowercase()?.endsWith(".apk") == true

    fun isText(mimeType: String): Boolean =
        mimeType.startsWith("text/") ||
                mimeType == "application/json" ||
                mimeType == "application/xml" ||
                mimeType == "application/yaml"

    private val textExtensions = setOf(
        "txt", "text", "md", "markdown", "log", "ini", "conf", "cfg", "toml", "env", "properties",
        "json", "jsonc", "xml", "yaml", "yml", "html", "htm", "css", "scss", "less", "js", "mjs",
        "cjs", "jsx", "tsx", "dart", "py", "java", "kt", "kts", "swift", "c", "h", "cpp", "hpp",
        "cc", "cs", "go", "rs", "rb", "php", "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1",
        "sql", "srt", "vtt", "ass", "gradle", "lua", "r", "tex", "pl", "scala", "groovy", "vue",
        "svelte", "proto", "graphql", "gql", "dockerfile", "makefile", "cmake", "nfo", "diff", "patch"
    )

    fun isTextName(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").lowercase() in textExtensions ||
                fileName.lowercase() in setOf("dockerfile", "makefile", "license", "readme")

    fun isSplitPackage(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").lowercase() in setOf("apks", "xapk", "apkm")

    fun isRawImageName(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").lowercase() in setOf("tif", "tiff", "dng", "cr2", "cr3", "nef", "arw", "raf", "rw2", "orf", "pef", "raw")

    fun isArchive(mimeType: String, fileName: String? = null): Boolean = mimeType in setOf(
        "application/zip",
        "application/x-7z-compressed",
        "application/vnd.rar",
        "application/x-tar",
        "application/gzip", "application/x-gzip", "application/x-zip-compressed",
        "application/x-rar-compressed", "application/x-bzip2", "application/x-xz",
        "application/zstd", "application/x-zstd", "application/vnd.comicbook+zip",
        "application/vnd.comicbook-rar"
    ) || fileName?.substringAfterLast('.', "")?.lowercase() in setOf(
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "zst", "cbz", "cbr", "cb7"
    )
}
