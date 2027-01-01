package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.AccentPreset
import com.drdisagree.teledrive.presentation.components.HorizontalScrollbar
import com.drdisagree.teledrive.presentation.components.horizontalFadingEdges
import com.drdisagree.teledrive.presentation.components.wheelToHorizontalScroll
import com.drdisagree.teledrive.presentation.theme.LocalDisplayColorScheme
import com.drdisagree.teledrive.presentation.theme.colors
import com.drdisagree.teledrive.presentation.theme.readableAccent
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.accent_match_theme
import com.drdisagree.teledrive.resources.accent_neutral
import com.drdisagree.teledrive.resources.accent_aurora_gradient
import com.drdisagree.teledrive.resources.accent_sunset_gradient
import com.drdisagree.teledrive.resources.accent_berry_gradient
import com.drdisagree.teledrive.resources.accent_custom
import com.drdisagree.teledrive.resources.accent_custom_hex
import com.drdisagree.teledrive.resources.accent_custom_invalid
import com.drdisagree.teledrive.resources.accent_red
import com.drdisagree.teledrive.resources.accent_green
import com.drdisagree.teledrive.resources.accent_blue
import com.drdisagree.teledrive.resources.accent_sample
import com.drdisagree.teledrive.resources.accent_apply
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.palette_ocean
import com.drdisagree.teledrive.resources.palette_mint
import com.drdisagree.teledrive.resources.palette_sunset
import com.drdisagree.teledrive.resources.palette_lavender
import com.drdisagree.teledrive.resources.palette_rosewood
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun AccentColorPicker(
    selected: AccentPreset,
    customArgb: Int,
    onSelect: (AccentPreset) -> Unit,
    onCustom: () -> Unit
) {
    val base = LocalDisplayColorScheme.current ?: MaterialTheme.colorScheme
    val listState = rememberLazyListState(selected.ordinal)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().horizontalFadingEdges(listState).wheelToHorizontalScroll(listState)
        ) {
            items(AccentPreset.entries, key = { it.name }) { preset ->
                val raw = preset.colors(customArgb).ifEmpty { listOf(base.primary) }
                val colors = remember(raw, base) {
                    raw.map { readableAccent(it, base.surface, base.surfaceContainerHighest) }
                }
                val label = stringResource(when (preset) {
                    AccentPreset.MATCH_THEME -> Res.string.accent_match_theme
                    AccentPreset.OCEAN -> Res.string.palette_ocean
                    AccentPreset.MINT -> Res.string.palette_mint
                    AccentPreset.SUNSET -> Res.string.palette_sunset
                    AccentPreset.LAVENDER -> Res.string.palette_lavender
                    AccentPreset.ROSEWOOD -> Res.string.palette_rosewood
                    AccentPreset.NEUTRAL -> Res.string.accent_neutral
                    AccentPreset.AURORA_GRADIENT -> Res.string.accent_aurora_gradient
                    AccentPreset.SUNSET_GRADIENT -> Res.string.accent_sunset_gradient
                    AccentPreset.BERRY_GRADIENT -> Res.string.accent_berry_gradient
                    AccentPreset.CUSTOM -> Res.string.accent_custom
                })
                AccentTile(colors, label, preset == selected, preset == AccentPreset.CUSTOM) {
                    if (preset == AccentPreset.CUSTOM) onCustom() else onSelect(preset)
                }
            }
        }
        HorizontalScrollbar(listState)
    }
}

@Composable
private fun AccentTile(colors: List<Color>, label: String, selected: Boolean, custom: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(84.dp).clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(56.dp).border(2.dp,
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape).padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            val swatch = if (colors.size == 1) Modifier.background(colors.first(), CircleShape)
                else Modifier.background(Brush.linearGradient(colors), CircleShape)
            Box(Modifier.size(46.dp).then(swatch), contentAlignment = Alignment.Center) {
                if (selected || custom) {
                    val background = MaterialTheme.colorScheme.surfaceContainerHighest
                    Box(Modifier.size(24.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(if (selected) Icons.Filled.Check else Icons.Filled.Palette,
                            contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            maxLines = 2, color = MaterialTheme.colorScheme.onSurface)
    }
}

internal fun parseCustomAccent(hex: String): Int? {
    val value = hex.trim().removePrefix("#")
    if (value.length != 6 || !value.all { it in "0123456789abcdefABCDEF" }) return null
    return value.toIntOrNull(16)?.or(0xFF000000.toInt())
}

private fun hexColor(argb: Int) = "#%06X".format(argb and 0xFFFFFF)

@Composable
internal fun CustomAccentDialog(initialArgb: Int, onDismiss: () -> Unit, onApply: (Int) -> Unit) {
    var color by remember(initialArgb) { mutableStateOf(Color(initialArgb or 0xFF000000.toInt())) }
    var hex by remember(initialArgb) { mutableStateOf(hexColor(initialArgb)) }
    val valid = parseCustomAccent(hex) != null
    val base = LocalDisplayColorScheme.current ?: MaterialTheme.colorScheme
    fun setColor(next: Color) { color = next; hex = hexColor(next.toArgb()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.accent_custom)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(70.dp).background(base.surfaceContainerHighest, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.accent_sample), color = readableAccent(color, base.surfaceContainerHighest),
                        style = MaterialTheme.typography.headlineSmall)
                }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { next ->
                        if (next.length <= 7) {
                            hex = next
                            parseCustomAccent(next)?.let { color = Color(it) }
                        }
                    },
                    label = { Text(stringResource(Res.string.accent_custom_hex)) },
                    supportingText = { if (!valid) Text(stringResource(Res.string.accent_custom_invalid)) },
                    isError = !valid, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("${stringResource(Res.string.accent_red)}: ${(color.red * 255).roundToInt()}")
                Slider(value = color.red, onValueChange = { setColor(color.copy(red = it)) })
                Text("${stringResource(Res.string.accent_green)}: ${(color.green * 255).roundToInt()}")
                Slider(value = color.green, onValueChange = { setColor(color.copy(green = it)) })
                Text("${stringResource(Res.string.accent_blue)}: ${(color.blue * 255).roundToInt()}")
                Slider(value = color.blue, onValueChange = { setColor(color.copy(blue = it)) })
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { parseCustomAccent(hex)?.let(onApply) }) {
            Text(stringResource(Res.string.accent_apply))
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } }
    )
}
