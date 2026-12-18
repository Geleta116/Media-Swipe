package com.mediaswipe.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    trash: TrashState,
    selection: Set<String>,
    inProgress: Boolean,
    onToggle: (String) -> Unit,
    onRestore: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to gallery")
                    }
                },
                title = { Text("Trash") },
            )
        },
        bottomBar = {
            if (selection.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = onRestore,
                        enabled = !inProgress,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    ) { Text("Restore ${items(selection.size)}") }
                }
            }
        },
        snackbarHost = snackbarHost,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (trash) {
                TrashState.Loading -> CenteredLoading()
                TrashState.Error -> CenteredMessage(
                    title = "Couldn't load the trash",
                    actionLabel = "Try again",
                    onAction = onRetry,
                )
                is TrashState.Ready -> if (trash.items.isEmpty()) {
                    CenteredMessage(title = "Trash is empty", body = "Items you move to trash stay here for 30 days.")
                } else {
                    val now = System.currentTimeMillis()
                    Column {
                        Text(
                            "Android deletes these for good when their time runs out. Tap items to select them for restoring.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(trash.items, key = { it.ref.key }) { trashed ->
                                SelectableCell(
                                    item = trashed.ref,
                                    selected = trashed.ref.key in selection,
                                    enabled = !inProgress,
                                    onToggle = { onToggle(trashed.ref.key) },
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        Badge(Modifier.align(Alignment.BottomStart)) {
                                            Text(daysLeft(trashed.expiresAtMs, now))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Rounds up, so an item trashed a minute ago shows "30 days left", not 29. */
fun daysLeft(expiresAtMs: Long, nowMs: Long): String {
    val dayMs = TimeUnit.DAYS.toMillis(1)
    val days = ((expiresAtMs - nowMs).coerceAtLeast(0) + dayMs - 1) / dayMs
    return when (days) {
        0L -> "Deleting now"
        1L -> "1 day left"
        else -> "$days days left"
    }
}
