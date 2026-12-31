package com.drdisagree.teledrive.presentation.preview

import android.app.Activity
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.drdisagree.teledrive.presentation.preview.player.AdjustmentHud
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.player_toggle_controls
import com.drdisagree.teledrive.resources.player_seek_back_seconds
import com.drdisagree.teledrive.resources.player_seek_forward_seconds
import com.drdisagree.teledrive.resources.player_seek_back_feedback
import com.drdisagree.teledrive.resources.player_seek_forward_feedback
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Left half sets brightness, right half volume; the brightness override lives on the window, so it
 * reverts when the player leaves. A double tap on either physical half seeks the current media.
 */
@Composable
fun PlayerGestureArea(
    onTap: () -> Unit,
    onAdjustStart: () -> Unit,
    dragEnabled: Boolean,
    chromeVisible: Boolean,
    doubleTapEnabled: Boolean,
    seekSeconds: Int,
    onSeek: (Boolean) -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val tap by rememberUpdatedState(onTap)
    val adjustStart by rememberUpdatedState(onAdjustStart)
    val seek by rememberUpdatedState(onSeek)

    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val maxVolume = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1).coerceAtLeast(1)
    }

    var brightness by remember(activity) { mutableFloatStateOf(systemBrightness(activity)) }
    var volume by remember(audioManager) {
        mutableFloatStateOf(
            currentVolume(
                audioManager,
                maxVolume
            )
        )
    }
    var adjustment by remember { mutableStateOf<AdjustmentLevel?>(null) }
    var seekFeedback by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var seekFeedbackTick by remember { mutableIntStateOf(0) }
    val seekAndShow: (Boolean) -> Boolean = { forward ->
        if (doubleTapEnabled && seek(forward)) {
            adjustment = null
            seekFeedback = forward to seekSeconds
            seekFeedbackTick++
            true
        } else false
    }
    val performSeek by rememberUpdatedState(seekAndShow)

    LaunchedEffect(seekFeedbackTick) {
        if (seekFeedback != null) {
            delay(HUD_TIMEOUT_MS.milliseconds)
            seekFeedback = null
        }
    }
    LaunchedEffect(doubleTapEnabled) {
        if (!doubleTapEnabled) seekFeedback = null
    }

    LaunchedEffect(chromeVisible) {
        if (chromeVisible) adjustment = null
    }

    LaunchedEffect(adjustment) {
        if (adjustment == null) return@LaunchedEffect
        delay(HUD_TIMEOUT_MS.milliseconds)
        adjustment = null
    }

    val toggleControlsLabel = stringResource(Res.string.player_toggle_controls)
    val seekBackLabel = stringResource(Res.string.player_seek_back_seconds, seekSeconds)
    val seekForwardLabel = stringResource(Res.string.player_seek_forward_seconds, seekSeconds)
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .semantics {
                    onClick(label = toggleControlsLabel) {
                        tap()
                        true
                    }
                    if (doubleTapEnabled) {
                        customActions = listOf(
                            CustomAccessibilityAction(seekBackLabel) { performSeek(false) },
                            CustomAccessibilityAction(seekForwardLabel) { performSeek(true) }
                        )
                    }
                }
                .pointerInput(doubleTapEnabled) {
                    detectTapGestures(
                        onDoubleTap = if (doubleTapEnabled) {
                            { offset -> performSeek(offset.x >= size.width / 2f) }
                        } else null,
                        onTap = { tap() }
                    )
                }
                .pointerInput(dragEnabled, maxVolume) {
                    if (!dragEnabled) return@pointerInput
                    var onLeftHalf = false
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            onLeftHalf = offset.x < size.width / 2f
                            volume = currentVolume(audioManager, maxVolume)
                            seekFeedback = null
                            adjustStart()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val travel = (size.height * DRAG_RANGE).coerceAtLeast(1f)
                            val step = -dragAmount / travel
                            if (onLeftHalf) {
                                brightness = (brightness + step).coerceIn(MIN_BRIGHTNESS, 1f)
                                applyBrightness(activity, brightness)
                                adjustment = AdjustmentLevel(Adjustment.BRIGHTNESS, brightness)
                            } else {
                                volume = (volume + step).coerceIn(0f, 1f)
                                audioManager?.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (volume * maxVolume).roundToInt(),
                                    0
                                )
                                adjustment = AdjustmentLevel(Adjustment.VOLUME, volume)
                            }
                        }
                    )
                }
        )
        seekFeedback?.let { (forward, seconds) ->
            Text(
                text = stringResource(
                    if (forward) Res.string.player_seek_forward_feedback else Res.string.player_seek_back_feedback,
                    seconds
                ),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier
                    .align(if (forward) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
                    .padding(horizontal = 28.dp)
                    .background(Color.Black.copy(alpha = 0.72f), MaterialTheme.shapes.extraLarge)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        AnimatedVisibility(
            visible = adjustment != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            adjustment?.let { AdjustmentHud(it) }
        }
    }
}

private fun currentVolume(audioManager: AudioManager?, maxVolume: Int): Float {
    val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
    return (current.toFloat() / maxVolume).coerceIn(0f, 1f)
}

private fun systemBrightness(activity: Activity?): Float {
    val override = activity?.window?.attributes?.screenBrightness ?: -1f
    if (override >= 0f) return override
    val resolver = activity?.contentResolver ?: return DEFAULT_BRIGHTNESS
    val value = runCatching {
        Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrNull() ?: return DEFAULT_BRIGHTNESS
    return (value / MAX_SYSTEM_BRIGHTNESS).coerceIn(0f, 1f)
}

private fun applyBrightness(activity: Activity?, value: Float) {
    val window = activity?.window ?: return
    window.attributes = window.attributes.apply { screenBrightness = value }
}

private const val DRAG_RANGE = 0.7f
private const val DEFAULT_BRIGHTNESS = 0.5f
private const val MAX_SYSTEM_BRIGHTNESS = 255f
private const val HUD_TIMEOUT_MS = 900L

