package com.mediaswipe.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mediaswipe.app.core.MediaItemRef

/** A thumbnail that toggles selection: a check when selected, an empty ring and dimmed when not. */
@Composable
fun SelectableCell(
    item: MediaItemRef,
    selected: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    overlay: @Composable () -> Unit = {},
) {
    Box(
        Modifier
            .aspectRatio(1f)
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics(mergeDescendants = true) { contentDescription = describe(item) },
    ) {
        Thumbnail(item, Modifier.fillMaxSize().alpha(if (selected) 1f else 0.4f))
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
            if (selected) {
                // White backing keeps the check visible on any photo.
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp).background(Color.White, CircleShape),
                )
            } else {
                Box(Modifier.size(24.dp).border(2.dp, Color.White, CircleShape))
            }
        }
        overlay()
    }
}
