package com.drdisagree.teledrive.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioBufferTimeTest {
    @Test fun defaultAndRange() {
        assertEquals(20, AudioBufferTime.validated(null))
        assertEquals(20..120, AudioBufferTime.range)
        for (seconds in AudioBufferTime.range) {
            assertEquals(seconds, AudioBufferTime.validated(seconds))
            assertEquals(seconds * 1_000_000L, AudioBufferTime.targetDurationUs(seconds))
        }
        assertEquals(20, AudioBufferTime.validated(19))
        assertEquals(20, AudioBufferTime.validated(121))
    }

    @Test fun entersWindowOnlyNearEndAndRecalculatesAfterSeeking() {
        assertEquals(100_000L, AudioBufferTime.delayUntilPreloadMs(180_000, 60_000, 1f, 20))
        assertEquals(0L, AudioBufferTime.delayUntilPreloadMs(180_000, 160_000, 1f, 20))
        assertEquals(0L, AudioBufferTime.delayUntilPreloadMs(180_000, 60_000, 1f, 120))
        assertEquals(145_000L, AudioBufferTime.delayUntilPreloadMs(180_000, 15_000, 1f, 20))
        assertEquals(0L, AudioBufferTime.delayUntilPreloadMs(15_000, 0, 1f, 20))
    }

    @Test fun accountsForSpeedAndUnknownDuration() {
        assertEquals(30_000L, AudioBufferTime.delayUntilPreloadMs(100_000, 0, 2f, 20))
        assertEquals(180_000L, AudioBufferTime.delayUntilPreloadMs(100_000, 0, 0.5f, 20))
        assertNull(AudioBufferTime.delayUntilPreloadMs(-1, 0, 1f, 20))
        assertNull(AudioBufferTime.delayUntilPreloadMs(0, 0, 1f, 20))
        assertEquals(0L, AudioBufferTime.delayUntilPreloadMs(100_000, 150_000, 1f, 20))
    }
}
