package com.drdisagree.teledrive.presentation.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.AppTheme
import com.drdisagree.teledrive.domain.model.AccentPreset
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.presentation.settings.AccentColorPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AmoledColorPickerTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun pickingMintDoesNotReplaceAmoledDisplay() {
        val prefs = mutableStateOf(UserPreferences(theme = AppTheme.DARK,
            themeColor = ThemeColor.AMOLED_BLACK, themeStyle = ThemeStyle.MONOCHROME))
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    AccentColorPicker(
                        selected = prefs.value.accentPreset,
                        customArgb = prefs.value.customAccentArgb,
                        onSelect = { prefs.value = prefs.value.copy(accentPreset = it) },
                        onCustom = {}
                    )
                }
            }
        }
        rule.onNodeWithText("Mint").performClick()
        rule.runOnIdle {
            assertEquals(AccentPreset.MINT, prefs.value.accentPreset)
            assertEquals(ThemeColor.AMOLED_BLACK, prefs.value.themeColor)
            assertTrue(prefs.value.matchesDisplayPalette(ThemeColor.AMOLED_BLACK))
        }
    }
}
