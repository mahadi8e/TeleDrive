package com.drdisagree.teledrive.presentation.preview

import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioQueueTest {
    private fun file(id: String) = DriveFile(
        id = id, folderId = null, name = "$id.m4a", sizeBytes = 32,
        mimeType = "audio/mp4", category = FileCategory.AUDIO,
        localPath = "/music/$id.m4a", contentHash = null, chatId = null,
        messageId = null, remoteFileId = null, remoteUniqueId = null,
        backupState = BackupState.NONE, isHidden = false, isArchived = false,
        isFavorite = false, isEncrypted = false, width = null, height = null,
        durationMs = null, trashedAt = null, createdAt = 0, modifiedAt = 0, addedAt = 0
    )

    @Test fun preservesViewOrderAndSelectedTrack() {
        val a = file("a")
        val b = file("b")
        val c = file("c")
        assertEquals(listOf(a, b, c), audioQueueFiles(b, listOf(a, b, c, b)))
    }

    @Test fun excludesPrivateDeletedNonAudioAndUnavailableFiles() {
        val a = file("a")
        val other = file("b")
        val remote = file("remote").copy(localPath = null, chatId = 42, messageId = 2, remoteFileId = "remote")
        val candidates = listOf(a, other.copy(isHidden = true), other.copy(trashedAt = 1),
            other.copy(category = FileCategory.VIDEO), other.copy(localPath = null), remote)
        assertEquals(listOf(a, remote), audioQueueFiles(a, candidates))
        assertTrue(audioQueueFiles(a.copy(isHidden = true), candidates).isEmpty())
    }

    @Test fun standaloneAudioCanBeOpenedWithoutUnrelatedQueue() {
        val selected = file("selected")
        assertEquals(listOf(selected), audioQueueFiles(selected, listOf(file("other"))))
    }
}
