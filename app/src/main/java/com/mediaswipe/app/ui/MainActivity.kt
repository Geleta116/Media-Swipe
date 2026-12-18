package com.mediaswipe.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val viewModel: MediaViewModel by viewModels { MediaViewModel.factory(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MediaSwipeTheme { AppContent(viewModel) }
        }
    }
}

enum class MediaAccess { FULL, PARTIAL, NONE }

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun Context.mediaAccess(): MediaAccess {
    fun granted(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return if (granted(Manifest.permission.READ_EXTERNAL_STORAGE)) MediaAccess.FULL else MediaAccess.NONE
    }
    val images = granted(Manifest.permission.READ_MEDIA_IMAGES)
    val videos = granted(Manifest.permission.READ_MEDIA_VIDEO)
    val userSelected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    return when {
        images && videos -> MediaAccess.FULL
        images || videos || userSelected -> MediaAccess.PARTIAL
        else -> MediaAccess.NONE
    }
}

@Composable
private fun AppContent(viewModel: MediaViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(context.mediaAccess()) }
    var deniedOnce by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        access = context.mediaAccess()
        if (access == MediaAccess.NONE) deniedOnce = true else viewModel.refresh()
    }
    val requestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result -> viewModel.onSystemRequestResult(result.resultCode == Activity.RESULT_OK) }

    // Access can change in Settings, and photos can change in other apps, while we're away.
    LifecycleResumeEffect(Unit) {
        access = context.mediaAccess()
        if (access != MediaAccess.NONE) viewModel.refresh()
        onPauseOrDispose { }
    }

    val request = state.systemRequest
    LaunchedEffect(request) {
        if (request != null && !request.launched) {
            viewModel.onSystemRequestLaunched()
            requestLauncher.launch(IntentSenderRequest.Builder(request.sender).build())
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val message = state.message
    LaunchedEffect(message?.id) {
        if (message != null) {
            snackbarHostState.showSnackbar(message.text)
            viewModel.messageShown(message.id)
        }
    }
    val snackbarHost = @Composable { SnackbarHost(snackbarHostState) }

    if (access == MediaAccess.NONE) {
        PermissionScreen(
            showSettings = deniedOnce,
            onGrant = { permissionLauncher.launch(mediaPermissions()) },
            onOpenSettings = { context.openAppSettings() },
        )
        return
    }

    when (state.screen) {
        Screen.GALLERY -> GalleryScreen(
            state = state,
            partialAccess = access == MediaAccess.PARTIAL,
            onAllowAll = { permissionLauncher.launch(mediaPermissions()) },
            onOpen = viewModel::openReview,
            onRetry = viewModel::refresh,
            onOpenTrash = viewModel::openTrash,
            onReviewMarked = viewModel::openConfirm,
            snackbarHost = snackbarHost,
        )
        Screen.REVIEW -> {
            BackHandler(onBack = viewModel::openGallery)
            ReviewScreen(
                session = state.session,
                kept = state.kept,
                onKeep = viewModel::keep,
                onTrash = viewModel::trash,
                onUndo = viewModel::undo,
                onDone = viewModel::openConfirm,
                onBack = viewModel::openGallery,
                snackbarHost = snackbarHost,
            )
        }
        Screen.CONFIRM -> {
            BackHandler(onBack = viewModel::keepReviewing)
            ConfirmScreen(
                session = state.session,
                inProgress = state.systemRequest != null,
                onToggle = viewModel::toggleSelection,
                onConfirm = viewModel::requestTrash,
                onKeepReviewing = viewModel::keepReviewing,
                snackbarHost = snackbarHost,
            )
        }
        Screen.TRASH -> {
            BackHandler(onBack = viewModel::openGallery)
            TrashScreen(
                trash = state.trash,
                selection = state.trashSelection,
                inProgress = state.systemRequest != null,
                onToggle = viewModel::toggleTrashSelection,
                onRestore = viewModel::requestRestore,
                onRetry = viewModel::loadTrash,
                onBack = viewModel::openGallery,
                snackbarHost = snackbarHost,
            )
        }
    }
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
