package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.domain.model.AccentPreset
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.settings.parseCustomAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentPaletteTest {
    @Test
    fun allPresetsPreserveBackgroundsAndKeepTextReadable() {
        val bases = listOf(lightColorScheme(), darkColorScheme(),
            darkColorScheme().withReferenceBlack(ThemeColor.AMOLED_BLACK, true))
        for (base in bases) {
            assertSame(base, base.withForegroundAccent(AccentPreset.MATCH_THEME, 0))
            for (preset in AccentPreset.entries.filter { it != AccentPreset.MATCH_THEME }) {
                for (custom in listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF1234AB.toInt())) {
                    val scheme = base.withForegroundAccent(preset, custom)
                    assertEquals(base.background, scheme.background)
                    assertEquals(base.surface, scheme.surface)
                    assertEquals(base.surfaceTint, scheme.surfaceTint)
                    assertEquals(base.surfaceContainerLowest, scheme.surfaceContainerLowest)
                    assertEquals(base.surfaceContainerLow, scheme.surfaceContainerLow)
                    assertEquals(base.surfaceContainer, scheme.surfaceContainer)
                    assertEquals(base.surfaceContainerHigh, scheme.surfaceContainerHigh)
                    assertEquals(base.surfaceContainerHighest, scheme.surfaceContainerHighest)
                    assertEquals(base.surfaceVariant, scheme.surfaceVariant)
                    assertEquals(base.primaryContainer, scheme.primaryContainer)
                    assertEquals(base.secondaryContainer, scheme.secondaryContainer)
                    assertEquals(base.tertiaryContainer, scheme.tertiaryContainer)
                    assertEquals(base.error, scheme.error)
                    assertTrue(contrastRatio(scheme.onSurface, scheme.surface) >= 4.49f)
                    assertTrue(contrastRatio(scheme.onSurface, scheme.surfaceContainerHighest) >= 4.49f)
                    assertTrue(contrastRatio(scheme.onBackground, scheme.background) >= 4.49f)
                    assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.49f)
                    assertTrue(contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.49f)
                }
            }
        }
    }

    @Test
    fun gradientEndpointsAndCustomValuesAreDistinctAndValid() {
        val raw = AccentPreset.AURORA_GRADIENT.colors(0)
        assertEquals(3, raw.distinct().size)
        assertEquals(AccentPreset.CUSTOM, AccentPreset.entries.last())
        val black = darkColorScheme().withReferenceBlack(ThemeColor.AMOLED_BLACK, true)
        val a = black.withForegroundAccent(AccentPreset.MINT, 0)
        val b = black.withForegroundAccent(AccentPreset.ROSEWOOD, 0)
        assertNotEquals(a.primary, b.primary)
        assertEquals(Color.Black, b.background)
        assertEquals(0xFF12AB34.toInt(), parseCustomAccent("#12AB34"))
        assertNull(parseCustomAccent("#123"))
        assertNull(parseCustomAccent("GGGGGG"))
    }
}
