package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.domain.model.AppTheme
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.materialkolor.PaletteStyle

val ThemeColor.seedColor: Color
    get() = when (this) {
        ThemeColor.AUTO, ThemeColor.BLUE -> Color(0xFF2397FB)
        ThemeColor.TEAL -> Color(0xFF009688)
        ThemeColor.GREEN -> Color(0xFF4CAF50)
        ThemeColor.YELLOW -> Color(0xFFFFC107)
        ThemeColor.ORANGE -> Color(0xFFF57C00)
        ThemeColor.RED -> Color(0xFFE53935)
        ThemeColor.PINK -> Color(0xFFEC407A)
        ThemeColor.PURPLE -> Color(0xFF673AB7)
        ThemeColor.INDIGO -> Color(0xFF3F51B5)
        ThemeColor.BROWN -> Color(0xFF795548)
        ThemeColor.OCEAN -> Color(0xFF006D92)
        ThemeColor.MINT -> Color(0xFF25A77C)
        ThemeColor.SUNSET -> Color(0xFFF57848)
        ThemeColor.LAVENDER -> Color(0xFF8873D8)
        ThemeColor.ROSEWOOD -> Color(0xFFB76E79)
        ThemeColor.AMOLED_BLACK -> Color(0xFF8A8A8A)
    }

val ThemeStyle.paletteStyle: PaletteStyle
    get() = when (this) {
        ThemeStyle.TONAL_SPOT -> PaletteStyle.TonalSpot
        ThemeStyle.VIBRANT -> PaletteStyle.Vibrant
        ThemeStyle.EXPRESSIVE -> PaletteStyle.Expressive
        ThemeStyle.NEUTRAL -> PaletteStyle.Neutral
        ThemeStyle.MONOCHROME -> PaletteStyle.Monochrome
        ThemeStyle.FIDELITY -> PaletteStyle.Fidelity
        ThemeStyle.CONTENT -> PaletteStyle.Content
        ThemeStyle.RAINBOW -> PaletteStyle.Rainbow
        ThemeStyle.FRUIT_SALAD -> PaletteStyle.FruitSalad
    }

/** Curated palettes reuse existing persisted color and style preferences. */
internal val displayThemePalettes = linkedMapOf(
    ThemeColor.OCEAN to ThemeStyle.TONAL_SPOT,
    ThemeColor.MINT to ThemeStyle.VIBRANT,
    ThemeColor.SUNSET to ThemeStyle.EXPRESSIVE,
    ThemeColor.LAVENDER to ThemeStyle.TONAL_SPOT,
    ThemeColor.ROSEWOOD to ThemeStyle.FIDELITY,
    ThemeColor.AMOLED_BLACK to ThemeStyle.MONOCHROME
)

internal fun UserPreferences.withDisplayPalette(color: ThemeColor): UserPreferences {
    val style = displayThemePalettes[color] ?: return this
    return copy(
        themeColor = color,
        // AMOLED is a rendering preset, not a global color-style choice.
        // Preserve the previous accent style instead of persisting Monochrome.
        themeStyle = if (color == ThemeColor.AMOLED_BLACK) themeStyle else style,
        theme = if (color == ThemeColor.AMOLED_BLACK) AppTheme.DARK else theme,
        // The sampled black palette already owns its exact dark surface colors.
        pureBlack = if (color == ThemeColor.AMOLED_BLACK) false else pureBlack
    )
}

/** The black preset is neutral only while it is being rendered. */
internal fun ThemeStyle.forThemeColor(color: ThemeColor?): ThemeStyle =
    if (color == ThemeColor.AMOLED_BLACK) ThemeStyle.MONOCHROME else this

internal fun UserPreferences.matchesDisplayPalette(color: ThemeColor): Boolean =
    themeColor == color && if (color == ThemeColor.AMOLED_BLACK) {
        theme == AppTheme.DARK && !pureBlack
    } else {
        themeStyle == displayThemePalettes[color]
    }

/** A true black background and neutral surfaces matching the supplied reference. */
internal fun ColorScheme.withReferenceBlack(color: ThemeColor?, dark: Boolean): ColorScheme {
    if (color != ThemeColor.AMOLED_BLACK || !dark) return this
    return copy(
        primary = Color(0xFFD7D7D7),
        onPrimary = Color(0xFF151515),
        primaryContainer = Color(0xFF333333),
        onPrimaryContainer = Color(0xFFF0F0F0),
        secondary = Color(0xFFBDBDBD),
        onSecondary = Color(0xFF161616),
        secondaryContainer = Color(0xFF303030),
        onSecondaryContainer = Color(0xFFF0F0F0),
        tertiary = Color(0xFFC4C4C4),
        onTertiary = Color(0xFF181818),
        tertiaryContainer = Color(0xFF363636),
        onTertiaryContainer = Color(0xFFF0F0F0),
        background = Color.Black,
        onBackground = Color(0xFFF0F0F0),
        surface = Color.Black,
        onSurface = Color(0xFFF0F0F0),
        surfaceVariant = Color(0xFF252525),
        onSurfaceVariant = Color(0xFFBDBDBD),
        surfaceDim = Color.Black,
        surfaceBright = Color(0xFF2B2B2B),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF141414),
        surfaceContainer = Color(0xFF191919),
        surfaceContainerHigh = Color(0xFF191919),
        surfaceContainerHighest = Color(0xFF1F1F1F),
        outline = Color(0xFF777777),
        outlineVariant = Color(0xFF343434),
        surfaceTint = Color(0xFF888888),
        inverseSurface = Color(0xFFE5E5E5),
        inverseOnSurface = Color(0xFF191919),
        inversePrimary = Color(0xFF505050)
    )
}
