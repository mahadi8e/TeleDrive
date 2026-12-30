package com.drdisagree.teledrive.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupSessionProgressTest {
    private fun session(total: Long = 5300, transferred: Long = 4100) = BackupSession(
        id = "session",
        trigger = BackupTrigger.MANUAL,
        status = BackupSessionStatus.RUNNING,
        totalFiles = 9,
        completedFiles = 3,
        failedFiles = 0,
        skippedFiles = 0,
        totalBytes = total,
        transferredBytes = transferred,
        startedAt = 0,
        completedAt = null
    )

    @Test fun percentageUsesCumulativeBytesNotFileCount() {
        val backup = session()
        assertEquals(4100f / 5300f, backup.byteProgress, 0.0001f)
        assertEquals(3f / 9f, backup.progress, 0.0001f)
    }

    @Test fun completedBytesContinueCountingAcrossFiles() {
        assertEquals(0.2f, session(1000, 200).byteProgress, 0.0001f)
        assertEquals(0.6f, session(1000, 600).byteProgress, 0.0001f)
        assertEquals(1f, session(1000, 1000).byteProgress, 0.0001f)
    }

    @Test fun invalidBytesAreClampedAndZeroByteSessionsUseFileProgress() {
        assertEquals(0f, session(1000, -10).byteProgress, 0f)
        assertEquals(1f, session(1000, 1100).byteProgress, 0f)
        assertEquals(3f / 9f, session(0, 0).byteProgress, 0.0001f)
        assertEquals(0f, session(0, 0).copy(totalFiles = 0, completedFiles = 0).byteProgress, 0f)
    }
}
