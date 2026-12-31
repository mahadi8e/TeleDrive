package com.drdisagree.teledrive.presentation.preview

import android.content.ComponentName
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.drdisagree.teledrive.core.media.AudioPlaybackService
import com.drdisagree.teledrive.domain.model.DriveFile

internal class AudioControllerState {
    var controller by mutableStateOf<MediaController?>(null)
    var currentId by mutableStateOf<String?>(null)
    var failed by mutableStateOf(false)
}

@OptIn(UnstableApi::class)
@Composable
internal fun rememberAudioController(enabled: Boolean): AudioControllerState {
    val context = LocalContext.current.applicationContext
    val state = remember(enabled) { AudioControllerState() }
    DisposableEffect(context, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val future = MediaController.Builder(context,
            SessionToken(context, ComponentName(context, AudioPlaybackService::class.java)))
            .buildAsync()
        var disposed = false
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                state.currentId = mediaItem?.mediaId
            }
        }
        future.addListener({
            if (!disposed) {
                runCatching { future.get() }.onSuccess { controller ->
                    state.controller = controller
                    state.currentId = controller.currentMediaItem?.mediaId
                    controller.addListener(listener)
                }.onFailure { state.failed = true }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            state.controller?.removeListener(listener)
            MediaController.releaseFuture(future)
        }
    }
    return state
}

internal fun DriveFile.toAudioMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
        .build()
