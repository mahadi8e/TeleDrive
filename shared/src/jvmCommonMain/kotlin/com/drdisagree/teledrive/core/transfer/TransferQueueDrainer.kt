package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.domain.model.permitsBackup
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.network.NetworkMonitor
import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.core.power.PowerMonitor
import com.drdisagree.teledrive.data.local.dao.BackupDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.TransferDao
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Transient failures retry with exponential backoff; rate limits wait the server-given delay. */
class TransferQueueDrainer(
    private val transferDao: TransferDao,
    private val fileDao: FileDao,
    private val backupDao: BackupDao,
    private val transferExecutor: TransferExecutor,
    private val backupSessionTracker: BackupSessionTracker,
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkMonitor,
    private val powerMonitor: PowerMonitor,
    private val backupResumeScheduler: BackupResumeScheduler,
    private val damagedUploadNotifier: DamagedUploadNotifier,
    private val missingSourceCleaner: MissingSourceCleaner
) {

    private val claimLock = Mutex()
    private val executing = mutableMapOf<String, TransferType>()

    suspend fun drain(
        isStopped: () -> Boolean,
        onTerminalFailure: suspend (TransferEntity) -> Unit
    ): TransferDrainResult {
        var interrupted = false
        var backupsHeld = false

        try {
            coroutineScope {
                // Observe constraints only while the drainer is active.
                val holdObserver = launch {
                    combine(settingsRepository.preferences, networkMonitor.status, powerMonitor.charging) {
                        prefs, network, charging -> backupTransferHeld(prefs, network, charging)
                    }.distinctUntilChanged().collect { held ->
                        if (held) claimLock.withLock {
                            for ((id, type) in executing) {
                                if (type == TransferType.BACKUP && transferDao.requeueRunningBackup(id) > 0) {
                                    backupsHeld = true
                                }
                            }
                        }
                    }
                }
                try {
                    List(MAX_CONCURRENCY) { slot ->
                        launch {
                            while (true) {
                                if (isStopped()) {
                                    interrupted = true
                                    return@launch
                                }
                                val prefs = settingsRepository.preferences.first()
                                if (slot >= concurrencyOf(prefs)) {
                                    if (!awaitSlot(slot)) return@launch
                                    continue
                                }
                                val status = networkMonitor.currentStatus()
                                val blocked = status == NetworkStatus.UNAVAILABLE ||
                                        (status == NetworkStatus.METERED &&
                                                !prefs.allowMeteredTransfers)
                                if (blocked) {
                                    interrupted = true
                                    return@launch
                                }
                                val hold = BackupGate.hold(prefs, status, powerMonitor.isCharging())
                                val next = claimNextQueued(includeBackups = hold == null, prefs = prefs)
                                if (next == null) {
                                    if (needsResume(prefs, hold != null)) {
                                        backupsHeld = true
                                    }
                                    if (othersBusy()) {
                                        delay(IDLE_POLL_MS.milliseconds)
                                        continue
                                    }
                                    return@launch
                                }
                                try {
                                    runTransfer(next, prefs.transferRetryCount, onTerminalFailure)
                                } catch (e: CancellationException) {
                                    withContext(NonCancellable) {
                                        if (transferDao.requeueRunningBackup(next) > 0) backupsHeld = true
                                    }
                                    throw e
                                } finally {
                                    withContext(NonCancellable) {
                                        claimLock.withLock { executing.remove(next) }
                                    }
                                }
                            }
                        }
                    }.joinAll()
                } finally {
                    holdObserver.cancel()
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                if (needsResume(settingsRepository.preferences.first(), true)) scheduleResume()
            }
            throw e
        } catch (e: Throwable) {
            SafeLog.w(TAG, "Draining the transfer queue failed", e)
            interrupted = true
        }
        if (interrupted) {
            withContext(NonCancellable) {
                claimLock.withLock { executing.clear() }
                transferDao.requeueRunning()
            }
            if (needsResume(settingsRepository.preferences.first(), true)) scheduleResume()
            return TransferDrainResult.INTERRUPTED
        }
        if (backupsHeld && needsResume(settingsRepository.preferences.first(), true)) scheduleResume()
        return TransferDrainResult.COMPLETED
    }

    suspend fun hasRunnableWork(): Boolean {
        val prefs = settingsRepository.preferences.first()
        val hold = currentHold(prefs)
        if (nextClaimable(includeBackups = hold == null, prefs = prefs) != null) return true
        if (needsResume(prefs, hold != null)) scheduleResume()
        return false
    }

    private fun currentHold(prefs: UserPreferences) =
        BackupGate.hold(prefs, networkMonitor.currentStatus(), powerMonitor.isCharging())

    private suspend fun needsResume(prefs: UserPreferences, held: Boolean): Boolean {
        if (!held && (!prefs.autoBackupEnabled || !powerMonitor.isBatteryLow())) return false
        return transferDao.nextEligibleQueuedOf(
            listOf(TransferType.BACKUP), 1,
            scheduledAllowed = prefs.onboardingComplete && prefs.autoBackupEnabled,
            instantAllowed = prefs.instantBackupEnabled
        ).isNotEmpty()
    }

    private suspend fun scheduleResume() {
        val prefs = settingsRepository.preferences.first()
        backupResumeScheduler.resumeWhen(prefs.backupChargingOnly, prefs.backupWifiOnly || !prefs.allowMeteredTransfers)
    }

    private fun concurrencyOf(prefs: UserPreferences): Int =
        prefs.transferConcurrency.coerceIn(1, MAX_CONCURRENCY)

    /**
     * Raising the setting wakes a parked slot at once; returns false once the queue drains so the
     * slot can finish.
     */
    private suspend fun awaitSlot(slot: Int): Boolean {
        val widened = withTimeoutOrNull(SLOT_WAIT_MS.milliseconds) {
            settingsRepository.preferences.first { slot < concurrencyOf(it) }
        }
        if (widened != null) return true
        val prefs = settingsRepository.preferences.first()
        val hold = currentHold(prefs)
        return nextClaimable(includeBackups = hold == null, prefs = prefs) != null
    }

    private suspend fun nextClaimable(
        includeBackups: Boolean,
        prefs: UserPreferences,
        skip: Set<String> = emptySet(),
        includeUploads: Boolean = true
    ): TransferEntity? {
        val types = TransferType.entries.filter { type ->
            (includeBackups || type != TransferType.BACKUP) &&
                    (includeUploads || type.isIncoming)
        }
        if (types.isEmpty()) return null
        return transferDao.nextEligibleQueuedOf(
            types, skip.size + 1,
            scheduledAllowed = prefs.onboardingComplete && prefs.autoBackupEnabled && !powerMonitor.isBatteryLow(),
            instantAllowed = prefs.instantBackupEnabled
        ).firstOrNull { it.id !in skip }
    }

    /**
     * Pre-upload consent recheck with the latest settings: automatic backup
     * work only runs while auto backup (and, for instant-origin work, instant
     * backup) is still on. Manual backup sessions and manual uploads are
     * never held. Unknown-origin backup rows are treated as automatic.
     */
    private suspend fun consentHeld(transfer: TransferEntity, prefs: UserPreferences): Boolean {
        if (transfer.type != TransferType.BACKUP) return false
        val trigger = transfer.backupSessionId
            ?.let { backupDao.sessionById(it)?.trigger }
        return !prefs.permitsBackup(trigger)
    }

    private suspend fun claimNextQueued(includeBackups: Boolean, prefs: UserPreferences): String? = claimLock.withLock {
        val uploading = executing.values.any { !it.isIncoming }
        var next: TransferEntity
        do {
            next = nextClaimable(includeBackups, prefs, executing.keys, includeUploads = !uploading)
                ?: return@withLock null
        } while (transferDao.claimQueued(next.id, System.currentTimeMillis()) == 0)
        executing[next.id] = next.type
        next.id
    }

    private suspend fun othersBusy(): Boolean = claimLock.withLock { executing.isNotEmpty() }

    private suspend fun runTransfer(
        transferId: String,
        maxRetries: Int,
        onTerminalFailure: suspend (TransferEntity) -> Unit
    ) {
        var attempt = 0
        while (true) {
            val current = transferDao.byId(transferId) ?: return
            if (current.state != TransferState.RUNNING) return
            val prefs = settingsRepository.preferences.first()
            if (current.type == TransferType.BACKUP &&
                backupTransferHeld(prefs, networkMonitor.currentStatus(), powerMonitor.isCharging())
            ) {
                transferDao.requeueRunningBackup(transferId)
                return
            }
            if (consentHeld(current, prefs)) {
                // Auto/instant backup was turned off after this row was
                // claimed or while it backed off: park it back in the queue
                // untouched instead of uploading.
                markState(transferId, TransferState.QUEUED)
                refreshSession(current.backupSessionId)
                return
            }

            when (val outcome = transferExecutor.execute(current)) {
                is TransferOutcome.Completed -> {
                    refreshSession(current.backupSessionId)
                    return
                }

                is TransferOutcome.Paused -> {
                    if (transferDao.byId(transferId)?.state == TransferState.RUNNING) {
                        markState(transferId, TransferState.PAUSED)
                    }
                    return
                }

                is TransferOutcome.Canceled -> {
                    markState(transferId, TransferState.CANCELLED)
                    refreshSession(current.backupSessionId)
                    return
                }

                is TransferOutcome.SourceGone -> {
                    current.fileId?.let { fileId ->
                        withContext(NonCancellable) { missingSourceCleaner.purge(listOf(fileId)) }
                    }
                    return
                }

                is TransferOutcome.Failed -> {
                    if (transferDao.byId(transferId)?.state != TransferState.RUNNING) return
                    attempt++
                    if (attempt > maxRetries) {
                        withContext(NonCancellable) {
                            transferDao.setFailed(
                                transferId,
                                TransferState.FAILED,
                                outcome.message,
                                System.currentTimeMillis()
                            )
                            current.fileId?.let { fileId ->
                                fileDao.setBackupStateIfLocalOnly(fileId, BackupState.FAILED)
                            }
                            if (outcome.damaged) {
                                damagedUploadNotifier.report(current.displayName)
                            } else {
                                onTerminalFailure(current)
                            }
                        }
                        refreshSession(current.backupSessionId)
                        return
                    }
                    val backoffSeconds = outcome.retryAfterSeconds
                        ?: (BASE_BACKOFF_SECONDS shl (attempt - 1)).coerceAtMost(MAX_BACKOFF_SECONDS)
                    delay((backoffSeconds * 1000L).milliseconds)
                }
            }
        }
    }

    private suspend fun refreshSession(sessionId: String?) {
        withContext(NonCancellable) { backupSessionTracker.refresh(sessionId) }
    }

    private suspend fun markState(transferId: String, state: TransferState) {
        withContext(NonCancellable) {
            transferDao.setState(transferId, state, System.currentTimeMillis())
        }
    }

    private companion object {
        const val TAG = "TransferQueue"
        const val MAX_CONCURRENCY = 6
        const val SLOT_WAIT_MS = 5_000L
        const val IDLE_POLL_MS = 1_000L
        const val BASE_BACKOFF_SECONDS = 2
        const val MAX_BACKOFF_SECONDS = 300
    }
}

/** A live backup must stop for both backup-specific and global network restrictions. */
internal fun backupTransferHeld(prefs: UserPreferences, network: NetworkStatus, charging: Boolean): Boolean =
    network == NetworkStatus.UNAVAILABLE ||
            (network == NetworkStatus.METERED && !prefs.allowMeteredTransfers) ||
            BackupGate.hold(prefs, network, charging) != null
