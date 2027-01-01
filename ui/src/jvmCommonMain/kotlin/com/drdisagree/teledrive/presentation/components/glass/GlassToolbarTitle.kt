package com.drdisagree.teledrive.presentation.components.glass

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import com.drdisagree.teledrive.presentation.theme.LocalAccentGradient
import com.drdisagree.teledrive.presentation.theme.foregroundGradient
import com.drdisagree.teledrive.presentation.theme.readableAccent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun GlassToolbarTitle(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val raw = LocalAccentGradient.current
    val gradient = remember(raw, scheme) { raw.map { readableAccent(it, scheme.surface, scheme.surfaceContainerHighest) } }
    GlassToolbarItem(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = TITLE_PADDING),
        content = {
            if (gradient.size < 2) content()
            else Box(Modifier.foregroundGradient(gradient)) { content() }
        }
    )
}

private val TITLE_PADDING = 24.dp
