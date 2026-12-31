package com.drdisagree.teledrive.core.media

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.drdisagree.teledrive.core.security.AppLockManager
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.domain.repository.PlaybackPositionRepository
import com.drdisagree.teledrive.domain.model.FileCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.MainActivity
import com.drdisagree.teledrive.presentation.preview.PreviewContentResolver
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** The service, not the preview screen, owns the audio decoder and queue. */
@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {
    private val files: FileRepository by inject()
    private val resolver: PreviewContentResolver by inject()
    private val sources: TelegramDataSourceFactory by inject()
    private val appLock: AppLockManager by inject()
    private val activeChannel: ActiveChannel by inject()
    private val auth: TelegramAuthRepository by inject()
    private val positions: PlaybackPositionRepository by inject()
    private var currentTrackWatch: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val factory = DataSource.Factory { QueuedAudioDataSource(files, resolver, sources, activeChannel) }
        val player = ExoPlayer.Builder(this, DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true))
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .setLoadControl(DefaultLoadControl.Builder().setTargetBufferBytes(8 * 1024 * 1024).build())
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        fun clearQueue() {
            player.stop()
            player.clearMediaItems()
            stopSelf()
        }
        fun savePosition() {
            val id = player.currentMediaItem?.mediaId ?: return
            val duration = player.duration
            if (duration > 0 && duration != C.TIME_UNSET) {
                positions.save(id, player.currentPosition, duration)
            }
        }
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) savePosition()
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentTrackWatch?.cancel()
                val id = mediaItem?.mediaId ?: return
                currentTrackWatch = scope.launch {
                    files.observeFile(id).collect { file ->
                        if (file == null || file.isHidden || file.isTrashed ||
                            file.category != FileCategory.AUDIO) {
                            clearQueue()
                        }
                    }
                }
            }
        })
        session = MediaSession.Builder(this, player)
            .setSessionActivity(PendingIntent.getActivity(this, 0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: List<MediaItem>
                ): ListenableFuture<List<MediaItem>> {
                    // System media controls may operate the queue, not inject arbitrary sources.
                    if (controller.packageName != packageName || appLock.locked.value) {
                        return Futures.immediateFailedFuture(SecurityException("Audio queue not allowed"))
                    }
                    return Futures.immediateFuture(mediaItems.map { item ->
                        item.buildUpon().setUri(QueuedAudioDataSource.uri(item.mediaId)).build()
                    })
                }
            }).build()
        scope.launch {
            appLock.locked.collect { locked ->
                if (locked) {
                    clearQueue()
                }
            }
        }
        scope.launch {
            activeChannel.observe().drop(1).collect { clearQueue() }
        }
        scope.launch {
            auth.authState.collect { state ->
                if (state == TelegramAuthState.LoggingOut || state == TelegramAuthState.Closed) clearQueue()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session.takeUnless { appLock.locked.value }

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
