package com.drdisagree.teledrive.domain.model

import kotlin.random.Random

/** Mutually exclusive audio modes. The visible mode is always derived from the player. */
enum class AudioPlaybackMode(val shuffle: Boolean, val repeatOne: Boolean) {
    SEQUENTIAL(false, false),
    SHUFFLE(true, false),
    REPEAT_ONE(false, true);

    fun next(): AudioPlaybackMode = when (this) {
        SEQUENTIAL -> SHUFFLE
        SHUFFLE -> REPEAT_ONE
        REPEAT_ONE -> SEQUENTIAL
    }

    companion object {
        fun fromFlags(shuffle: Boolean, repeatOne: Boolean): AudioPlaybackMode = when {
            repeatOne -> REPEAT_ONE
            shuffle -> SHUFFLE
            else -> SEQUENTIAL
        }
    }
}

/** A shuffle is planned once; the player and queue UI then use the same order. */
object AudioPlaybackOrder {
    fun shuffledIndices(count: Int, current: Int, random: Random = Random.Default): IntArray {
        if (count <= 0) return intArrayOf()
        val first = current.takeIf { it in 0 until count } ?: 0
        return (listOf(first) + (0 until count).filterNot { it == first }.shuffled(random)).toIntArray()
    }

    /** Follow the actual timeline, stopping after one pass even if repeat is enabled. */
    fun upcomingIndices(count: Int, current: Int, next: (Int) -> Int): List<Int> {
        if (current !in 0 until count) return emptyList()
        val seen = HashSet<Int>()
        val ordered = ArrayList<Int>()
        var index = current
        while (index in 0 until count && seen.add(index)) {
            ordered.add(index)
            index = next(index)
        }
        return ordered
    }

    /** Never start speculative loading when paused, stopped or playing a single repeating item. */
    fun shouldPreload(playWhenReady: Boolean, active: Boolean, repeatsOne: Boolean, hasNext: Boolean): Boolean =
        playWhenReady && active && !repeatsOne && hasNext
}
