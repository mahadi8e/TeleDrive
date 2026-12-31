package com.drdisagree.teledrive.presentation.preview.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.player_audio_queue
import com.drdisagree.teledrive.domain.model.AudioPlaybackMode
import com.drdisagree.teledrive.resources.player_mode_sequential
import com.drdisagree.teledrive.resources.player_mode_shuffle
import com.drdisagree.teledrive.resources.player_repeat_one
import com.drdisagree.teledrive.resources.player_mode_change
import com.drdisagree.teledrive.resources.player_previous_audio
import com.drdisagree.teledrive.resources.player_next_audio
import com.drdisagree.teledrive.resources.player_pause
import com.drdisagree.teledrive.resources.player_play
import com.drdisagree.teledrive.resources.player_replay
import com.drdisagree.teledrive.resources.preview_back_10_seconds
import com.drdisagree.teledrive.resources.preview_forward_10_seconds

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TransportRow(
    player: Player,
    playing: Boolean,
    ended: Boolean,
    waiting: Boolean,
    onInteraction: () -> Unit,
    playFocusRequester: FocusRequester?,
    showSeekButtons: Boolean = true,
    audioQueue: Boolean = false,
    hasPrevious: Boolean = false,
    hasNext: Boolean = false,
    audioMode: AudioPlaybackMode = AudioPlaybackMode.SEQUENTIAL,
    canChangeAudioMode: Boolean = false,
    onCycleAudioMode: () -> Unit = {},
    onShowQueue: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = if (audioQueue) modifier.fillMaxWidth() else modifier,
            horizontalArrangement = if (audioQueue) Arrangement.SpaceEvenly else Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (audioQueue) {
                val modeName = stringResource(when (audioMode) {
                    AudioPlaybackMode.SEQUENTIAL -> Res.string.player_mode_sequential
                    AudioPlaybackMode.SHUFFLE -> Res.string.player_mode_shuffle
                    AudioPlaybackMode.REPEAT_ONE -> Res.string.player_repeat_one
                })
                val modeLabel = stringResource(Res.string.player_mode_change, modeName)
                val icon = when (audioMode) {
                    AudioPlaybackMode.SEQUENTIAL -> Icons.Filled.PlaylistPlay
                    AudioPlaybackMode.SHUFFLE -> Icons.Filled.Shuffle
                    AudioPlaybackMode.REPEAT_ONE -> Icons.Filled.RepeatOne
                }
                IconTooltip(label = modeLabel) {
                    IconButton(
                        enabled = canChangeAudioMode,
                        onClick = { onInteraction(); onCycleAudioMode() },
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = if (audioMode != AudioPlaybackMode.SEQUENTIAL)
                                MaterialTheme.colorScheme.primary else playerContentColor()
                        )
                    ) {
                        Icon(icon, contentDescription = modeLabel)
                    }
                }
            }
            if (audioQueue) IconTooltip(label = stringResource(Res.string.player_previous_audio)) {
                IconButton(
                    enabled = hasPrevious && player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM),
                    onClick = { onInteraction(); player.seekToPreviousMediaItem(); player.play() }
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(Res.string.player_previous_audio))
                }
            } else if (showSeekButtons) IconTooltip(label = stringResource(Res.string.preview_back_10_seconds)) {
                IconButton(
                    onClick = {
                        onInteraction()
                        player.seekTo((player.currentPosition - SEEK_STEP_MS).coerceAtLeast(0))
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                        contentColor = playerContentColor()
                    )
                ) {
                    Icon(
                        Icons.Filled.Replay10,
                        contentDescription = stringResource(Res.string.preview_back_10_seconds)
                    )
                }
            }
            val playLabel = when {
                ended -> stringResource(Res.string.player_replay)
                playing || (audioQueue && waiting && player.playWhenReady) -> stringResource(Res.string.player_pause)
                else -> stringResource(Res.string.player_play)
            }
            IconTooltip(label = playLabel) {
                FilledIconButton(
                    onClick = {
                        onInteraction()
                        when {
                            ended -> {
                                player.seekTo(0)
                                player.play()
                            }

                            player.isPlaying || (audioQueue && player.playWhenReady) -> player.pause()
                            else -> player.play()
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                        contentColor = playerContentColor()
                    ),
                    modifier = Modifier
                        .size(PLAY_BUTTON_SIZE)
                        .then(
                            if (playFocusRequester != null) {
                                Modifier.focusRequester(playFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    if (waiting) {
                        LoadingIndicator(
                            color = LocalContentColor.current,
                            modifier = Modifier.size(PLAY_ICON_SIZE)
                        )
                    } else {
                        Icon(
                            imageVector = when {
                                ended -> Icons.Filled.Replay
                                playing -> Icons.Filled.Pause
                                else -> Icons.Filled.PlayArrow
                            },
                            contentDescription = playLabel,
                            modifier = Modifier.size(PLAY_ICON_SIZE)
                        )
                    }
                }
            }
            if (audioQueue) IconTooltip(label = stringResource(Res.string.player_next_audio)) {
                IconButton(
                    enabled = hasNext && player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM),
                    onClick = { onInteraction(); player.seekToNextMediaItem(); player.play() }
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = stringResource(Res.string.player_next_audio))
                }
            } else if (showSeekButtons) IconTooltip(label = stringResource(Res.string.preview_forward_10_seconds)) {
                IconButton(
                    onClick = {
                        onInteraction()
                        val limit = player.duration.coerceAtLeast(0)
                        player.seekTo((player.currentPosition + SEEK_STEP_MS).coerceAtMost(limit))
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                        contentColor = playerContentColor()
                    )
                ) {
                    Icon(
                        Icons.Filled.Forward10,
                        contentDescription = stringResource(Res.string.preview_forward_10_seconds)
                    )
                }
            }
            if (audioQueue) {
                val queueLabel = stringResource(Res.string.player_audio_queue)
                IconTooltip(label = queueLabel) {
                    IconButton(
                        onClick = { onInteraction(); onShowQueue() }
                    ) {
                        Icon(Icons.Filled.QueueMusic, contentDescription = queueLabel)
                    }
                }
            }
        }
    }
}

private const val SEEK_STEP_MS = 10_000L
private const val TRANSPORT_ALPHA = 0.7f
private val PLAY_BUTTON_SIZE = 72.dp
private val PLAY_ICON_SIZE = 36.dp

