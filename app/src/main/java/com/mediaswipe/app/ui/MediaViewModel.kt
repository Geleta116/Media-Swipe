package com.mediaswipe.app.ui

import android.content.Context
import android.content.IntentSender
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mediaswipe.app.core.Decision
import com.mediaswipe.app.core.MediaItemRef
import com.mediaswipe.app.core.ReviewSession
import com.mediaswipe.app.data.KeptStore
import com.mediaswipe.app.data.MediaRepository
import com.mediaswipe.app.data.TrashedItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { GALLERY, REVIEW, CONFIRM, TRASH }

sealed interface LoadState {
    data object Loading : LoadState
    data object Ready : LoadState
    data object Error : LoadState
}

sealed interface TrashState {
    data object Loading : TrashState
    data class Ready(val items: List<TrashedItem>) : TrashState
    data object Error : TrashState
}

/** A system dialog (move to trash / restore) waiting to be shown or answered. */
data class SystemRequest(
    val sender: IntentSender,
    val keys: Set<String>,
    val restore: Boolean,
    val launched: Boolean = false,
)

data class UserMessage(val id: Long, val text: String)

data class UiState(
    val gallery: LoadState = LoadState.Loading,
    /** Its items are the gallery, newest first. */
    val session: ReviewSession = ReviewSession(),
    val kept: Set<String> = emptySet(),
    val screen: Screen = Screen.GALLERY,
    val trash: TrashState = TrashState.Loading,
    val trashSelection: Set<String> = emptySet(),
    val systemRequest: SystemRequest? = null,
    val message: UserMessage? = null,
)

class MediaViewModel(
    private val repository: MediaRepository,
    private val keptStore: KeptStore,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var galleryJob: Job? = null
    private var trashJob: Job? = null
    private var nextMessageId = 0L

    /** Kept keys this run added, so undoing a keep doesn't forget an item kept in an earlier run. */
    private val keptBySwipe = HashSet<String>()

    init {
        viewModelScope.launch {
            val kept = withContext(Dispatchers.IO) { keptStore.load() }
            _state.update { it.copy(kept = it.kept + kept) }
        }
    }

    /** Reloads the gallery. Existing items stay on screen while it runs; a newer call wins. */
    fun refresh() {
        galleryJob?.cancel()
        galleryJob = viewModelScope.launch {
            _state.update { if (it.gallery == LoadState.Error) it.copy(gallery = LoadState.Loading) else it }
            try {
                val items = repository.loadMedia()
                _state.update { it.copy(gallery = LoadState.Ready, session = it.session.withItems(items)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Loading media failed", e)
                _state.update {
                    if (it.gallery == LoadState.Ready) {
                        it.withMessage("Couldn't refresh your photos and videos")
                    } else {
                        it.copy(gallery = LoadState.Error)
                    }
                }
            }
        }
    }

    fun openReview(position: Int) = _state.update {
        it.copy(session = it.session.startAt(position), screen = Screen.REVIEW)
    }

    fun keep() {
        val item = _state.value.session.current ?: return
        if (item.key !in _state.value.kept) {
            keptBySwipe += item.key
            keptStore.add(item.key)
        }
        _state.update { it.copy(kept = it.kept + item.key).afterSwipe(it.session.keep()) }
    }

    fun trash() = _state.update { it.afterSwipe(it.session.trash()) }

    private fun UiState.afterSwipe(next: ReviewSession) =
        copy(session = next, screen = if (next.isAtEnd) Screen.CONFIRM else Screen.REVIEW)

    fun undo() {
        val (session, record) = _state.value.session.undo()
        record ?: return
        val forgetKeep = record.decision == Decision.KEEP &&
            record.previous != Decision.KEEP &&
            record.key in keptBySwipe
        if (forgetKeep) {
            keptBySwipe -= record.key
            keptStore.remove(listOf(record.key))
        }
        _state.update {
            it.copy(
                session = session,
                kept = if (forgetKeep) it.kept - record.key else it.kept,
                screen = Screen.REVIEW,
            )
        }
    }

    fun openConfirm() = _state.update { it.copy(screen = Screen.CONFIRM) }

    fun openGallery() = _state.update { it.copy(screen = Screen.GALLERY) }

    /** From the confirmation screen: back to swiping, or to the gallery when nothing is left. */
    fun keepReviewing() = _state.update {
        it.copy(screen = if (it.session.isAtEnd) Screen.GALLERY else Screen.REVIEW)
    }

    fun toggleSelection(key: String) = _state.update { it.copy(session = it.session.toggleSelection(key)) }

    fun requestTrash() {
        val current = _state.value
        if (current.systemRequest != null) return
        val selected = current.session.selectedForTrash
        if (selected.isEmpty()) return
        launchSystemRequest(selected, restore = false)
    }

    fun openTrash() {
        _state.update { it.copy(screen = Screen.TRASH, trashSelection = emptySet()) }
        loadTrash()
    }

    fun loadTrash() {
        trashJob?.cancel()
        trashJob = viewModelScope.launch {
            _state.update { if (it.trash is TrashState.Ready) it else it.copy(trash = TrashState.Loading) }
            try {
                val items = repository.loadTrash()
                val keys = items.mapTo(HashSet()) { it.ref.key }
                _state.update {
                    it.copy(trash = TrashState.Ready(items), trashSelection = it.trashSelection.intersect(keys))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Loading trash failed", e)
                _state.update { it.copy(trash = TrashState.Error) }
            }
        }
    }

    fun toggleTrashSelection(key: String) = _state.update {
        val selection = if (key in it.trashSelection) it.trashSelection - key else it.trashSelection + key
        it.copy(trashSelection = selection)
    }

    fun requestRestore() {
        val current = _state.value
        val trash = current.trash as? TrashState.Ready ?: return
        if (current.systemRequest != null) return
        val selected = trash.items.map { it.ref }.filter { it.key in current.trashSelection }
        if (selected.isEmpty()) return
        launchSystemRequest(selected, restore = true)
    }

    private fun launchSystemRequest(items: List<MediaItemRef>, restore: Boolean) {
        try {
            val sender = if (restore) repository.restoreRequest(items) else repository.trashRequest(items)
            val keys = items.mapTo(HashSet()) { it.key }
            _state.update { it.copy(systemRequest = SystemRequest(sender, keys, restore)) }
        } catch (e: Exception) {
            Log.e(TAG, "Creating ${if (restore) "restore" else "trash"} request failed", e)
            val text = if (restore) "Couldn't restore those items" else "Couldn't move those items to trash"
            _state.update { it.withMessage(text) }
        }
    }

    /** The UI has handed the request to Android; don't show it again (e.g. after rotation). */
    fun onSystemRequestLaunched() = _state.update {
        it.copy(systemRequest = it.systemRequest?.copy(launched = true))
    }

    fun onSystemRequestResult(allowed: Boolean) {
        val request = _state.value.systemRequest ?: return
        _state.update { it.copy(systemRequest = null) }
        if (!allowed) {
            // Nothing changed; everything stays selected.
            if (!request.restore) _state.update { it.withMessage("Nothing was moved to trash") }
            return
        }
        val count = request.keys.size
        if (request.restore) {
            _state.update { it.copy(trashSelection = emptySet()).withMessage("Restored ${items(count)}") }
            loadTrash()
        } else {
            keptBySwipe -= request.keys
            keptStore.remove(request.keys)
            _state.update {
                it.copy(
                    session = it.session.confirmTrashed(request.keys),
                    kept = it.kept - request.keys,
                    screen = Screen.GALLERY,
                ).withMessage("Moved ${items(count)} to trash")
            }
        }
        refresh()
    }

    fun messageShown(id: Long) = _state.update { if (it.message?.id == id) it.copy(message = null) else it }

    private fun UiState.withMessage(text: String) = copy(message = UserMessage(nextMessageId++, text))

    companion object {
        private const val TAG = "MediaViewModel"

        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = context.applicationContext
                MediaViewModel(MediaRepository(app.contentResolver), KeptStore(app))
            }
        }
    }
}

fun items(count: Int) = if (count == 1) "1 item" else "$count items"
