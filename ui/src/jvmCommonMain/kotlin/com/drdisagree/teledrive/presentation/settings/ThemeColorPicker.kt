package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.drdisagree.teledrive.presentation.components.HorizontalScrollbar
import com.drdisagree.teledrive.presentation.components.horizontalFadingEdges
import com.drdisagree.teledrive.presentation.components.wheelToHorizontalScroll
import com.drdisagree.teledrive.presentation.settings.components.ThemeColorTile
import com.drdisagree.teledrive.presentation.theme.paletteStyle
import com.drdisagree.teledrive.presentation.theme.forThemeColor
import com.drdisagree.teledrive.presentation.theme.platformColorScheme
import com.drdisagree.teledrive.presentation.theme.seedColor
import com.drdisagree.teledrive.presentation.theme.withReferenceBlack
import com.materialkolor.rememberDynamicColorScheme

@Composable
fun ThemeColorPicker(
    colors: List<ThemeColor>,
    labels: Map<ThemeColor, String>,
    selected: ThemeColor,
    style: ThemeStyle,
    onSelect: (ThemeColor) -> Unit,
    previewDark: Boolean = true,
    surfacePreview: Boolean = false,
    styleForColor: (ThemeColor) -> ThemeStyle = { style },
    matchesSelection: (ThemeColor) -> Boolean = { it == selected }
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = colors.indexOfFirst(matchesSelection).coerceAtLeast(0)
    )
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalFadingEdges(listState)
                .wheelToHorizontalScroll(listState)
        ) {
            items(colors, key = { it.name }) { color ->
                ThemeColorTile(
                    scheme = previewScheme(color, styleForColor(color), previewDark),
                    label = labels[color].orEmpty(),
                    selected = matchesSelection(color),
                    surfacePreview = surfacePreview,
                    onClick = { onSelect(color) }
                )
            }
        }
        HorizontalScrollbar(listState)
    }
}

@Composable
private fun previewScheme(color: ThemeColor, style: ThemeStyle, dark: Boolean): ColorScheme {
    val isDark = dark || color == ThemeColor.AMOLED_BLACK
    val scheme = (if (color == ThemeColor.AUTO) platformColorScheme(isDark) else null)
        ?: rememberDynamicColorScheme(
            seedColor = color.seedColor,
            isDark = isDark,
            style = style.forThemeColor(color).paletteStyle
        )
    return scheme.withReferenceBlack(color, isDark)
}
