package com.drdisagree.teledrive.presentation.preview.player

import androidx.annotation.OptIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.drdisagree.teledrive.domain.model.AudioPlaybackMode
import com.drdisagree.teledrive.domain.model.AudioPlaybackOrder
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.player_audio_queue
import com.drdisagree.teledrive.resources.player_queue_empty
import com.drdisagree.teledrive.resources.player_queue_now_playing
import com.drdisagree.teledrive.resources.player_queue_up_next
import com.drdisagree.teledrive.resources.player_queue_shuffled
import com.drdisagree.teledrive.resources.player_queue_repeat_one
import org.jetbrains.compose.resources.stringResource

private data class QueueTrack(
    val index: Int,
    val id: String,
    val title: String,
    val artist: String?
)

private data class QueueSnapshot(
    val tracks: List<QueueTrack>,
    val shuffled: Boolean,
    val repeatOne: Boolean
)

@OptIn(UnstableApi::class)
private fun queueSnapshot(player: Player): QueueSnapshot {
    val timeline = player.currentTimeline
    val repeat = player.repeatMode
    val mode = AudioPlaybackMode.fromFlags(player.shuffleModeEnabled, repeat == Player.REPEAT_MODE_ONE)
    val shuffle = mode.shuffle
    val tracks = AudioPlaybackOrder.upcomingIndices(timeline.windowCount, player.currentMediaItemIndex) { index ->
        timeline.getNextWindowIndex(index, repeat, shuffle)
    }.map { index ->
        val item = player.getMediaItemAt(index)
        QueueTrack(index, item.mediaId,
            item.mediaMetadata.title?.toString().orEmpty(),
            item.mediaMetadata.artist?.toString())
    }
    return QueueSnapshot(tracks, mode.shuffle, mode.repeatOne)
}

/** The list comes from the controller's real timeline, not a separately shuffled UI copy. */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioQueueSheet(player: Player, onDismiss: () -> Unit) {
    var snapshot by remember(player) { mutableStateOf(queueSnapshot(player)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    events.contains(Player.EVENT_REPEAT_MODE_CHANGED) ||
                    events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) ||
                    events.contains(Player.EVENT_MEDIA_METADATA_CHANGED)) {
                    snapshot = queueSnapshot(player)
                }
            }
        }
        player.addListener(listener)
        snapshot = queueSnapshot(player)
        onDispose { player.removeListener(listener) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(Res.string.player_audio_queue), style = MaterialTheme.typography.titleLarge)
                if (snapshot.shuffled) {
                    Text(stringResource(Res.string.player_queue_shuffled),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (snapshot.repeatOne) {
                Text(stringResource(Res.string.player_queue_repeat_one),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val current = snapshot.tracks.firstOrNull()
                if (current != null) {
                    item {
                        Text(stringResource(Res.string.player_queue_now_playing),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item(key = "now-${current.id}") {
                        QueueTrackRow(current, current = true, onClick = {
                            player.play()
                            onDismiss()
                        })
                    }
                    if (snapshot.tracks.size > 1) {
                        item {
                            Text(stringResource(Res.string.player_queue_up_next),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                        items(snapshot.tracks.drop(1), key = { it.id }) { track ->
                            QueueTrackRow(track, current = false, onClick = {
                                // Ignore stale rows if the real queue changed while this sheet was open.
                                if (track.index < player.mediaItemCount &&
                                    player.getMediaItemAt(track.index).mediaId == track.id &&
                                    player.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM)) {
                                    player.seekToDefaultPosition(track.index)
                                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                                    player.play()
                                    onDismiss()
                                }
                            })
                        }
                    }
                }
                if (snapshot.tracks.size <= 1 && !snapshot.repeatOne) {
                    item {
                        Text(stringResource(Res.string.player_queue_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(track: QueueTrack, current: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = if (current) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                if (current) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(track.title, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                track.artist?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
