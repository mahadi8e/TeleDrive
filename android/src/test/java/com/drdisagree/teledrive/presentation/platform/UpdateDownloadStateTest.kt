package com.drdisagree.teledrive.presentation.platform

import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateDownloadStateTest {
    @Test fun pendingRunningAndBlockedRemainDownloading() {
        for (state in listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)) {
            assertEquals(UpdateDownloadState.DOWNLOADING, classifyUpdateWork(state, false))
        }
    }

    @Test fun finishedDownloadShowsInstallAfterReopening() {
        assertEquals(UpdateDownloadState.READY, classifyUpdateWork(WorkInfo.State.SUCCEEDED, true))
        assertEquals(UpdateDownloadState.READY, classifyUpdateWork(null, true))
    }

    @Test fun missingFileNeverShowsInstall() {
        assertEquals(UpdateDownloadState.NOT_STARTED, classifyUpdateWork(WorkInfo.State.SUCCEEDED, false))
        assertEquals(UpdateDownloadState.NOT_STARTED, classifyUpdateWork(null, false))
    }

    @Test fun failedAndCancelledWorkCanBeRetried() {
        assertEquals(UpdateDownloadState.FAILED, classifyUpdateWork(WorkInfo.State.FAILED, false))
        assertEquals(UpdateDownloadState.FAILED, classifyUpdateWork(WorkInfo.State.CANCELLED, false))
    }
}
