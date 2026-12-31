package com.drdisagree.teledrive.core.logging

import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugLogRecorderTest {

    private val root = Files.createTempDirectory("teledrive-log").toFile()
    private val recorder = DebugLogRecorder(object : AppStoragePaths {
        override val filesDir = File(root, "files")
        override val cacheDir = File(root, "cache").apply { mkdirs() }
        override val externalCacheDir: File? = null
        override val externalStorageRoot: File? = null
    })

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `export includes event source but never free text or a stack trace`() {
        recorder.write('D', "Sync", "Sync start chat=1", null)
        recorder.write('W', "Publish", "Caption edit failed", IllegalStateException("boom"))

        val text = recorder.export()!!.readText()

        assertTrue(text.contains("D/Sync"))
        assertTrue("chat=1" !in text && "boom" !in text)
        assertTrue(text.contains("W/Publish"))
        assertTrue("Caption edit failed" !in text)
        assertTrue(text.contains("IllegalStateException"))
    }

    @Test
    fun `export retains playback error categories but no private details`() {
        recorder.write('W', "MediaPlayer_2000", "private playback path", null)
        recorder.write('W', "TdStreamResolveFileRef", "private remote file reference", null)
        val text = recorder.export()!!.readText()
        assertTrue("W/MediaPlayer_2000" in text)
        assertTrue("W/TdStreamResolveFileRef" in text)
        assertTrue("private" !in text)
    }

    @Test
    fun `a long log rolls over and keeps the newest lines`() {
        val line = "private-data"
        recorder.write('D', "Tag", line, null)
        File(root, "files/logs/events-v2.log").writeText("x".repeat(1_050_000))
        recorder.write('W', "Latest", line, null)

        val exported = recorder.export()!!

        assertTrue(exported.length() < 2_200_000)
        assertTrue(exported.readText().contains("W/Latest"))
        assertTrue(line !in exported.readText())
    }

    @Test
    fun `nothing to export before any line or after clearing`() {
        assertNull(recorder.export())

        recorder.write('D', "Tag", "line", null)
        assertNotNull(recorder.export())

        recorder.clear()
        assertNull(recorder.export())
        assertEquals(false, File(root, "files/logs").exists())
    }
}
