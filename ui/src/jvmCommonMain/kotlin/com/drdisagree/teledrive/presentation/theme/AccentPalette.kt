package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import com.drdisagree.teledrive.domain.model.AccentPreset

/** The unmodified display scheme is also used to preview the Match theme choice. */
internal val LocalDisplayColorScheme = staticCompositionLocalOf<ColorScheme?> { null }
internal val LocalAccentGradient = staticCompositionLocalOf<List<Color>> { emptyList() }

internal fun AccentPreset.colors(customArgb: Int): List<Color> = when (this) {
    AccentPreset.MATCH_THEME -> emptyList()
    AccentPreset.OCEAN -> listOf(Color(0xFF429FE4))
    AccentPreset.MINT -> listOf(Color(0xFF49C49A))
    AccentPreset.SUNSET -> listOf(Color(0xFFF28C60))
    AccentPreset.LAVENDER -> listOf(Color(0xFFA79AE8))
    AccentPreset.ROSEWOOD -> listOf(Color(0xFFE28EA3))
    AccentPreset.NEUTRAL -> listOf(Color(0xFFBEBEBE))
    AccentPreset.AURORA_GRADIENT -> listOf(Color(0xFF54D7C0), Color(0xFF66B5EF), Color(0xFFB4A0EF))
    AccentPreset.SUNSET_GRADIENT -> listOf(Color(0xFFF5BB73), Color(0xFFF28B78), Color(0xFFDE80B1))
    AccentPreset.BERRY_GRADIENT -> listOf(Color(0xFFC392EC), Color(0xFFE696BD), Color(0xFFF2ADAB))
    AccentPreset.CUSTOM -> listOf(Color(customArgb or 0xFF000000.toInt()))
}

internal fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

private fun mix(a: Color, b: Color, amount: Float) = Color(
    red = a.red + (b.red - a.red) * amount,
    green = a.green + (b.green - a.green) * amount,
    blue = a.blue + (b.blue - a.blue) * amount,
    alpha = 1f
)

/** Adapt a foreground to at least 4.5:1 contrast on the current surfaces.
 * Preserve its hue as far as possible rather than using a fixed light or dark variant.
 */
internal fun readableAccent(color: Color, background: Color): Color =
    readableAccent(color, listOf(background))

internal fun readableAccent(color: Color, first: Color, second: Color): Color =
    readableAccent(color, listOf(first, second))

internal fun readableAccent(color: Color, backgrounds: List<Color>): Color {
    if (backgrounds.isEmpty()) return color
    fun score(candidate: Color) = backgrounds.minOf { contrastRatio(candidate, it) }
    val opaque = color.copy(alpha = 1f)
    if (score(opaque) >= 4.5f) return opaque
    val endpoint = if (score(Color.White) >= score(Color.Black)) Color.White else Color.Black
    if (score(endpoint) < 4.5f) {
        // A mixed light/dark background set cannot always share one readable foreground.
        return if (backgrounds.size > 1) readableAccent(opaque, backgrounds.first()) else endpoint
    }
    var low = 0f
    var high = 1f
    repeat(16) {
        val mid = (low + high) / 2f
        if (score(mix(opaque, endpoint, mid)) >= 4.5f) high = mid else low = mid
    }
    return mix(opaque, endpoint, high)
}

/** Never change the display palette's background, surface/container or outline roles.
 * Primary is also used by active switches, progress indicators, buttons and selection rings.
 */
internal fun ColorScheme.withForegroundAccent(preset: AccentPreset, customArgb: Int): ColorScheme {
    val colors = preset.colors(customArgb)
    if (colors.isEmpty()) return this
    val first = colors.first()
    val middle = colors[colors.size / 2]
    val last = colors.last()
    fun onNormal(c: Color) = readableAccent(c, listOf(surface, surfaceContainer, surfaceContainerHighest, background))
    val p = onNormal(first)
    val s = onNormal(middle)
    val t = onNormal(last)
    return copy(
        primary = p,
        onPrimary = readableAccent(onPrimary, p),
        secondary = s,
        onSecondary = readableAccent(onSecondary, s),
        tertiary = t,
        onTertiary = readableAccent(onTertiary, t),
        onBackground = readableAccent(middle, background),
        onSurface = onNormal(mix(middle, onSurface, 0.12f)),
        onSurfaceVariant = readableAccent(mix(last, onSurfaceVariant, 0.42f),
            listOf(surfaceVariant, surfaceContainerHighest, surface)),
        onPrimaryContainer = readableAccent(first, primaryContainer),
        onSecondaryContainer = readableAccent(middle, secondaryContainer),
        onTertiaryContainer = readableAccent(last, tertiaryContainer),
        inversePrimary = readableAccent(first, inverseSurface)
    )
}

/** Real gradient on small foreground-only layers, never on the page or card backgrounds. */
internal fun Modifier.foregroundGradient(colors: List<Color>): Modifier {
    if (colors.size < 2) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val brush = Brush.horizontalGradient(colors)
            onDrawWithContent {
                drawContent()
                drawRect(brush = brush, blendMode = BlendMode.SrcIn)
            }
        }
}
