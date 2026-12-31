package com.drdisagree.teledrive.domain.model

import kotlin.math.ceil

/** Audio look-ahead target in seconds; independent of video seeking. */
object AudioBufferTime {
    const val DEFAULT_SECONDS = 20
    const val STEP_SECONDS = 5
    val range = 20..120

    fun validated(seconds: Int?): Int = seconds?.takeIf { it in range } ?: DEFAULT_SECONDS

    /**
     * Time until the current item is close enough to its end to prepare the next one.
     * Unknown duration is not a reason to start speculative loading.
     */
    fun delayUntilPreloadMs(
        durationMs: Long,
        positionMs: Long,
        playbackSpeed: Float,
        seconds: Int
    ): Long? {
        if (durationMs <= 0) return null
        val speed = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        val remainingMs = (durationMs - positionMs.coerceIn(0L, durationMs)) / speed.toDouble()
        return ceil((remainingMs - validated(seconds) * 1_000L).coerceAtLeast(0.0)).toLong()
    }

    fun targetDurationUs(seconds: Int): Long = validated(seconds) * 1_000_000L
}
