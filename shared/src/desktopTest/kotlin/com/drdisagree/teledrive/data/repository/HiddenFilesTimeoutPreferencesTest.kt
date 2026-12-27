package com.drdisagree.teledrive.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.data.local.preferences.PreferenceKeys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class HiddenFilesTimeoutPreferencesTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private val cipher = object : CredentialCipher {
        override fun encrypt(plaintext: ByteArray): ByteArray = error("unused")
        override fun decrypt(ciphertext: ByteArray): ByteArray = error("unused")
    }

    @Test
    fun selectedMinutesPersistIndependentlyAndInvalidPreferencesFailSafely() = runBlocking {
        val store = MemoryStore()
        val repository = SettingsRepositoryImpl(store, cipher)
        assertEquals(10, repository.preferences.first().hiddenFilesLockTimeoutMinutes)
        for (minutes in listOf(11, 12, 37, 60)) {
            repository.update { it.copy(hiddenFilesLockTimeoutMinutes = minutes, autoLockTimeoutMinutes = 5) }
            assertEquals(minutes, SettingsRepositoryImpl(store, cipher).preferences.first().hiddenFilesLockTimeoutMinutes)
        }
        assertEquals(60, SettingsRepositoryImpl(store, cipher).preferences.first().hiddenFilesLockTimeoutMinutes)
        assertEquals(5, repository.preferences.first().autoLockTimeoutMinutes)
        repository.update { it.copy(hiddenFilesLockTimeoutMinutes = 0) }
        assertEquals(10, repository.preferences.first().hiddenFilesLockTimeoutMinutes)
        store.data.value = mutablePreferencesOf(PreferenceKeys.HIDDEN_FILES_LOCK_TIMEOUT_MINUTES to 99)
        assertEquals(10, repository.preferences.first().hiddenFilesLockTimeoutMinutes)
    }
}
