package com.drdisagree.teledrive.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoDoubleTapSeekTest {
    @Test fun defaultAndSelectableRange() {
        assertEquals(10, VideoDoubleTapSeek.validated(null))
        assertEquals(3..20, VideoDoubleTapSeek.range)
        for (seconds in 3..20) assertEquals(seconds, VideoDoubleTapSeek.validated(seconds))
        assertEquals(10, VideoDoubleTapSeek.validated(2))
        assertEquals(10, VideoDoubleTapSeek.validated(21))
    }

    @Test fun configuredSecondsSeekInBothDirections() {
        assertEquals(23_000L, VideoDoubleTapSeek.targetPosition(20_000, 90_000, true, 3))
        assertEquals(17_000L, VideoDoubleTapSeek.targetPosition(20_000, 90_000, false, 3))
        assertEquals(40_000L, VideoDoubleTapSeek.targetPosition(20_000, 90_000, true, 20))
        assertEquals(0L, VideoDoubleTapSeek.targetPosition(20_000, 90_000, false, 20))
    }

    @Test fun boundariesAndUnknownDurationAreSafe() {
        assertEquals(0L, VideoDoubleTapSeek.targetPosition(1_000, 30_000, false, 10))
        assertEquals(30_000L, VideoDoubleTapSeek.targetPosition(28_000, 30_000, true, 10))
        assertEquals(Long.MAX_VALUE, VideoDoubleTapSeek.targetPosition(Long.MAX_VALUE - 1, Long.MAX_VALUE, true, 20))
        assertNull(VideoDoubleTapSeek.targetPosition(5_000, -1, true, 10))
        assertNull(VideoDoubleTapSeek.targetPosition(5_000, 0, false, 10))
    }
}
