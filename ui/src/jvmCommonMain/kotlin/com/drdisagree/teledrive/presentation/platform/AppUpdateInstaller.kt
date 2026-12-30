package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf
import com.drdisagree.teledrive.core.update.AndroidUpdateAsset

interface AppUpdateInstaller {
    suspend fun download(asset: AndroidUpdateAsset, onProgress: (Long) -> Unit): String
    fun install(verifiedPath: String): UpdateInstallResult
}

enum class UpdateInstallResult { LAUNCHED, PERMISSION_REQUIRED, FAILED }

/** Desktop and previews keep the existing release-page action. */
val LocalAppUpdateInstaller = staticCompositionLocalOf<AppUpdateInstaller?> { null }
