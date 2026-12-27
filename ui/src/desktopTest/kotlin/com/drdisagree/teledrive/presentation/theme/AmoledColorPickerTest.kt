package com.drdisagree.teledrive.presentation.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.AppTheme
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.presentation.settings.ThemeColorPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class AmoledColorPickerTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun legacyAmoledSwatchesAreColorfulAndSelectingAnotherColorRecoversStyle() {
        val prefs = mutableStateOf(
            UserPreferences(theme = AppTheme.DARK, themeColor = ThemeColor.AMOLED_BLACK,
                themeStyle = ThemeStyle.MONOCHROME)
        )
        val colors = listOf(ThemeColor.BLUE, ThemeColor.TEAL, ThemeColor.GREEN, ThemeColor.AMOLED_BLACK)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MaterialTheme {
                    Box(Modifier.width(360.dp)) {
                        val current = prefs.value
                        ThemeColorPicker(
                            colors = colors,
                            labels = colors.associateWith { it.name },
                            selected = current.themeColor ?: ThemeColor.BLUE,
                            style = current.themeStyle,
                            styleForColor = { current.accentPreviewStyle(it) },
                            onSelect = { prefs.value = prefs.value.withAccentColor(it) }
                        )
                    }
                }
            }
        }
        val blue = swatch("BLUE")
        val green = swatch("GREEN")
        assertTrue(chroma(blue) > 0.05f)
        assertTrue(chroma(green) > 0.05f)
        assertNotEquals(blue, green)

        rule.onNodeWithText("GREEN").performClick()
        rule.runOnIdle {
            assertEquals(ThemeColor.GREEN, prefs.value.themeColor)
            assertNotEquals(ThemeStyle.MONOCHROME, prefs.value.themeStyle)
        }
        rule.onNodeWithText("AMOLED_BLACK").performClick()
        rule.runOnIdle { assertEquals(ThemeColor.AMOLED_BLACK, prefs.value.themeColor) }
        assertTrue(chroma(swatch("BLUE")) > 0.05f)
        rule.onNodeWithText("TEAL").performClick()
        rule.runOnIdle {
            assertEquals(ThemeColor.TEAL, prefs.value.themeColor)
            assertNotEquals(ThemeStyle.MONOCHROME, prefs.value.themeStyle)
        }
    }

    private fun swatch(label: String): Color {
        val pixels = rule.onNodeWithText(label).captureToImage().toPixelMap()
        // Center of the upper half of the circular swatch, away from label and border.
        return pixels[pixels.width / 2, 25]
    }

    private fun chroma(value: Color): Float =
        maxOf(value.red, value.green, value.blue) - minOf(value.red, value.green, value.blue)
}
