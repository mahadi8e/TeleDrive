package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramFileInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class RemotePlaybackRecoveryTest {
    @Test fun plainAudioReopensAfterLocalCopyIsRemoved() = runBlocking {
        val plain = ByteArray(256) { it.toByte() }
        val cache = File.createTempFile("remote-plain-audio", ".cache")
        cache.delete()
        var claims = 0
        var downloads = 0
        fun info() = TelegramFileInfo(1, 0, cache.path.takeIf { cache.isFile },
            true, false, 0, if (cache.isFile) plain.size.toLong() else 0L)
        val client = Proxy.newProxyInstance(TelegramClient::class.java.classLoader,
            arrayOf(TelegramClient::class.java)) { _, method, args ->
            when (method.name) {
                "resolveFile", "getFileInfo" -> info()
                "claimFile" -> { claims++; Unit }
                "releaseFile" -> { claims--; Unit }
                "isFileClaimed" -> claims > 0
                "cancelFileDownload" -> Unit
                "requestFileRange" -> { downloads++; cache.writeBytes(plain); Unit }
                "readFilePart" -> {
                    check(cache.isFile)
                    val offset = (args[1] as Long).toInt()
                    val count = (args[2] as Long).toInt()
                    plain.copyOfRange(offset, minOf(plain.size, offset + count))
                }
                else -> error("Unexpected call: ${method.name}")
            }
        } as TelegramClient
        val source = PartedMediaByteSource(client, StreamCrypto(),
            listOf(MediaPart("remote", 0, plain.size.toLong())), false, null)
        try {
            repeat(2) {
                assertArrayEquals(plain, source.read(0, plain.size))
                source.close()
                assertEquals(0, claims)
                cache.delete()
            }
            assertEquals(2, downloads)
        } finally {
            source.close()
            cache.delete()
        }
    }

    @Test fun encryptedAudioReadsShortChunksEvenWhenRemoteSizeIsUnknown() = runBlocking {
        val crypto = StreamCrypto()
        val key = ByteArray(32) { it.toByte() }
        val plain = ByteArray(256) { it.toByte() }
        val sealed = ByteArrayOutputStream().also {
            crypto.encryptStream(key, plain.inputStream(), it)
        }.toByteArray()
        val cache = File.createTempFile("remote-audio", ".cache")
        cache.writeBytes(sealed)
        var claims = 0
        val info = TelegramFileInfo(1, 0, cache.path, true, false, 0, sealed.size.toLong())
        val client = Proxy.newProxyInstance(TelegramClient::class.java.classLoader,
            arrayOf(TelegramClient::class.java)) { _, method, args ->
            when (method.name) {
                "resolveFile", "getFileInfo" -> info
                "claimFile" -> { claims++; Unit }
                "releaseFile" -> { claims--; Unit }
                "isFileClaimed" -> claims > 0
                "cancelFileDownload", "requestFileRange" -> Unit
                "readFilePart" -> {
                    val offset = (args[1] as Long).toInt()
                    val count = (args[2] as Long).toInt()
                    sealed.copyOfRange(offset, minOf(sealed.size, offset + minOf(count, 17)))
                }
                else -> error("Unexpected call: ${method.name}")
            }
        } as TelegramClient
        try {
            val source = PartedMediaByteSource(client, crypto, listOf(MediaPart("remote", 0, plain.size.toLong())), true, key)
            try {
                assertEquals(plain.size.toLong(), source.size())
                assertArrayEquals(plain, source.read(0, plain.size))
                assertEquals(1, claims)
            } finally {
                source.close()
            }
            assertEquals(0, claims)
        } finally {
            cache.delete()
        }
    }
}
