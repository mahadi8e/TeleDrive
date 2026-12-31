package com.drdisagree.teledrive.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class UpdateNotificationPreferencesTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
    private val cipher = object : CredentialCipher {
        override fun encrypt(plaintext: ByteArray): ByteArray = error("unused")
        override fun decrypt(ciphertext: ByteArray): ByteArray = error("unused")
    }

    @Test fun notificationPreferenceDefaultsOnAndPersistsIndependently() = runBlocking {
        val store = MemoryStore()
        val repo = SettingsRepositoryImpl(store, cipher)
        assertTrue(repo.preferences.first().updateNotificationsEnabled)
        repo.update { it.copy(updateNotificationsEnabled = false) }
        val reopened = SettingsRepositoryImpl(store, cipher)
        assertFalse(reopened.preferences.first().updateNotificationsEnabled)
        assertTrue(reopened.preferences.first().updateCheckEnabled)
        reopened.update { it.copy(updateCheckEnabled = false, updateNotificationsEnabled = true) }
        assertTrue(repo.preferences.first().updateNotificationsEnabled)
        assertFalse(repo.preferences.first().updateCheckEnabled)
    }
}
