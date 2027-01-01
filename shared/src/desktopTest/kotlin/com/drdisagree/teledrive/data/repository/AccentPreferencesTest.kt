package com.drdisagree.teledrive.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.data.local.preferences.PreferenceKeys
import com.drdisagree.teledrive.domain.model.AccentPreset
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AccentPreferencesTest {
    @Test
    fun legacyDisplayMigratesWithoutChangesAndCustomAccentPersists() = runBlocking {
        val store = object : DataStore<Preferences> {
            override val data = MutableStateFlow<Preferences>(mutablePreferencesOf(
                PreferenceKeys.THEME_COLOR to "AMOLED_BLACK",
                PreferenceKeys.THEME_STYLE to "MONOCHROME"
            ))
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(data.value).also { data.value = it }
        }
        val cipher = object : CredentialCipher {
            override fun encrypt(plaintext: ByteArray): ByteArray = error("unused")
            override fun decrypt(ciphertext: ByteArray): ByteArray = error("unused")
        }
        val repo = SettingsRepositoryImpl(store, cipher)
        assertEquals(AccentPreset.MATCH_THEME, repo.preferences.first().accentPreset)
        repo.update { it.copy(accentPreset = AccentPreset.CUSTOM, customAccentArgb = 0x0012AB34) }
        val restored = SettingsRepositoryImpl(store, cipher).preferences.first()
        assertEquals(AccentPreset.CUSTOM, restored.accentPreset)
        assertEquals(0xFF12AB34.toInt(), restored.customAccentArgb)
        assertEquals(ThemeColor.AMOLED_BLACK, restored.themeColor)
        assertEquals(ThemeStyle.MONOCHROME, restored.themeStyle)
    }
}
