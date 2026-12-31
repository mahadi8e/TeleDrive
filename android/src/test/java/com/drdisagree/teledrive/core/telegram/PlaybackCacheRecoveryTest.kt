package com.drdisagree.teledrive.core.telegram

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackCacheRecoveryTest {
    @Test fun rejectsCompletedFlagForRemovedOrTruncatedCache() {
        val cache = File.createTempFile("teledrive-playback", ".cache")
        try {
            cache.writeBytes(byteArrayOf(1, 2, 3))
            assertEquals(cache.path, completedPlaybackPath(cache.path, true, 3))
            assertNull(completedPlaybackPath(cache.path, true, 4))
            assertNull(completedPlaybackPath(cache.path, false, 3))
            cache.delete()
            assertNull(completedPlaybackPath(cache.path, true, 3))
        } finally {
            cache.delete()
        }
    }
}
