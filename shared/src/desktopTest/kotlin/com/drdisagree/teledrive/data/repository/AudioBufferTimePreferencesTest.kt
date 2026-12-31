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

class AudioBufferTimePreferencesTest {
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
    fun audioBufferPersistsAndDefaultsToTwenty() = runBlocking {
        val store = MemoryStore()
        val repository = SettingsRepositoryImpl(store, cipher)
        assertEquals(20, repository.preferences.first().audioBufferSeconds)
        for (seconds in 20..120 step 5) {
            repository.update { it.copy(audioBufferSeconds = seconds, videoDoubleTapSeekSeconds = 15) }
            assertEquals(seconds, SettingsRepositoryImpl(store, cipher).preferences.first().audioBufferSeconds)
        }
        assertEquals(15, repository.preferences.first().videoDoubleTapSeekSeconds)
        repository.update { it.copy(audioBufferSeconds = 19) }
        assertEquals(20, repository.preferences.first().audioBufferSeconds)
        store.data.value = mutablePreferencesOf(PreferenceKeys.AUDIO_BUFFER_SECONDS to 121)
        assertEquals(20, repository.preferences.first().audioBufferSeconds)
    }
}
