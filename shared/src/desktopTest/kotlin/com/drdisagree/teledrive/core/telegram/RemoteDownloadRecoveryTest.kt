package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.core.files.MimeTypes
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteDownloadRecoveryTest {
    private fun remote(name: String, unique: String = "stable", chat: Long = 17L) =
        RemoteDocument(chat, 19L, "fresh", unique, name, MimeTypes.fromFileName(name), 5L, "", 0)

    @Test
    fun staleReferencesRecoverForEveryRegisteredFormatAndGenericFiles() = runBlocking {
        val formats = MimeTypes.byExtension.keys + setOf(
            "jpg", "jpeg", "png", "gif", "webp", "mp4", "mov", "webm", "mp3", "m4a",
            "ogg", "wav", "aac", "pdf", "docx", "xlsx", "pptx", "zip", "txt", "bin", "unknown"
        )
        val bytes = byteArrayOf(0, 1, 2, 127, -1)
        val cache = File.createTempFile("remote-recovery", ".cache").apply { writeBytes(bytes) }
        try {
            for (ext in formats) {
                val attempts = mutableListOf<String>()
                val references = mutableListOf<String>()
                val client = fake(
                    download = { id ->
                        attempts += id
                        if (id == "old") throw TelegramException(400, "invalid file reference")
                        TelegramDownloadEvent.Completed(cache.path, bytes.size.toLong())
                    },
                    lookup = { remote("example.$ext") }
                )
                val result = client.downloadWithReferenceRecovery("old", 17, 19, "stable") {
                    references += it
                }.toList().single() as TelegramDownloadEvent.Completed
                assertEquals(listOf("old", "fresh"), attempts)
                assertEquals(attempts, references)
                assertArrayEquals(bytes, File(result.localPath).readBytes())
            }
        } finally {
            cache.delete()
        }
    }

    @Test
    fun freshLookupIsNotNeededForSuccessfulDownloads() = runBlocking {
        val completed = TelegramDownloadEvent.Completed("cache", 5)
        val client = fake({ completed }, { error("Unnecessary message lookup") })
        assertEquals(listOf(completed), client.downloadWithReferenceRecovery("old", 17, 19, "stable").toList())
    }

    @Test
    fun sameRemoteIdMayBeRetriedAfterMessageIsLoaded() = runBlocking {
        var attempts = 0
        val client = fake({
            if (attempts++ == 0) throw TelegramException(400, "stale")
            TelegramDownloadEvent.Completed("cache", 5)
        }, { remote("audio.ogg").copy(remoteFileId = "old") })
        assertEquals(1, client.downloadWithReferenceRecovery("old", 17, 19, "stable").toList().size)
        assertEquals(2, attempts)
    }

    @Test
    fun refusesOtherFileIdentityAndOtherDrive() = runBlocking {
        for (fresh in listOf(remote("audio.ogg", unique = "changed"), remote("audio.ogg", chat = 20))) {
            val failure = TelegramException(400, "stale")
            var attempts = 0
            val client = fake({ attempts++; throw failure }, { fresh })
            val caught = runCatching {
                client.downloadWithReferenceRecovery("old", 17, 19, "stable").toList()
            }.exceptionOrNull()
            assertSame(failure, caught)
            assertEquals(1, attempts)
        }
    }

    @Test
    fun retriesAtMostOnceAndDoesNotRetryRateLimit() = runBlocking {
        for (code in listOf(400, 404, 429)) {
            var attempts = 0
            var lookups = 0
            val client = fake({ attempts++; throw TelegramException(code, "failed") }, {
                lookups++
                remote("audio.ogg")
            })
            val result = runCatching {
                client.downloadWithReferenceRecovery("old", 17, 19, "stable").toList()
            }
            assertTrue(result.isFailure)
            assertEquals(if (code == 429) 1 else 2, attempts)
            assertEquals(if (code == 429) 0 else 1, lookups)
        }
    }

    private fun fake(
        download: (String) -> TelegramDownloadEvent,
        lookup: () -> RemoteDocument?
    ): TelegramClient = Proxy.newProxyInstance(
        TelegramClient::class.java.classLoader,
        arrayOf(TelegramClient::class.java)
    ) { _, method, args ->
        when (method.name) {
            "downloadDocument" -> flow { emit(download(args[0] as String)) }
            "getDocument" -> lookup()
            else -> error("Unexpected call: ${method.name}")
        }
    } as TelegramClient
}
