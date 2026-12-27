package com.drdisagree.teledrive.core.media

import java.io.File
import java.io.RandomAccessFile

/** Reads the ISO BMFF/QuickTime movie creation timestamp, not filesystem modification time.
 * Skips media payloads by seeking, and never decodes frames or downloads a file. */
object VideoCaptureTime {
    private const val MOVIE = 0x6d6f6f76 // moov
    private const val HEADER = 0x6d766864 // mvhd
    private const val UNIX_EPOCH_FROM_1904 = 2_082_844_800L
    private const val MAX_BOXES = 4096

    fun read(file: File): Long? = runCatching {
        RandomAccessFile(file, "r").use { input ->
            val movie = find(input, 0, input.length(), MOVIE) ?: return@use null
            val header = find(input, movie.start, movie.end, HEADER) ?: return@use null
            if (header.end - header.start < 8) return@use null
            input.seek(header.start)
            val version = input.readUnsignedByte()
            input.skipBytes(3) // flags
            val seconds = when (version) {
                0 -> input.readInt().toLong() and 0xffffffffL
                1 -> if (header.end - header.start >= 12) input.readLong() else return@use null
                else -> return@use null
            }
            if (seconds <= UNIX_EPOCH_FROM_1904 || seconds > Long.MAX_VALUE / 1000) return@use null
            CaptureTime.plausible((seconds - UNIX_EPOCH_FROM_1904) * 1000)
        }
    }.getOrNull()

    private data class Payload(val start: Long, val end: Long)

    private fun find(input: RandomAccessFile, start: Long, end: Long, type: Int): Payload? {
        var pos = start
        repeat(MAX_BOXES) {
            if (end - pos < 8) return null
            input.seek(pos)
            val smallSize = input.readInt().toLong() and 0xffffffffL
            val boxType = input.readInt()
            val size = when (smallSize) {
                0L -> end - pos
                1L -> if (end - pos >= 16) input.readLong() else return null
                else -> smallSize
            }
            val headerSize = if (smallSize == 1L) 16L else 8L
            if (size < headerSize || size > end - pos) return null
            if (boxType == type) return Payload(pos + headerSize, pos + size)
            pos += size
        }
        return null
    }
}
