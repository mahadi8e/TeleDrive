package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.domain.model.UserPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticBackupSafetyTest {
    @Test
    fun temporaryFailuresRetryWithinLimit() {
        listOf(
            AppError.NetworkUnavailable, AppError.Timeout(),
            AppError.RateLimited(30), AppError.TelegramError(500, "Server"),
            AppError.TelegramError(429, "Limited")
        ).forEach {
            assertTrue(shouldRetryAutomaticBackup(it, 0))
            assertTrue(shouldRetryAutomaticBackup(it, 2))
            assertFalse(shouldRetryAutomaticBackup(it, 3))
        }
    }

    @Test
    fun permanentFailuresNeverRetry() {
        listOf(
            AppError.AuthenticationRequired, AppError.InvalidApiCredentials,
            AppError.BackupAlreadyRunning, AppError.BackupFoldersUnreadable,
            AppError.PermissionDenied(), AppError.TelegramError(403, "Forbidden")
        ).forEach { assertFalse(shouldRetryAutomaticBackup(it, 0)) }
    }

    @Test
    fun runningBackupFollowsNetworkAndChargingConstraints() {
        val prefs = UserPreferences(backupChargingOnly = true, backupWifiOnly = true)
        assertFalse(backupTransferHeld(prefs, NetworkStatus.UNMETERED, true))
        assertTrue(backupTransferHeld(prefs, NetworkStatus.UNMETERED, false))
        assertTrue(backupTransferHeld(prefs, NetworkStatus.METERED, true))
        assertTrue(backupTransferHeld(UserPreferences(), NetworkStatus.UNAVAILABLE, true))
        assertTrue(backupTransferHeld(UserPreferences(allowMeteredTransfers = false), NetworkStatus.METERED, true))
        assertFalse(backupTransferHeld(UserPreferences(), NetworkStatus.METERED, true))
    }
}
