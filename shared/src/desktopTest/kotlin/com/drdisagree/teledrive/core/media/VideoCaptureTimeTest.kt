package com.drdisagree.teledrive.core.media

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoCaptureTimeTest {
    private val taken = 1_683_886_530_000L
    private val seconds1904 = taken / 1000 + 2_082_844_800L

    @Test fun `movie header version zero and one both retain UTC creation time`() {
        for (version in listOf(0, 1)) {
            val header = bytes {
                writeInt(version shl 24)
                if (version == 0) writeInt(seconds1904.toInt()) else writeLong(seconds1904)
            }
            val video = box("ftyp", byteArrayOf(0, 0, 0, 0)) +
                box("mdat", ByteArray(100)) + box("moov", box("mvhd", header))
            withFile(video) { assertEquals(taken, VideoCaptureTime.read(it)) }
        }
    }

    @Test fun `missing malformed and placeholder movie times are not taken dates`() {
        withFile(box("mdat", ByteArray(128))) { assertNull(VideoCaptureTime.read(it)) }
        withFile(box("moov", box("mvhd", bytes { writeInt(0); writeInt(0) }))) {
            assertNull(VideoCaptureTime.read(it))
        }
        withFile(byteArrayOf(0, 0, 0, 2, 0, 0, 0, 0)) { assertNull(VideoCaptureTime.read(it)) }
    }

    private fun bytes(block: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use(block)
            buffer.toByteArray()
        }

    private fun box(type: String, payload: ByteArray) = bytes {
        writeInt(payload.size + 8)
        writeBytes(type)
        write(payload)
    }

    private fun withFile(data: ByteArray, test: (File) -> Unit) {
        val file = File.createTempFile("capture-date", ".mp4")
        try {
            file.writeBytes(data)
            test(file)
        } finally { file.delete() }
    }
}
