package com.drdisagree.teledrive.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.glass.GlassAlertDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.about_update_download
import com.drdisagree.teledrive.resources.about_update_from
import com.drdisagree.teledrive.resources.about_update_later
import com.drdisagree.teledrive.resources.about_update_title
import com.drdisagree.teledrive.core.update.AppRelease
import com.drdisagree.teledrive.presentation.common.MarkdownText
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.platform.LocalAppUpdateInstaller
import com.drdisagree.teledrive.presentation.platform.UpdateInstallResult
import com.drdisagree.teledrive.resources.about_update_install
import com.drdisagree.teledrive.resources.about_update_downloading
import com.drdisagree.teledrive.resources.about_update_verifying
import com.drdisagree.teledrive.resources.about_update_verified
import com.drdisagree.teledrive.resources.about_update_download_failed
import com.drdisagree.teledrive.resources.about_update_install_failed
import com.drdisagree.teledrive.resources.about_update_install_permission
import com.drdisagree.teledrive.resources.about_update_cancel_download
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    var downloading by remember(release) { mutableStateOf(false) }
    var downloaded by remember(release) { mutableLongStateOf(0L) }
    var readyPath by remember(release) { mutableStateOf<String?>(null) }
    var message by remember(release) { mutableStateOf<org.jetbrains.compose.resources.StringResource?>(null) }
    var job by remember(release) { mutableStateOf<Job?>(null) }

    val dismiss = {
        job?.cancel()
        onDismiss()
    }
    val downloadOrInstall: () -> Unit = {
        val path = readyPath
        if (installer == null || asset == null) {
            onDownload()
        } else if (path != null) {
            message = when (installer.install(path)) {
                UpdateInstallResult.LAUNCHED -> null
                UpdateInstallResult.PERMISSION_REQUIRED -> Res.string.about_update_install_permission
                UpdateInstallResult.FAILED -> {
                    readyPath = null
                    Res.string.about_update_install_failed
                }
            }
            // Keep the dialog available if installation is cancelled or permission is needed.
        } else if (!downloading) {
            downloading = true
            downloaded = 0L
            message = null
            job = scope.launch {
                try {
                    readyPath = installer.download(asset) { downloaded = it }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = Res.string.about_update_download_failed
                } finally {
                    downloading = false
                }
            }
        }
    }

    GlassAlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(Res.string.about_update_title, release.version)) },
        text = {
            FocusRingHost {
                Box {
                    val notesScroll = rememberScrollState()
                    Column(modifier = Modifier.verticalScroll(notesScroll)) {
                        Text(
                            text = stringResource(
                                Res.string.about_update_from,
                                currentVersion,
                                release.version
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (installer != null && asset != null) {
                            Spacer(Modifier.height(12.dp))
                            if (downloading) {
                                val fraction = (downloaded.toDouble() / asset.sizeBytes).toFloat().coerceIn(0f, 1f)
                                Text(
                                    if (downloaded == asset.sizeBytes) stringResource(Res.string.about_update_verifying)
                                    else "${stringResource(Res.string.about_update_downloading)} · ${(fraction * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                                Text(
                                    "${Formatters.bytes(downloaded)} / ${Formatters.bytes(asset.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else if (readyPath != null) {
                                Text(stringResource(Res.string.about_update_verified), style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Text(Formatters.bytes(asset.sizeBytes), style = MaterialTheme.typography.bodyMedium)
                            }
                            message?.let {
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (release.notes.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            MarkdownText(
                                text = release.notes,
                                onOpenUrl = onOpenUrl
                            )
                        }
                    }
                    VerticalScrollbar(notesScroll)
                }
            }
        },
        confirmButton = {
            FocusRingHost {
                Button(onClick = downloadOrInstall, enabled = !downloading, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(if (readyPath != null) Res.string.about_update_install else Res.string.about_update_download))
                }
            }
        },
        dismissButton = {
            FocusRingHost {
                OutlinedButton(onClick = dismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(if (downloading) Res.string.about_update_cancel_download else Res.string.about_update_later))
                }
            }
        }
    )
}
