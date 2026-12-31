package com.drdisagree.teledrive.core.update

import com.drdisagree.teledrive.domain.model.UserPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotificationPolicyTest {
    @Test fun newReleaseIsEligibleByDefaultAfterOnboarding() {
        val prefs = UserPreferences(onboardingComplete = true)
        assertTrue(prefs.updateNotificationsEnabled)
        assertTrue(prefs.shouldNotifyUpdate("1.8.13"))
        assertFalse(prefs.shouldNotifyUpdate(""))
        assertFalse(prefs.copy(onboardingComplete = false).shouldNotifyUpdate("1.8.13"))
    }

    @Test fun automaticChecksAndNotificationsAreIndependentPreferences() {
        val prefs = UserPreferences(onboardingComplete = true)
        assertFalse(prefs.copy(updateNotificationsEnabled = false).shouldNotifyUpdate("1.8.13"))
        assertFalse(prefs.copy(updateCheckEnabled = false).shouldNotifyUpdate("1.8.13"))
    }

    @Test fun onlyPostedOrSkippedVersionsAreSuppressed() {
        val prefs = UserPreferences(onboardingComplete = true)
        assertTrue(prefs.shouldNotifyUpdate("1.8.13"))
        assertFalse(prefs.copy(notifiedUpdateVersion = "1.8.13").shouldNotifyUpdate("1.8.13"))
        assertFalse(prefs.copy(skippedUpdateVersion = "1.8.13").shouldNotifyUpdate("1.8.13"))
        assertTrue(prefs.copy(notifiedUpdateVersion = "1.8.13").shouldNotifyUpdate("1.8.14"))
        assertTrue(prefs.copy(skippedUpdateVersion = "1.8.13").shouldNotifyUpdate("1.8.14"))
    }
}
