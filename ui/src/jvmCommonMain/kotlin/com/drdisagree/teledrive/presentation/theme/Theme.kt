package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.drdisagree.teledrive.domain.model.AccentPreset
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.materialkolor.rememberDynamicColorScheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TeleDriveTheme(
    darkTheme: Boolean = systemDarkTheme(),
    themeColor: ThemeColor? = null,
    themeStyle: ThemeStyle = ThemeStyle.VIBRANT,
    pureBlack: Boolean = false,
    accentPreset: AccentPreset = AccentPreset.MATCH_THEME,
    customAccentArgb: Int = AccentPreset.DEFAULT_CUSTOM_ARGB,
    content: @Composable () -> Unit
) {
    val useSystem = themeColor == null || themeColor == ThemeColor.AUTO
    val baseScheme = (if (useSystem) platformColorScheme(darkTheme) else null)
        ?: rememberDynamicColorScheme(
            seedColor = (themeColor ?: ThemeColor.BLUE).seedColor,
            isDark = darkTheme,
            style = themeStyle.forThemeColor(themeColor).paletteStyle
        )
    val themedScheme = baseScheme.withReferenceBlack(themeColor, darkTheme)
    val displayScheme = if (darkTheme && pureBlack) themedScheme.toPureBlack() else themedScheme
    val colorScheme = remember(displayScheme, accentPreset, customAccentArgb) {
        displayScheme.withForegroundAccent(accentPreset, customAccentArgb)
    }
    val gradient = remember(accentPreset, customAccentArgb) {
        accentPreset.colors(customAccentArgb).takeIf { it.size > 1 }.orEmpty()
    }

    PlatformThemeSideEffects(darkTheme)

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = TeleDriveTypography,
        shapes = TeleDriveShapes,
    ) {
        CompositionLocalProvider(
            LocalDisplayColorScheme provides displayScheme,
            LocalAccentGradient provides gradient,
            content = content
        )
    }
}
