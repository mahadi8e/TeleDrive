package com.drdisagree.teledrive.presentation.preview

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import java.io.File

@Suppress("DiscouragedPrivateApi")
internal actual fun platformPackageMetadata(file: File): PackageMetadata? = runCatching {
    val context = Class.forName("android.app.ActivityThread").getMethod("currentApplication")
        .invoke(null) as? Context ?: return null
    val manager = context.packageManager
    val info = manager.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
    val app = info.applicationInfo
    app?.sourceDir = file.absolutePath
    app?.publicSourceDir = file.absolutePath
    PackageMetadata(app?.loadLabel(manager)?.toString(), info.packageName, info.versionName)
}.getOrNull()

internal actual fun platformRawPreview(file: File): ByteArray? = runCatching {
    ExifInterface(file).thumbnail?.takeIf { it.size <= 4 * 1024 * 1024 }
}.getOrNull()
