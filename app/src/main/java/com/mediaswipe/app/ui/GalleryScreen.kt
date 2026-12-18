package com.mediaswipe.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mediaswipe.app.core.Decision
import com.mediaswipe.app.core.MediaItemRef

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    state: UiState,
    partialAccess: Boolean,
    onAllowAll: () -> Unit,
    onOpen: (Int) -> Unit,
    onRetry: () -> Unit,
    onOpenTrash: () -> Unit,
    onReviewMarked: () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    val markedCount = state.session.marked.size
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Media Swipe") },
                actions = {
                    TextButton(onClick = onOpenTrash) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Text("Trash", Modifier.padding(start = 4.dp))
                    }
                },
            )
        },
        bottomBar = {
            if (markedCount > 0) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = onReviewMarked,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    ) { Text("$markedCount marked · Review & confirm") }
                }
            }
        },
        snackbarHost = snackbarHost,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (state.gallery) {
                LoadState.Loading -> CenteredLoading()
                LoadState.Error -> CenteredMessage(
                    title = "Couldn't load your photos and videos",
                    body = "Check that Media Swipe still has access, then try again.",
                    actionLabel = "Try again",
                    onAction = onRetry,
                )
                LoadState.Ready -> Column {
                    if (partialAccess) LimitedAccessBanner(onAllowAll)
                    if (state.session.items.isEmpty()) {
                        CenteredMessage(title = "No photos or videos", body = "Photos and videos on this phone will show up here.")
                    } else {
                        MediaGrid(state, onOpen)
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitedAccessBanner(onAllowAll: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "You've allowed access to only some photos and videos.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAllowAll) { Text("Allow all") }
        }
    }
}

@Composable
private fun MediaGrid(state: UiState, onOpen: (Int) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(state.session.items, key = { _, item -> item.key }) { index, item ->
            GalleryCell(
                item = item,
                kept = item.key in state.kept,
                marked = state.session.decisions[item.key] == Decision.TRASH,
                onClick = { onOpen(index) },
            )
        }
    }
}

@Composable
private fun GalleryCell(item: MediaItemRef, kept: Boolean, marked: Boolean, onClick: () -> Unit) {
    val description = buildString {
        append(describe(item))
        if (kept) append(", kept")
        if (marked) append(", marked for trash")
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .clickable(onClickLabel = "Start reviewing here", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Thumbnail(item, Modifier.fillMaxSize())
        if (marked) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Surface(color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.fillMaxSize()) {}
                Badge {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("Marked", Modifier.padding(start = 2.dp))
                    }
                }
            }
        }
        if (kept) {
            Badge(Modifier.align(Alignment.BottomStart)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("Kept", Modifier.padding(start = 2.dp))
                }
            }
        }
        if (item.isVideo) {
            Badge(Modifier.align(Alignment.BottomEnd)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text(formatDuration(item.durationMs))
                }
            }
        }
    }
}
