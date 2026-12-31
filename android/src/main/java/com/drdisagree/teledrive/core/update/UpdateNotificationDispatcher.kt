package com.drdisagree.teledrive.core.update

import android.content.Context
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.core.common.AppNotifications
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One dispatcher for both foreground checks and background work. */
class UpdateNotificationDispatcher(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val appNotifications: AppNotifications
) {
    private val lock = Mutex()

    suspend fun notifyIfNeeded(release: AppRelease?): Unit = lock.withLock {
        val prefs = settingsRepository.preferences.first()
        if (!prefs.canPostUpdateNotifications) {
            appNotifications.cancelUpdate()
            return@withLock
        }
        if (release == null || !prefs.shouldNotifyUpdate(release.version)) return@withLock
        appNotifications.createChannels()
        val posted = appNotifications.notifyUpdate(
            title = context.getString(R.string.notification_update_title),
            message = context.getString(
                R.string.notification_update_message,
                context.getString(R.string.app_name),
                release.version
            ),
            version = release.version
        )
        // Do not consume the version if Android is denying or blocking notifications.
        if (posted) settingsRepository.update { it.copy(notifiedUpdateVersion = release.version) }
    }
}
