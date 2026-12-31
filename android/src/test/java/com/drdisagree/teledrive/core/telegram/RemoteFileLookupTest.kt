package com.drdisagree.teledrive.core.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteFileLookupTest {
    @Test
    fun persistedRemoteIdsDoNotForceDocumentOrPhotoType() {
        for (id in listOf("audio-remote-id", "video-remote-id", "photo-remote-id", "document-remote-id")) {
            val request = remoteFileLookup(id)
            assertEquals(id, request.remoteFileId)
            assertNull(request.fileType)
        }
    }
}
