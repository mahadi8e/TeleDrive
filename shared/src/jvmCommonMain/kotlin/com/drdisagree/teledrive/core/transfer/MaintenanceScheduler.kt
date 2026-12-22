package com.drdisagree.teledrive.core.transfer

interface MaintenanceScheduler {

    /** Logout/reset: stop every automatic job until the next scheduleAll. */
    fun cancelAutomaticWork() {}

    fun scheduleUpdateCheck(enabled: Boolean)

    fun scheduleAll(
        backupEnabled: Boolean,
        backupIntervalHours: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        instantBackup: Boolean = false,
        updateChecks: Boolean = true
    )
}
