package com.drdisagree.teledrive.domain.model

/** Video and audio touch seek interval, stored as whole seconds. */
object VideoDoubleTapSeek {
    const val DEFAULT_SECONDS = 10
    val range = 3..20

    fun validated(seconds: Int?): Int = seconds?.takeIf { it in range } ?: DEFAULT_SECONDS

    /** Unknown durations cannot be safely bounded; return null rather than jumping to zero. */
    fun targetPosition(positionMs: Long, durationMs: Long, forward: Boolean, seconds: Int): Long? {
        if (durationMs <= 0) return null
        val position = positionMs.coerceIn(0L, durationMs)
        val delta = validated(seconds) * 1_000L
        return if (forward) position + minOf(delta, durationMs - position)
               else position - minOf(delta, position)
    }
}

