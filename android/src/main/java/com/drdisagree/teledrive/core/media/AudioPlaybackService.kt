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
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.common.Timeline
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.drdisagree.teledrive.core.security.AppLockManager
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.domain.repository.PlaybackPositionRepository
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.AudioPlaybackOrder
import kotlin.random.Random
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
            .setLoadControl(DefaultLoadControl.Builder()
                .setTargetBufferBytes(AUDIO_BUFFER_BYTES)
                .build())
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
        var newQueuePending = false
        var preloading = false
        fun planShuffle() {
            if (!player.shuffleModeEnabled || player.mediaItemCount == 0) return
            val order = AudioPlaybackOrder.shuffledIndices(
                player.mediaItemCount, player.currentMediaItemIndex
            )
            player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
        }
        fun refreshPreloading() {
            val active = player.playbackState == Player.STATE_READY ||
                player.playbackState == Player.STATE_BUFFERING
            val shouldPreload = AudioPlaybackOrder.shouldPreload(
                player.playWhenReady, active, player.repeatMode == Player.REPEAT_MODE_ONE,
                player.mediaItemCount > 1 && player.hasNextMediaItem()
            )
            if (shouldPreload == preloading) return
            preloading = shouldPreload
            // Media3 gives current playback priority; only the next item is buffered ahead.
            // This shares the real queue/stream and never creates an exported audio file.
            player.setPreloadConfiguration(if (shouldPreload)
                ExoPlayer.PreloadConfiguration(NEXT_AUDIO_PRELOAD_US)
            else ExoPlayer.PreloadConfiguration.DEFAULT)
        }
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) planShuffle()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (newQueuePending && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED &&
                    !timeline.isEmpty) {
                    newQueuePending = false
                    planShuffle()
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                refreshPreloading()
            }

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
                    newQueuePending = mediaItems.isNotEmpty()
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

    companion object {
        private const val AUDIO_BUFFER_BYTES = 12 * 1024 * 1024
        private const val NEXT_AUDIO_PRELOAD_US = 20_000_000L
    }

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
