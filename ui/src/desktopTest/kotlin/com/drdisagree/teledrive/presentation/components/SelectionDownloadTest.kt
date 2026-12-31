package com.drdisagree.teledrive.presentation.components

import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionDownloadTest {
    @Test
    fun remoteFilesCanBeDownloadedEvenWhenLocalCopyExists() {
        for (category in FileCategory.entries) {
            val file = DriveFile(
                id = "file", folderId = null, name = "example", sizeBytes = 5,
                mimeType = "application/octet-stream", category = category,
                localPath = "/local/example", contentHash = null,
                chatId = 1, messageId = 2, remoteFileId = "remote", remoteUniqueId = "unique",
                backupState = BackupState.BACKED_UP, isHidden = false, isArchived = false,
                isFavorite = false, isEncrypted = false, width = null, height = null,
                durationMs = null, trashedAt = null, createdAt = 1, modifiedAt = 1, addedAt = 1
            )
            assertTrue(SelectionCapabilities.of(listOf(file)).canDownload)
            assertTrue(SelectionCapabilities.of(listOf(file.copy(localPath = null))).canDownload)
            assertFalse(SelectionCapabilities.of(listOf(file.copy(chatId = null, messageId = null,
                remoteFileId = null, remoteUniqueId = null))).canDownload)
        }
    }
}
