package com.mediaswipe.app.ui

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mediaswipe.app.core.Decision
import com.mediaswipe.app.core.MediaItemRef
import com.mediaswipe.app.core.ReviewSession
import com.mediaswipe.app.data.MediaRepository
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** Fraction of the width a drag must pass to count as a swipe. */
private const val SWIPE_FRACTION = 0.3f

/** A fling faster than this (px/s) counts as a swipe even when short. */
private const val FLING_VELOCITY = 1500f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    session: ReviewSession,
    kept: Set<String>,
    onKeep: () -> Unit,
    onTrash: () -> Unit,
    onUndo: () -> Unit,
    onDone: () -> Unit,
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
                title = {
                    Column {
                        Text("${(session.index + 1).coerceAtMost(session.items.size)} / ${session.items.size}")
                        Text(
                            "${session.marked.size} marked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = { TextButton(onClick = onDone) { Text("Done") } },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onTrash, enabled = session.current != null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Text("Trash", Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = onUndo, enabled = session.canUndo) { Text("Undo") }
                Button(onClick = onKeep, enabled = session.current != null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Text("Keep", Modifier.padding(start = 6.dp))
                }
            }
        },
        snackbarHost = snackbarHost,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            // The next item waits underneath, so a swipe reveals it instead of a blank screen.
            session.next?.let { next ->
                key(next.key) { Thumbnail(next, Modifier.fillMaxSize().alpha(0.35f), ContentScale.Fit) }
            }
            session.current?.let { item ->
                key(item.key) {
                    SwipeCard(item, isKept = item.key in kept) { decision ->
                        if (decision == Decision.KEEP) onKeep() else onTrash()
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeCard(item: MediaItemRef, isKept: Boolean, onSwiped: (Decision) -> Unit) {
    val reduceMotion = rememberReduceMotion()
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var widthPx by remember { mutableFloatStateOf(1f) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .graphicsLayer {
                translationX = offset.value
                rotationZ = if (reduceMotion) 0f else offset.value / widthPx * 12f
            }
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                var dragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        tracker.resetTracking()
                        dragX = offset.value
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragX += amount
                        // Track the drag distance, not the finger's position on the moving card.
                        tracker.addPosition(change.uptimeMillis, Offset(dragX, 0f))
                        scope.launch { offset.snapTo(dragX) }
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().x
                        val distance = offset.value
                        val far = abs(distance) > size.width * SWIPE_FRACTION
                        val flung = abs(velocity) > FLING_VELOCITY && sign(velocity) == sign(distance)
                        scope.launch {
                            if (far || flung) {
                                val direction = if (distance > 0) 1f else -1f
                                if (!reduceMotion) offset.animateTo(direction * size.width * 1.5f, tween(180))
                                onSwiped(if (direction > 0) Decision.KEEP else Decision.TRASH)
                            } else {
                                offset.animateTo(0f, spring())
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f, spring()) } },
                )
            }
            .background(MaterialTheme.colorScheme.surface)
            .semantics { contentDescription = describe(item) + if (isKept) ", kept" else "" },
    ) {
        Thumbnail(item, Modifier.fillMaxSize(), ContentScale.Fit)
        if (item.isVideo) VideoLayer(item)

        val progress = (offset.value / (widthPx * SWIPE_FRACTION)).coerceIn(-1f, 1f)
        if (progress > 0f) {
            SwipeLabel("KEEP", Icons.Default.Check, Color(0xFF1B7F3B), Modifier.align(Alignment.TopStart).alpha(progress))
        } else if (progress < 0f) {
            SwipeLabel("TRASH", Icons.Default.Delete, Color(0xFFB3261E), Modifier.align(Alignment.TopEnd).alpha(-progress))
        }
        if (isKept) {
            Badge(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Text("Kept before", Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun SwipeLabel(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier,
) {
    Surface(color = color, contentColor = Color.White, shape = RoundedCornerShape(8.dp), modifier = modifier.padding(24.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/** Plays a video muted and looping over its poster frame. Tap pauses or resumes. */
@Composable
private fun VideoLayer(item: MediaItemRef) {
    var paused by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MutedVideo(MediaRepository.contentUri(item), paused)
        // Sits above the TextureView so taps reach Compose; drags still go to the card.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { paused = !paused } },
        )
        if (paused) {
            Badge {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text("Paused · tap to play", Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

private class PlayerHolder {
    var player: MediaPlayer? = null
    var surface: Surface? = null

    fun release() {
        player?.release()
        player = null
        surface?.release()
        surface = null
    }
}

@Composable
private fun MutedVideo(uri: Uri, paused: Boolean) {
    val holder = remember { PlayerHolder() }
    var videoSize by remember { mutableStateOf<IntSize?>(null) }
    var prepared by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    DisposableEffect(uri) { onDispose { holder.release() } }
    LaunchedEffect(paused, prepared) {
        val player = holder.player ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        if (paused) player.pause() else player.start()
    }

    // On failure the poster frame underneath stays visible.
    if (failed) return
    val size = videoSize
    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        val surface = Surface(texture)
                        val player = MediaPlayer()
                        holder.player = player
                        holder.surface = surface
                        player.setSurface(surface)
                        player.isLooping = true
                        player.setVolume(0f, 0f)
                        player.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) videoSize = IntSize(w, h) }
                        player.setOnPreparedListener { prepared = true }
                        player.setOnErrorListener { _, what, extra ->
                            Log.w(TAG, "Video playback failed: what=$what extra=$extra")
                            failed = true
                            true
                        }
                        try {
                            player.setDataSource(context, uri)
                            player.prepareAsync()
                        } catch (e: Exception) {
                            Log.w(TAG, "Couldn't open video", e)
                            holder.release()
                            failed = true
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        holder.release()
                        prepared = false
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
        modifier = (if (size != null) Modifier.aspectRatio(size.width.toFloat() / size.height) else Modifier.fillMaxSize())
            // Hidden until the first frame size is known, so the poster shows instead of a black box.
            .alpha(if (prepared && size != null) 1f else 0f),
    )
}

private const val TAG = "ReviewScreen"
