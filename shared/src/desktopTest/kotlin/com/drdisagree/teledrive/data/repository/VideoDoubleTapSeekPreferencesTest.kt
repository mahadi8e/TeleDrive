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

class VideoDoubleTapSeekPreferencesTest {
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
    fun seekIntervalPersistsIndependentlyAndDefaultsToTen() = runBlocking {
        val store = MemoryStore()
        val repository = SettingsRepositoryImpl(store, cipher)
        assertEquals(10, repository.preferences.first().videoDoubleTapSeekSeconds)
        for (seconds in 3..20) {
            repository.update { it.copy(videoDoubleTapSeekSeconds = seconds, resumePlayback = false) }
            assertEquals(seconds, SettingsRepositoryImpl(store, cipher).preferences.first().videoDoubleTapSeekSeconds)
        }
        assertEquals(false, repository.preferences.first().resumePlayback)
        repository.update { it.copy(videoDoubleTapSeekSeconds = 2) }
        assertEquals(10, repository.preferences.first().videoDoubleTapSeekSeconds)
        store.data.value = mutablePreferencesOf(PreferenceKeys.VIDEO_DOUBLE_TAP_SEEK_SECONDS to 21)
        assertEquals(10, repository.preferences.first().videoDoubleTapSeekSeconds)
    }
}
