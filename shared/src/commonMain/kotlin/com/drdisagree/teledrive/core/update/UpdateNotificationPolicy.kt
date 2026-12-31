package com.drdisagree.teledrive.core.update

import com.drdisagree.teledrive.domain.model.UserPreferences

val UserPreferences.canPostUpdateNotifications: Boolean
    get() = onboardingComplete && updateCheckEnabled && updateNotificationsEnabled

fun UserPreferences.shouldNotifyUpdate(version: String): Boolean =
    canPostUpdateNotifications && version.isNotBlank() &&
        version != notifiedUpdateVersion && version != skippedUpdateVersion
