package com.drdisagree.teledrive.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.drdisagree.teledrive.core.update.AndroidUpdateAsset
import com.drdisagree.teledrive.core.update.AppRelease
import com.drdisagree.teledrive.presentation.common.MarkdownText
import com.drdisagree.teledrive.presentation.components.glass.GlassAlertDialog
import com.drdisagree.teledrive.presentation.platform.AppUpdateInstaller
import com.drdisagree.teledrive.presentation.platform.LocalAppUpdateInstaller
import com.drdisagree.teledrive.presentation.platform.UpdateDownloadState
import com.drdisagree.teledrive.presentation.platform.UpdateInstallResult
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.about_update_download
import com.drdisagree.teledrive.resources.about_update_download_failed
import com.drdisagree.teledrive.resources.about_update_downloading
import com.drdisagree.teledrive.resources.about_update_from
import com.drdisagree.teledrive.resources.about_update_install
import com.drdisagree.teledrive.resources.about_update_install_failed
import com.drdisagree.teledrive.resources.about_update_install_permission
import com.drdisagree.teledrive.resources.about_update_later
import com.drdisagree.teledrive.resources.about_update_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun UpdateDialog(
    release: AppRelease,
    currentVersion: String,
    onOpenUrl: (String) -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val installer = LocalAppUpdateInstaller.current
    val asset = release.androidApk
    if (installer != null) {
        if (asset != null) {
            AndroidUpdateDialog(installer, asset, onDismiss)
        } else {
            GlassAlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(Res.string.about_update_title, release.version)) },
                confirmButton = {
                    Button(onClick = onDownload, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(Res.string.about_update_download))
                    }
                }
            )
        }
        return
    }

    // Keep the existing release-page flow on desktop or if an APK has no verified metadata.
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.about_update_title, release.version)) },
        text = {
            FocusRingHost {
                Box {
                    val notesScroll = rememberScrollState()
                    Column(modifier = Modifier.verticalScroll(notesScroll)) {
                        Text(
                            text = stringResource(Res.string.about_update_from, currentVersion, release.version),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (release.notes.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            MarkdownText(text = release.notes, onOpenUrl = onOpenUrl)
                        }
                    }
                    VerticalScrollbar(notesScroll)
                }
            }
        },
        confirmButton = {
            FocusRingHost {
                Button(onClick = onDownload, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.about_update_download))
                }
            }
        },
        dismissButton = {
            FocusRingHost {
                OutlinedButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.about_update_later))
                }
            }
        }
    )
}

@Composable
private fun AndroidUpdateDialog(
    installer: AppUpdateInstaller,
    asset: AndroidUpdateAsset,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var state by remember(asset) { mutableStateOf<UpdateDownloadState?>(null) }
    var busy by remember(asset) { mutableStateOf(false) }
    var message by remember(asset) { mutableStateOf<StringResource?>(null) }
    var refresh by remember(asset) { mutableIntStateOf(0) }

    // Observe only while the dialog is visible and the app is in the foreground.
    LaunchedEffect(installer, asset, refresh, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                state = try {
                    installer.status(asset)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    UpdateDownloadState.FAILED
                }
                if (state == UpdateDownloadState.DOWNLOADING) delay(1_000)
            } while (state == UpdateDownloadState.DOWNLOADING)
        }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss, // Dismissal never cancels the WorkManager request.
        title = { Text(stringResource(Res.string.about_update_title, asset.version)) },
        text = if (message != null) {
            { message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) } }
        } else null,
        confirmButton = {
            FocusRingHost {
                Button(
                    onClick = {
                        busy = true
                        message = null
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            try {
                                if (state == UpdateDownloadState.READY) {
                                    message = when (installer.install(asset)) {
                                        UpdateInstallResult.LAUNCHED -> null
                                        UpdateInstallResult.PERMISSION_REQUIRED -> Res.string.about_update_install_permission
                                        UpdateInstallResult.FAILED -> Res.string.about_update_install_failed
                                    }
                                } else {
                                    state = installer.start(asset)
                                    if (state == UpdateDownloadState.FAILED) {
                                        message = Res.string.about_update_download_failed
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                message = Res.string.about_update_download_failed
                            } finally {
                                busy = false
                                refresh++
                            }
                        }
                    },
                    enabled = !busy && state != null && state != UpdateDownloadState.DOWNLOADING,
                    shapes = ButtonDefaults.shapes()
                ) {
                    val label = when (state) {
                        UpdateDownloadState.READY -> Res.string.about_update_install
                        UpdateDownloadState.DOWNLOADING -> Res.string.about_update_downloading
                        else -> Res.string.about_update_download
                    }
                    Text(stringResource(label))
                }
            }
        }
    )
}
