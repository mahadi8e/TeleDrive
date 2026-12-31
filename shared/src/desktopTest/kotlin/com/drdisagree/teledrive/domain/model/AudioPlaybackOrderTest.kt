package com.drdisagree.teledrive.domain.model

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPlaybackOrderTest {
    @Test fun playbackModeCyclesThroughThreeDistinctModes() {
        var mode = AudioPlaybackMode.SEQUENTIAL
        val visited = (0 until 6).map {
            mode = mode.next()
            mode
        }
        assertEquals(listOf(
            AudioPlaybackMode.SHUFFLE, AudioPlaybackMode.REPEAT_ONE, AudioPlaybackMode.SEQUENTIAL,
            AudioPlaybackMode.SHUFFLE, AudioPlaybackMode.REPEAT_ONE, AudioPlaybackMode.SEQUENTIAL
        ), visited)
    }

    @Test fun playerFlagsRoundTripWithoutOverlappingRepeatAndShuffle() {
        for (mode in AudioPlaybackMode.entries) {
            assertFalse(mode.shuffle && mode.repeatOne)
            assertEquals(mode, AudioPlaybackMode.fromFlags(mode.shuffle, mode.repeatOne))
        }
        assertEquals(AudioPlaybackMode.REPEAT_ONE, AudioPlaybackMode.fromFlags(true, true))
    }

    @Test fun repeatOneDisablesSpeculativePreloadingWhileShuffleAndSequentialAllowIt() {
        for (mode in AudioPlaybackMode.entries) {
            assertEquals(!mode.repeatOne, AudioPlaybackOrder.shouldPreload(true, true, mode.repeatOne, true))
        }
    }

    @Test fun shuffleStartsAtCurrentAndContainsEveryTrackOnce() {
        val first = AudioPlaybackOrder.shuffledIndices(20, 7, Random(41)).toList()
        val second = AudioPlaybackOrder.shuffledIndices(20, 7, Random(42)).toList()
        assertEquals(7, first.first())
        assertEquals((0 until 20).toList(), first.sorted())
        assertEquals((0 until 20).toList(), second.sorted())
        assertFalse(first == second)
        assertEquals(listOf(0), AudioPlaybackOrder.shuffledIndices(1, 0).toList())
        assertTrue(AudioPlaybackOrder.shuffledIndices(0, 0).isEmpty())
    }

    @Test fun queueReadsActualShuffledTimelineWithoutReshuffling() {
        val order = listOf(2, 4, 1, 0, 3)
        val next = order.zipWithNext().toMap()
        assertEquals(listOf(4, 1, 0, 3),
            AudioPlaybackOrder.upcomingIndices(5, 4) { next[it] ?: -1 })
        assertEquals(order, AudioPlaybackOrder.upcomingIndices(5, 2) { next[it] ?: 2 })
    }

    @Test fun repeatAndInvalidTimelineCannotLoopForever() {
        assertEquals(listOf(2), AudioPlaybackOrder.upcomingIndices(5, 2) { it })
        assertEquals(emptyList<Int>(), AudioPlaybackOrder.upcomingIndices(0, 0) { it })
        assertEquals(listOf(1, 2, 0),
            AudioPlaybackOrder.upcomingIndices(3, 1) { (it + 1) % 3 })
    }

    @Test fun preloadingRequiresActivePlaybackAndAnUpcomingTrack() {
        assertTrue(AudioPlaybackOrder.shouldPreload(true, true, false, true))
        assertFalse(AudioPlaybackOrder.shouldPreload(false, true, false, true))
        assertFalse(AudioPlaybackOrder.shouldPreload(true, false, false, true))
        assertFalse(AudioPlaybackOrder.shouldPreload(true, true, true, true))
        assertFalse(AudioPlaybackOrder.shouldPreload(true, true, false, false))
    }
}
