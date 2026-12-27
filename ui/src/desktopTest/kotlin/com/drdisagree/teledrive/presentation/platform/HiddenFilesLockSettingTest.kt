package com.drdisagree.teledrive.presentation.platform

import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.model.HiddenFilesLockTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenFilesLockSettingTest {
    @Test
    fun defaultHiddenLockIsSeparateFromAppLock() {
        val prefs = UserPreferences()
        assertTrue(prefs.hiddenFilesLockEnabled)
        assertEquals(false, prefs.appLockEnabled)
        assertEquals(false, prefs.copy(hiddenFilesLockEnabled = false).appLockEnabled)
    }

    @Test
    fun timeoutDefaultsToTenAndOnlyAllowsTenThroughSixty() {
        assertEquals(10, UserPreferences().hiddenFilesLockTimeoutMinutes)
        assertEquals(listOf(10, 20, 30, 40, 50, 60), HiddenFilesLockTimeout.options)
        HiddenFilesLockTimeout.options.forEach { assertEquals(it, HiddenFilesLockTimeout.validated(it)) }
        listOf(null, -1, 0, 1, 61, Int.MAX_VALUE).forEach {
            assertEquals(10, HiddenFilesLockTimeout.validated(it))
        }
        // Whole-app timeout is independent of the Hidden Files session.
        assertEquals(5, UserPreferences(hiddenFilesLockTimeoutMinutes = 60).autoLockTimeoutMinutes)
    }

    @Test
    fun enablingDoesNotRequireVerification() {
        val gate = DeviceOwnerGate { _, _, _, _ -> error("enabling requested verification") }
        var changed: Boolean? = null
        requestHiddenFilesLockChange(true, gate, "", "", {}) { changed = it }
        assertEquals(true, changed)
    }

    @Test
    fun disablingIsNotAppliedUntilConfirmed() {
        var changed: Boolean? = null
        lateinit var confirm: () -> Unit
        lateinit var deny: (String?) -> Unit
        val gate = DeviceOwnerGate { _, _, onDenied, onConfirmed ->
            deny = onDenied
            confirm = onConfirmed
        }
        requestHiddenFilesLockChange(false, gate, "", "", {}) { changed = it }
        assertEquals(null, changed)
        deny(null)
        assertEquals(null, changed)
        requestHiddenFilesLockChange(false, gate, "", "", {}) { changed = it }
        confirm()
        assertEquals(false, changed)
    }
}
