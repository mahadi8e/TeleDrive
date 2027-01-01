package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_share
import com.drdisagree.teledrive.resources.preview_add_favorites
import com.drdisagree.teledrive.resources.preview_remove_favorites
import com.drdisagree.teledrive.resources.preview_media_edit
import com.drdisagree.teledrive.resources.trash
import org.jetbrains.compose.resources.stringResource

internal const val PREVIEW_CHROME_DURATION_MS = 220
internal const val PHOTO_CHROME_DURATION_MS = 280
internal val MEDIA_PREVIEW_DOCK_HEIGHT = 80.dp

@Composable
internal fun PreviewLoveButton(loved: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (loved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(if (loved) Res.string.preview_remove_favorites else Res.string.preview_add_favorites),
            tint = if (loved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun MediaPreviewDock(
    onShare: () -> Unit,
    onEdit: () -> Unit,
    editEnabled: Boolean,
    onTrash: () -> Unit,
    translucent: Boolean = false
) {
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        color = if (translucent) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
                else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = if (translucent) 0.dp else 3.dp
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockAction(Icons.Filled.Share, stringResource(Res.string.common_share), onShare)
            DockAction(Icons.Filled.Edit, stringResource(Res.string.preview_media_edit), onEdit, editEnabled)
            DockAction(Icons.Filled.DeleteOutline, stringResource(Res.string.trash), onTrash)
        }
    }
}

@Composable
private fun DockAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
