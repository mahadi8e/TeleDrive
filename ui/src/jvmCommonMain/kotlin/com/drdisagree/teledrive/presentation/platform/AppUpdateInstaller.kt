package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf
import com.drdisagree.teledrive.core.update.AndroidUpdateAsset
import com.drdisagree.teledrive.core.update.AppRelease

interface AppUpdateInstaller {
    suspend fun pendingRelease(): AppRelease?
    suspend fun status(asset: AndroidUpdateAsset): UpdateDownloadState
    suspend fun start(asset: AndroidUpdateAsset): UpdateDownloadState
    suspend fun install(asset: AndroidUpdateAsset): UpdateInstallResult
}

enum class UpdateDownloadState { NOT_STARTED, DOWNLOADING, READY, FAILED }

enum class UpdateInstallResult { LAUNCHED, PERMISSION_REQUIRED, FAILED }

/** Desktop and previews keep the existing release-page action. */
val LocalAppUpdateInstaller = staticCompositionLocalOf<AppUpdateInstaller?> { null }
