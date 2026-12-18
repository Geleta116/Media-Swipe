package com.mediaswipe.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mediaswipe.app.core.ReviewSession

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmScreen(
    session: ReviewSession,
    inProgress: Boolean,
    onToggle: (String) -> Unit,
    onConfirm: () -> Unit,
    onKeepReviewing: () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    val marked = session.marked
    val selectedCount = session.selectedForTrash.size
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onKeepReviewing, enabled = !inProgress) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Keep reviewing")
                    }
                },
                title = { Text("Confirm trash") },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (marked.isNotEmpty()) {
                        Button(
                            onClick = onConfirm,
                            enabled = selectedCount > 0 && !inProgress,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (inProgress) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Waiting for confirmation…", Modifier.padding(start = 8.dp))
                            } else {
                                Text("Move ${items(selectedCount)} to trash")
                            }
                        }
                    }
                    OutlinedButton(onClick = onKeepReviewing, enabled = !inProgress, modifier = Modifier.fillMaxWidth()) {
                        Text(if (session.isAtEnd) "Back to gallery" else "Keep reviewing")
                    }
                }
            }
        },
        snackbarHost = snackbarHost,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (marked.isEmpty()) {
                CenteredMessage(
                    title = "Nothing marked for trash",
                    body = "Swipe left on a photo or video to mark it.",
                )
            } else {
                Column {
                    Text(
                        "$selectedCount of ${marked.size} selected. Tap an item to unselect it. " +
                            "Trashed items can be restored for 30 days.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(marked, key = { it.key }) { item ->
                            SelectableCell(
                                item = item,
                                selected = item.key !in session.unselected,
                                enabled = !inProgress,
                                onToggle = { onToggle(item.key) },
                            )
                        }
                    }
                }
            }
        }
    }
}
