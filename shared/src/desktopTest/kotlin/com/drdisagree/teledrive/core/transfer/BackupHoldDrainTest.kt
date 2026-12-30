package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.model.BackupSessionStatus
import com.drdisagree.teledrive.data.local.entity.BackupSessionEntity
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.drdisagree.teledrive.core.crypto.SecureFileDeleter
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.data.local.database.TeleDriveDatabase
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.data.remote.telegram.ManifestCodec
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.data.repository.CountingScheduler
import com.drdisagree.teledrive.data.repository.FakeSettings
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.testing.testDriveKeys
import com.drdisagree.teledrive.testing.unused
import java.io.File
import java.nio.file.Files
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupHoldDrainTest {

    private val dbFile = File.createTempFile("teledrive-drain", ".db")
    private val database: TeleDriveDatabase = Room.databaseBuilder<TeleDriveDatabase>(name = dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val transfers = database.transferDao()
    private val resume = RecordingBackupResumeScheduler()

    @After
    fun tearDown() {
        database.close()
        dbFile.delete()
    }

    @Test
    fun `backups wait for the charger while the user's own uploads still run`() = runBlocking {
        queue("backup", TransferType.BACKUP)
        queue("upload", TransferType.UPLOAD)
        val drainer = drainer(UserPreferences(onboardingComplete = true, autoBackupEnabled = true, instantBackupEnabled = true, backupChargingOnly = true), charging = false)

        drainer.drain(isStopped = { false }, onTerminalFailure = {})

        assertEquals(TransferState.QUEUED, transfers.byId("backup")!!.state)
        assertEquals(TransferState.FAILED, transfers.byId("upload")!!.state)
        assertEquals(listOf(true to false), resume.requests)
    }

    @Test
    fun `backups run once the charger is plugged in`() = runBlocking {
        database.backupDao().upsertSession(
            BackupSessionEntity("scheduled", BackupTrigger.SCHEDULED, BackupSessionStatus.RUNNING, startedAt = 1)
        )
        queue("backup", TransferType.BACKUP, sessionId = "scheduled")
        val drainer = drainer(
            UserPreferences(onboardingComplete = true, autoBackupEnabled = true, backupChargingOnly = true),
            charging = true
        )

        drainer.drain(isStopped = { false }, onTerminalFailure = {})

        assertEquals(TransferState.FAILED, transfers.byId("backup")!!.state)
        assertTrue(resume.requests.isEmpty())
    }

    @Test
    fun `wifi only backups wait on mobile data`() = runBlocking {
        queue("backup", TransferType.BACKUP)
        queue("download", TransferType.DOWNLOAD)
        val drainer = drainer(
            UserPreferences(onboardingComplete = true, autoBackupEnabled = true, instantBackupEnabled = true, backupWifiOnly = true),
            charging = true,
            network = NetworkStatus.METERED
        )

        drainer.drain(isStopped = { false }, onTerminalFailure = {})

        assertEquals(TransferState.QUEUED, transfers.byId("backup")!!.state)
        assertEquals(TransferState.FAILED, transfers.byId("download")!!.state)
        assertEquals(listOf(false to true), resume.requests)
    }

    @Test
    fun `a queue holding only waiting backups starts no work and schedules the resume`() = runBlocking {
        queue("backup", TransferType.BACKUP)
        val drainer = drainer(UserPreferences(onboardingComplete = true, autoBackupEnabled = true, instantBackupEnabled = true, backupChargingOnly = true), charging = false)

        assertFalse(drainer.hasRunnableWork())
        assertEquals(listOf(true to false), resume.requests)
    }

    @Test
    fun `a parked slot does not wait forever on held backups`() = runBlocking {
        queue("backup", TransferType.BACKUP)
        val drainer = drainer(
            UserPreferences(onboardingComplete = true, autoBackupEnabled = true, instantBackupEnabled = true, backupChargingOnly = true, transferConcurrency = 1),
            charging = false
        )

        withTimeout(20.seconds) { drainer.drain(isStopped = { false }, onTerminalFailure = {}) }

        assertEquals(TransferState.QUEUED, transfers.byId("backup")!!.state)
    }

    @Test
    fun `an upload whose file was deleted is removed instead of failing`() = runBlocking {
        val folder = Files.createTempDirectory("drain-source").toFile()
        try {
            database.fileDao().upsert(
                FileEntity(
                    id = "file",
                    folderId = null,
                    name = "gone.jpg",
                    sizeBytes = 1,
                    mimeType = "image/jpeg",
                    category = FileCategory.IMAGE,
                    localPath = File(folder, "gone.jpg").absolutePath,
                    contentHash = null,
                    chatId = null,
                    messageId = null,
                    remoteFileId = null,
                    remoteUniqueId = null,
                    backupState = BackupState.QUEUED,
                    createdAt = 1,
                    modifiedAt = 1,
                    addedAt = 1
                )
            )
            queue("upload", TransferType.UPLOAD, fileId = "file")

            drainer(UserPreferences(), charging = true).drain(isStopped = { false }, onTerminalFailure = {})

            assertNull(transfers.byId("upload"))
            assertNull(database.fileDao().byId("file"))
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `holding backups puts running backups back in the queue and leaves other uploads running`() =
        runBlocking {
            queue("backup", TransferType.BACKUP)
            queue("upload", TransferType.UPLOAD)
            transfers.setState("backup", TransferState.RUNNING, 2)
            transfers.setState("upload", TransferState.RUNNING, 2)

            transfers.requeueRunningBackups()

            assertEquals(TransferState.QUEUED, transfers.byId("backup")!!.state)
            assertEquals(TransferState.RUNNING, transfers.byId("upload")!!.state)
        }

    @Test
    fun individualBackupRequeueDoesNotChangeManualOrCompletedTransfers() = runBlocking {
        queue("backup", TransferType.BACKUP)
        queue("upload", TransferType.UPLOAD)
        queue("done", TransferType.BACKUP)
        transfers.setState("backup", TransferState.RUNNING, 2)
        transfers.setState("upload", TransferState.RUNNING, 2)
        transfers.setState("done", TransferState.COMPLETED, 2)

        assertEquals(1, transfers.requeueRunningBackup("backup"))
        assertEquals(0, transfers.requeueRunningBackup("upload"))
        assertEquals(0, transfers.requeueRunningBackup("done"))
        assertEquals(TransferState.QUEUED, transfers.byId("backup")!!.state)
        assertEquals(TransferState.RUNNING, transfers.byId("upload")!!.state)
        assertEquals(TransferState.COMPLETED, transfers.byId("done")!!.state)
    }

    @Test
    fun `queued automatic backup is held after auto backup is turned off`() = runBlocking {
        database.backupDao().upsertSession(
            BackupSessionEntity(
                id = "auto", trigger = BackupTrigger.AUTOMATIC,
                status = BackupSessionStatus.RUNNING, startedAt = 1
            )
        )
        queue("backup", TransferType.BACKUP, sessionId = "auto")
        queue("upload", TransferType.UPLOAD)
        val drainer = drainer(
            UserPreferences(onboardingComplete = true, autoBackupEnabled = false),
            charging = true
        )
        drainer.drain(isStopped = { false }, onTerminalFailure = {})
        assertEquals(TransferState.QUEUED, transfers.byId("backup")!!.state)
        assertEquals(TransferState.FAILED, transfers.byId("upload")!!.state)
    }

    @Test
    fun disabledAutoDoesNotScheduleResumeWhenUnplugged() = runBlocking {
        queue("backup", TransferType.BACKUP)
        val drainer = drainer(UserPreferences(backupChargingOnly = true), charging = false)
        assertFalse(drainer.hasRunnableWork())
        assertTrue(resume.requests.isEmpty())
    }

    @Test fun manualAfter199() = runBlocking { checkHold(199) }
    @Test fun manualAfter200() = runBlocking { checkHold(200) }
    @Test fun manualAfter201() = runBlocking { checkHold(201) }

    private suspend fun checkHold(count: Int) {
        database.backupDao().upsertSession(
            BackupSessionEntity(id="auto", trigger = BackupTrigger.AUTOMATIC,
                status = BackupSessionStatus.RUNNING, startedAt = 1)
        )
        repeat(count) { queue("auto-$it",TransferType.BACKUP,sessionId="auto") }
        queue("manual", TransferType.UPLOAD)
        transfers.upsert(transfers.byId("manual")!!.copy(createdAt = 50000))
        val runner = drainer(UserPreferences(onboardingComplete=true, autoBackupEnabled=false), charging=true)
        val runnable = runner.hasRunnableWork()
        assertTrue("Manual upload behind $count paused backups must still be eligible",runnable)
    }    @Test
    fun manualSessionCanRunWithBothSwitchesOff() = runBlocking {
        database.backupDao().upsertSession(
            BackupSessionEntity("manual", BackupTrigger.MANUAL, BackupSessionStatus.RUNNING, startedAt = 1)
        )
        queue("manual-backup", TransferType.BACKUP, sessionId = "manual")
        assertTrue(drainer(UserPreferences(onboardingComplete = true), charging = true).hasRunnableWork())
    }

    private suspend fun queue(
        id: String,
        type: TransferType,
        fileId: String? = null,
        sessionId: String? = null
    ) {
        transfers.upsert(
            TransferEntity(
                id = id,
                type = type,
                fileId = fileId,
                displayName = id,
                localPath = null,
                chatId = null,
                messageId = null,
                remoteFileId = null,
                sizeBytes = 1,
                state = TransferState.QUEUED,
                backupSessionId = sessionId,
                createdAt = 1,
                updatedAt = 1
            )
        )
    }

    private fun drainer(
        prefs: UserPreferences,
        charging: Boolean,
        network: NetworkStatus = NetworkStatus.UNMETERED
    ): TransferQueueDrainer {
        val settings = FakeSettings(prefs.copy(transferRetryCount = 0))
        val codec = ManifestCodec(StreamCrypto(), testDriveKeys())
        val partUploader = PartUploader(
            storagePaths = unused(),
            telegramClient = unused(),
            filePartDao = database.filePartDao(),
            manifestCodec = codec,
            streamCrypto = StreamCrypto(),
            driveKeys = testDriveKeys(),
            thumbnailStore = unused(),
            dispatchers = unused(),
            pendingDeleteDao = database.pendingDeleteDao(),
            publishScheduler = unused()
        )
        val executor = TransferExecutor(
            backupGuard = BackupUploadGuard(unused(), unused(), unused(), unused(), unused(), unused()),
            messages = namedErrorMessages(),
            storagePaths = unused(),
            telegramClient = unused(),
            transferDao = transfers,
            fileDao = database.fileDao(),
            backupDao = database.backupDao(),
            manifestCodec = codec,
            folderPathResolver = FolderPathResolver(
                database.folderDao(),
                ActiveChannel(settings),
                database.folderTombstoneDao()
            ),
            thumbnailStore = unused(),
            streamCrypto = StreamCrypto(),
            driveKeys = testDriveKeys(settings = settings),
            downloadWriter = unused(),
            fileImporter = unused(),
            settingsRepository = settings,
            filePartDao = database.filePartDao(),
            partUploader = partUploader,
            partDownloader = PartDownloader(
                unused(), database.filePartDao(), StreamCrypto(), testDriveKeys(), unused()
            ),
            previewUploader = testPreviewUploader(database),
            localCopyDeleter = unused(),
            uploadVerifier = UploadVerifier(unused(), StreamCrypto(), testDriveKeys()),
            publishScheduler = CountingScheduler()
        )
        return TransferQueueDrainer(
            transferDao = transfers,
            fileDao = database.fileDao(),
            backupDao = database.backupDao(),
            transferExecutor = executor,
            backupSessionTracker = NoOpBackupSessionTracker(),
            settingsRepository = settings,
            networkMonitor = FakeNetworkMonitor(network),
            powerMonitor = FakePowerMonitor(charging),
            backupResumeScheduler = resume,
            damagedUploadNotifier = {},
            missingSourceCleaner = MissingSourceCleaner(
                fileDao = database.fileDao(),
                transferDao = transfers,
                backupDao = database.backupDao(),
                partUploader = partUploader,
                thumbnailDao = database.thumbnailDao(),
                secureFileDeleter = SecureFileDeleter(),
                backupSessionTracker = NoOpBackupSessionTracker()
            )
        )
    }
}
