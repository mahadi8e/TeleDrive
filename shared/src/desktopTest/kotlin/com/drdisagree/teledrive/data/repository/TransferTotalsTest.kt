package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class TransferTotalsTest {

    private val harness = SyncHarness()
    private val transfers = harness.database.transferDao()

    @After
    fun tearDown() = harness.close()

    @Test
    fun `active totals exclude unrelated finished and failed transfers`() = runBlocking {
        transfers.upsert(transfer("a", TransferState.RUNNING, size = 100, done = 40))
        transfers.upsert(transfer("b", TransferState.QUEUED, size = 300, done = 0))
        transfers.upsert(transfer("c", TransferState.FAILED, size = 500, done = 200, created = 0))
        transfers.upsert(transfer("d", TransferState.COMPLETED, size = 700, done = 700, created = 0, completed = 0))
        val totals = transfers.observeActiveTotals(TEST_CHAT).first()
        assertEquals(2, totals.count)
        assertEquals(400L, totals.totalBytes)
        assertEquals(40L, totals.doneBytes)
    }

    @Test
    fun `retry failed queues every failed transfer again`() = runBlocking {
        transfers.upsert(transfer("a", TransferState.FAILED, size = 100, done = 30))
        transfers.upsert(transfer("b", TransferState.COMPLETED, size = 100, done = 100))
        assertEquals(1, transfers.retryFailed(now = 5, chatId = TEST_CHAT))
        val retried = transfers.byId("a")!!
        assertEquals(TransferState.QUEUED, retried.state)
        assertEquals(0L, retried.transferredBytes)
        assertEquals(TransferState.COMPLETED, transfers.byId("b")!!.state)
    }

    @Test
    fun `backup totals keep completed bytes across different enqueue chunks`() = runBlocking {
        transfers.upsert(transfer("old", TransferState.COMPLETED, 900, 900, "old", 1, 2))
        transfers.upsert(transfer("a", TransferState.RUNNING, 100, 60, "current", 10))
        transfers.upsert(transfer("b", TransferState.QUEUED, 300, 0, "current", 20))
        transfers.upsert(transfer("other", TransferState.COMPLETED, 500, 500, "current", 10, 30, TEST_CHAT + 1))

        assertTotals(2, 400, 60)
        transfers.setCompleted("a", completedAt = 30)
        assertTotals(1, 400, 100)
        transfers.claimQueued("b", now = 31)
        transfers.updateProgress("b", transferred = 120, speed = 0, updatedAt = 32)
        assertTotals(1, 400, 220)
        transfers.setCompleted("b", completedAt = 40)
        assertTotals(0, 0, 0)

        transfers.upsert(transfer("next", TransferState.QUEUED, 200, 0, "next", 50))
        assertTotals(1, 200, 0)
    }

    @Test
    fun `manual queue keeps the completed files until the batch drains`() = runBlocking {
        transfers.upsert(transfer("old", TransferState.COMPLETED, 700, 700, created = 1, completed = 9))
        transfers.upsert(transfer("a", TransferState.RUNNING, 100, 40, created = 10))
        transfers.upsert(transfer("b", TransferState.QUEUED, 300, 0, created = 10))
        assertTotals(2, 400, 40)
        transfers.setCompleted("a", completedAt = 20)
        assertTotals(1, 400, 100)
        transfers.setCompleted("b", completedAt = 30)
        assertTotals(0, 0, 0)
        transfers.upsert(transfer("new", TransferState.QUEUED, 50, 0, created = 40))
        assertTotals(1, 50, 0)
    }

    @Test
    fun `paused and failed files remain in the current backup total but cancelled files do not`() = runBlocking {
        transfers.upsert(transfer("a", TransferState.RUNNING, 100, 40, "current", 10))
        transfers.upsert(transfer("b", TransferState.PAUSED, 200, 10, "current", 10))
        transfers.upsert(transfer("c", TransferState.FAILED, 300, 100, "current", 10))
        transfers.upsert(transfer("d", TransferState.CANCELLED, 400, 300, "current", 10))
        assertTotals(1, 600, 50)
        transfers.setState("a", TransferState.PAUSED, updatedAt = 20)
        assertTotals(0, 0, 0)
        transfers.setState("a", TransferState.QUEUED, updatedAt = 30)
        assertTotals(1, 600, 50)
    }

    @Test
    fun `clearing history preserves current backup progress even while paused`() = runBlocking {
        transfers.upsert(transfer("old", TransferState.COMPLETED, 900, 900, "old", 1, 2))
        transfers.upsert(transfer("a", TransferState.COMPLETED, 100, 100, "current", 10, 20))
        transfers.upsert(transfer("b", TransferState.RUNNING, 300, 40, "current", 10))
        transfers.clearFinished(TEST_CHAT)
        assertEquals(null, transfers.byId("old"))
        assertTotals(1, 400, 140)

        transfers.setState("b", TransferState.PAUSED, updatedAt = 30)
        transfers.clearFinished(TEST_CHAT)
        assertEquals(TransferState.COMPLETED, transfers.byId("a")?.state)
        transfers.setState("b", TransferState.QUEUED, updatedAt = 40)
        assertTotals(1, 400, 140)

        transfers.setCompleted("b", completedAt = 50)
        transfers.clearFinished(TEST_CHAT)
        assertEquals(null, transfers.byId("a"))
        assertEquals(null, transfers.byId("b"))
        assertTotals(0, 0, 0)
    }

    @Test
    fun `clearing old manual history keeps current manual batch intact`() = runBlocking {
        transfers.upsert(transfer("old", TransferState.COMPLETED, 700, 700, created = 1, completed = 9))
        transfers.upsert(transfer("a", TransferState.COMPLETED, 100, 100, created = 10, completed = 20))
        transfers.upsert(transfer("b", TransferState.RUNNING, 300, 40, created = 10))
        transfers.clearFinished(TEST_CHAT)
        assertEquals(null, transfers.byId("old"))
        assertTotals(1, 400, 140)
    }

    private suspend fun assertTotals(count: Int, total: Long, done: Long) {
        val totals = transfers.observeActiveTotals(TEST_CHAT).first()
        assertEquals(count, totals.count)
        assertEquals(total, totals.totalBytes)
        assertEquals(done, totals.doneBytes)
    }

    private fun transfer(
        id: String,
        state: TransferState,
        size: Long,
        done: Long,
        session: String? = null,
        created: Long = 1,
        completed: Long? = null,
        chatId: Long = TEST_CHAT
    ) = TransferEntity(
        id = id,
        type = if (session == null) TransferType.UPLOAD else TransferType.BACKUP,
        fileId = id,
        displayName = id,
        localPath = null,
        chatId = chatId,
        messageId = null,
        remoteFileId = null,
        sizeBytes = size,
        transferredBytes = done,
        state = state,
        backupSessionId = session,
        createdAt = created,
        updatedAt = completed ?: created,
        completedAt = completed
    )
}
