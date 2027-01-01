package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.TouchApp
import com.drdisagree.teledrive.domain.model.VideoDoubleTapSeek
import com.drdisagree.teledrive.domain.model.AudioBufferTime
import com.drdisagree.teledrive.presentation.settings.SettingsSliderRow
import com.drdisagree.teledrive.resources.settings_video_double_tap_seek
import com.drdisagree.teledrive.resources.settings_video_seek_seconds
import com.drdisagree.teledrive.resources.settings_audio_buffer_time
import com.drdisagree.teledrive.resources.settings_audio_buffer_two_minutes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.resources.settings_video_duration_scan
import com.drdisagree.teledrive.resources.settings_video_duration_scan_hint
import com.drdisagree.teledrive.resources.settings_video_duration_scan_progress
import com.drdisagree.teledrive.resources.settings_video_duration_scan_stop
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.presentation.settings.SettingsUiState
import com.drdisagree.teledrive.presentation.settings.SettingsViewModel
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.settings_background_playback
import com.drdisagree.teledrive.resources.settings_play_videos_load_instead
import com.drdisagree.teledrive.resources.settings_resume_playback
import com.drdisagree.teledrive.resources.settings_resume_playback_summary
import com.drdisagree.teledrive.resources.settings_stream_downloading
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaybackSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.preferences
    val capabilities = LocalPlatformCapabilities.current
    val scanRunning by viewModel.durationScanRunning.collectAsState()
    val scanProgress by viewModel.durationScanProgress.collectAsState()
    SettingsGroup {
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.Downloading,
                title = stringResource(Res.string.settings_stream_downloading),
                subtitle = stringResource(Res.string.settings_play_videos_load_instead),
                checked = prefs.streamBeforeDownload,
                onChange = { value ->
                    viewModel.update { it.copy(streamBeforeDownload = value) }
                }
            )
        }
        add(visible = capabilities.supportsLegacyVideoDurationScan) {
            SettingsClickRow(
                icon = Icons.Filled.Timelapse,
                title = stringResource(
                    if (scanRunning) Res.string.settings_video_duration_scan_stop
                    else Res.string.settings_video_duration_scan
                ),
                subtitle = scanProgress?.let { (scanned, total, repaired) ->
                    stringResource(Res.string.settings_video_duration_scan_progress, scanned, total, repaired)
                } ?: stringResource(Res.string.settings_video_duration_scan_hint),
                onClick = viewModel::toggleVideoDurationScan
            )
        }
        add(visible = capabilities.supportsBackgroundPlayback) {
            SettingsSwitchRow(
                icon = Icons.Filled.Headphones,
                title = stringResource(Res.string.settings_background_playback),
                checked = prefs.backgroundPlayback,
                onChange = { value ->
                    viewModel.update { it.copy(backgroundPlayback = value) }
                }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.History,
                title = stringResource(Res.string.settings_resume_playback),
                subtitle = stringResource(Res.string.settings_resume_playback_summary),
                checked = prefs.resumePlayback,
                onChange = { value ->
                    viewModel.update { it.copy(resumePlayback = value) }
                }
            )
        }
        add(visible = capabilities.supportsAudioBufferTime) {
            SettingsSliderRow(
                icon = Icons.Filled.Timelapse,
                title = stringResource(Res.string.settings_audio_buffer_time),
                value = AudioBufferTime.validated(prefs.audioBufferSeconds),
                range = AudioBufferTime.range,
                onChange = { seconds -> viewModel.update { it.copy(audioBufferSeconds = seconds) } },
                valueLabel = {
                    if (it == 120) stringResource(Res.string.settings_audio_buffer_two_minutes)
                    else stringResource(Res.string.settings_video_seek_seconds, it)
                },
                showRangeLabels = true,
                stepSize = AudioBufferTime.STEP_SECONDS
            )
        }
        add(visible = capabilities.supportsVideoDoubleTapSeek) {
            SettingsSliderRow(
                icon = Icons.Filled.TouchApp,
                title = stringResource(Res.string.settings_video_double_tap_seek),
                value = VideoDoubleTapSeek.validated(prefs.videoDoubleTapSeekSeconds),
                range = VideoDoubleTapSeek.range,
                onChange = { seconds -> viewModel.update { it.copy(videoDoubleTapSeekSeconds = seconds) } },
                valueLabel = { stringResource(Res.string.settings_video_seek_seconds, it) },
                showRangeLabels = true
            )
        }
    }
}

