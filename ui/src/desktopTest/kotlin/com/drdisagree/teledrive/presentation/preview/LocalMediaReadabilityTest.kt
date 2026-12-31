package com.drdisagree.teledrive.presentation.preview

import java.io.File
import java.io.FileNotFoundException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMediaReadabilityTest {
    @Test
    fun existingButDeniedFileIsNotAPlayableLocalCopy() {
        val source = File.createTempFile("td-preview", ".m4a")
        try {
            source.writeBytes(byteArrayOf(1, 2, 3))
            assertTrue(LocalMediaReadability.canOpen(source))
            assertFalse(LocalMediaReadability.canOpen(source) { throw SecurityException("denied") })
            assertFalse(LocalMediaReadability.canOpen(source) { throw FileNotFoundException("denied") })
            assertFalse(LocalMediaReadability.canOpen(File(source.parentFile, source.name + ".missing")))
        } finally {
            source.delete()
        }
    }
}
