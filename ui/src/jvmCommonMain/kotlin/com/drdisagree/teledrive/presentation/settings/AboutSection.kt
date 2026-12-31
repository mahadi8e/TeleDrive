package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.about_auto_check
import com.drdisagree.teledrive.resources.about_auto_check_summary
import com.drdisagree.teledrive.resources.about_update_notifications
import com.drdisagree.teledrive.resources.about_update_notifications_summary
import com.drdisagree.teledrive.core.permissions.AppPermission
import com.drdisagree.teledrive.resources.about_check_updates
import com.drdisagree.teledrive.resources.about_check_updates_summary
import com.drdisagree.teledrive.resources.about_checking
import com.drdisagree.teledrive.resources.about_section_project
import com.drdisagree.teledrive.resources.about_section_updates
import com.drdisagree.teledrive.resources.about_source_code
import com.drdisagree.teledrive.resources.about_source_code_summary
import com.drdisagree.teledrive.resources.about_tagline
import com.drdisagree.teledrive.resources.about_telegram
import com.drdisagree.teledrive.resources.about_telegram_summary
import com.drdisagree.teledrive.resources.about_version
import com.drdisagree.teledrive.resources.app_name
import com.drdisagree.teledrive.resources.about_update_row_download
import com.drdisagree.teledrive.resources.about_update_row_downloading
import com.drdisagree.teledrive.resources.about_update_row_downloading_percent
import com.drdisagree.teledrive.resources.about_update_row_download_summary
import com.drdisagree.teledrive.resources.about_update_row_downloading_summary
import com.drdisagree.teledrive.resources.about_update_row_install
import com.drdisagree.teledrive.resources.about_update_row_install_summary
import com.drdisagree.teledrive.resources.about_whats_new
import com.drdisagree.teledrive.resources.about_whats_new_summary
import com.drdisagree.teledrive.resources.about_whats_new_empty
import com.drdisagree.teledrive.resources.about_whats_new_close
import com.drdisagree.teledrive.resources.about_whats_new_installed_notes
import com.drdisagree.teledrive.resources.about_update_download_failed
import com.drdisagree.teledrive.resources.about_update_install_failed
import com.drdisagree.teledrive.resources.about_update_row_install_permission
import com.drdisagree.teledrive.core.update.AppLinks
import com.drdisagree.teledrive.core.update.UpdateChecker
import com.drdisagree.teledrive.core.update.AppRelease
import com.drdisagree.teledrive.core.update.whatsNewNotes
import com.drdisagree.teledrive.core.update.selectWhatsNewRelease
import com.drdisagree.teledrive.presentation.common.MarkdownText
import com.drdisagree.teledrive.presentation.platform.UpdateDownloadState
import com.drdisagree.teledrive.presentation.platform.UpdateDownloadSnapshot
import com.drdisagree.teledrive.presentation.platform.UpdateInstallResult
import com.drdisagree.teledrive.presentation.platform.LocalAppIcon
import com.drdisagree.teledrive.presentation.platform.LocalAppUpdateInstaller
import com.drdisagree.teledrive.presentation.platform.LocalAppVersion
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.platform.LocalPermissionRequester
import com.drdisagree.teledrive.presentation.components.UpdateDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val urlOpener = LocalUrlOpener.current
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val checking = updateState is UpdateState.Checking
    val installer = LocalAppUpdateInstaller.current
    val permissionRequester = if (installer != null) LocalPermissionRequester.current else null
    val checker = koinInject<UpdateChecker>()
    val available by checker.availableRelease.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var pending by remember(installer) { mutableStateOf<AppRelease?>(null) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var restored by remember(installer) { mutableStateOf(installer == null) }

    // Restore WorkManager's target and saved release notes whenever the About screen returns.
    LaunchedEffect(installer, lifecycle) {
        if (installer != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            pending = try {
                installer.pendingRelease()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                restored = true
            }
        }
    }

    // A download already requested by the user takes priority over a subsequent release check.
    val release = pending?.let { saved ->
        available?.takeIf { it.androidApk == saved.androidApk } ?: saved
    } ?: available
    val installedVersion = LocalAppVersion.current
    val installedNotes = stringResource(Res.string.about_whats_new_installed_notes)
    val whatsNewRelease = selectWhatsNewRelease(available, release, AppRelease(
        version = installedVersion,
        notes = installedNotes,
        pageUrl = "${AppLinks.RELEASES}/tag/v$installedVersion"
    ))
    val asset = release?.androidApk
    var snapshot by remember(asset) { mutableStateOf<UpdateDownloadSnapshot?>(null) }
    var busy by remember(asset) { mutableStateOf(false) }
    var message by remember(asset) { mutableStateOf<StringResource?>(null) }
    var refresh by remember(asset) { mutableIntStateOf(0) }

    // No polling when idle or when About is not in the foreground.
    LaunchedEffect(installer, asset, refresh, lifecycle) {
        if (installer != null && asset != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                snapshot = try {
                    installer.snapshot(asset)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    UpdateDownloadSnapshot(UpdateDownloadState.FAILED)
                }
                if (snapshot?.state == UpdateDownloadState.FAILED && message == null) {
                    message = Res.string.about_update_download_failed
                }
                if (snapshot?.state == UpdateDownloadState.DOWNLOADING) delay(1_000)
            } while (snapshot?.state == UpdateDownloadState.DOWNLOADING)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        LocalAppIcon.current(
            Modifier
                .size(88.dp)
                .clip(MaterialTheme.shapes.extraLarge)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(Res.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(Res.string.about_version, LocalAppVersion.current),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(Res.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }

    SettingsSectionTitle(stringResource(Res.string.about_section_updates))
    SettingsGroup {
        add {
            if (installer != null && asset != null && release != null) {
                val downloadState = snapshot?.state
                val downloading = downloadState == UpdateDownloadState.DOWNLOADING
                val ready = downloadState == UpdateDownloadState.READY
                val percent = snapshot?.percent
                SettingsClickRow(
                    title = when {
                        ready -> stringResource(Res.string.about_update_row_install)
                        downloading && percent != null -> stringResource(Res.string.about_update_row_downloading_percent, percent)
                        downloading -> stringResource(Res.string.about_update_row_downloading)
                        else -> stringResource(Res.string.about_update_row_download)
                    },
                    icon = if (ready) Icons.Filled.SystemUpdate else Icons.Filled.Download,
                    subtitle = message?.let { stringResource(it) } ?: when {
                        ready -> stringResource(Res.string.about_update_row_install_summary, release.version)
                        downloading -> stringResource(Res.string.about_update_row_downloading_summary, release.version)
                        else -> stringResource(Res.string.about_update_row_download_summary, release.version)
                    },
                    onClick = if (!restored || busy || downloading || downloadState == null) null else {
                        {
                            busy = true
                            message = null
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                try {
                                    if (ready) {
                                        message = when (installer.install(asset)) {
                                            UpdateInstallResult.LAUNCHED -> null
                                            UpdateInstallResult.PERMISSION_REQUIRED -> Res.string.about_update_row_install_permission
                                            UpdateInstallResult.FAILED -> Res.string.about_update_install_failed
                                        }
                                    } else {
                                        snapshot = UpdateDownloadSnapshot(UpdateDownloadState.DOWNLOADING, 0)
                                        val result = installer.start(asset, release.notes)
                                        snapshot = UpdateDownloadSnapshot(result)
                                        if (result == UpdateDownloadState.FAILED) {
                                            message = Res.string.about_update_download_failed
                                        } else {
                                            pending = release
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = if (ready) Res.string.about_update_install_failed
                                        else Res.string.about_update_download_failed
                                    snapshot = UpdateDownloadSnapshot(UpdateDownloadState.FAILED)
                                } finally {
                                    busy = false
                                    refresh++
                                }
                            }
                        }
                    },
                    trailing = if (busy || downloadState == null) {
                        { LoadingIndicator(modifier = Modifier.size(24.dp)) }
                    } else null,
                    below = if (downloading) {
                        {
                            if (percent != null) {
                                LinearProgressIndicator(
                                    progress = { percent / 100f },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                            }
                        }
                    } else null
                )
            } else {
                SettingsClickRow(
                    title = stringResource(Res.string.about_check_updates),
                    icon = Icons.Filled.Update,
                    subtitle = if (checking || !restored) stringResource(Res.string.about_checking)
                        else stringResource(Res.string.about_check_updates_summary),
                    onClick = if (checking || !restored) null else { { viewModel.checkForUpdates() } },
                    trailing = if (checking || !restored) { { LoadingIndicator(modifier = Modifier.size(24.dp)) } } else null
                )
            }
        }
        add(visible = installer != null) {
            SettingsClickRow(
                title = stringResource(Res.string.about_whats_new),
                icon = Icons.Filled.Description,
                subtitle = stringResource(Res.string.about_whats_new_summary, whatsNewRelease.version),
                onClick = { showWhatsNew = true }
            )
        }
        add {
            SettingsSwitchRow(
                title = stringResource(Res.string.about_auto_check),
                icon = Icons.Filled.Autorenew,
                subtitle = stringResource(Res.string.about_auto_check_summary),
                checked = state.preferences.updateCheckEnabled,
                onChange = { value ->
                    viewModel.update { it.copy(updateCheckEnabled = value) }
                }
            )
        }
        add(visible = installer != null) {
            SettingsSwitchRow(
                title = stringResource(Res.string.about_update_notifications),
                icon = Icons.Filled.Notifications,
                subtitle = stringResource(Res.string.about_update_notifications_summary),
                checked = state.preferences.updateNotificationsEnabled,
                onChange = { value ->
                    viewModel.update { it.copy(updateNotificationsEnabled = value) }
                    if (value) permissionRequester?.request(listOf(AppPermission.NOTIFICATIONS)) {}
                }
            )
        }
    }

    SettingsSectionTitle(stringResource(Res.string.about_section_project))
    SettingsGroup {
        add {
            SettingsClickRow(
                title = stringResource(Res.string.about_source_code),
                icon = Icons.Filled.Code,
                subtitle = stringResource(Res.string.about_source_code_summary),
                onClick = { urlOpener.open(AppLinks.REPOSITORY) }
            )
        }
        add {
            SettingsClickRow(
                title = stringResource(Res.string.about_telegram),
                icon = Icons.AutoMirrored.Filled.Send,
                subtitle = stringResource(Res.string.about_telegram_summary),
                onClick = { urlOpener.open(AppLinks.TELEGRAM) }
            )
        }
    }

    if (showWhatsNew && installer != null) {
        WhatsNewSheet(whatsNewRelease, checker, onDismiss = { showWhatsNew = false })
    }

    (updateState as? UpdateState.Available)?.takeIf { installer == null }?.let { available ->
        UpdateDialog(
            currentVersion = LocalAppVersion.current,
            onOpenUrl = urlOpener::open,
            release = available.release,
            onDownload = {
                viewModel.dismissUpdate()
                urlOpener.open(available.release.pageUrl)
            },
            onDismiss = viewModel::dismissUpdate
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WhatsNewSheet(release: AppRelease, checker: UpdateChecker, onDismiss: () -> Unit) {
    var rawNotes by remember(release.version, release.notes) { mutableStateOf(release.notes) }
    var loadingNotes by remember(release.version, release.notes) { mutableStateOf(release.notes.isBlank()) }
    LaunchedEffect(release.version, release.notes) {
        if (rawNotes.isBlank()) {
            try {
                rawNotes = checker.notesForRelease(release)
            } finally {
                loadingNotes = false
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(Res.string.about_whats_new), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(Res.string.about_version, release.version),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val notes = remember(rawNotes) { whatsNewNotes(rawNotes) }
            if (loadingNotes) {
                LoadingIndicator(modifier = Modifier.size(32.dp))
            } else if (notes.isBlank()) {
                Text(stringResource(Res.string.about_whats_new_empty))
            } else {
                // The changelog stays inside TeleDrive; links do not launch other apps.
                MarkdownText(text = notes, onOpenUrl = {})
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.about_whats_new_close))
            }
        }
    }
}
