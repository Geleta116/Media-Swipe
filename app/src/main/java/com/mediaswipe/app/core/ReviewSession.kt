package com.mediaswipe.app.core

enum class Decision { KEEP, TRASH }

/** One swipe, so it can be undone. */
data class SwipeRecord(
    val key: String,
    val decision: Decision,
    /** The decision this item had before the swipe, in this session. */
    val previous: Decision?,
)

/**
 * A review pass over [items] (newest first). It can start at any item, moves forward one item
 * per swipe, and ends whenever the user says so. All transitions return a new session.
 */
data class ReviewSession(
    val items: List<MediaItemRef> = emptyList(),
    val index: Int = 0,
    val decisions: Map<String, Decision> = emptyMap(),
    val history: List<SwipeRecord> = emptyList(),
    /** Items marked for trash that the user unticked on the confirmation screen. */
    val unselected: Set<String> = emptySet(),
) {
    val current: MediaItemRef? get() = items.getOrNull(index)
    val next: MediaItemRef? get() = items.getOrNull(index + 1)
    val isAtEnd: Boolean get() = index >= items.size

    /** Items marked for trash, in gallery order. */
    val marked: List<MediaItemRef> get() = items.filter { decisions[it.key] == Decision.TRASH }

    /** Marked items that are still ticked on the confirmation screen. */
    val selectedForTrash: List<MediaItemRef> get() = marked.filter { it.key !in unselected }

    val canUndo: Boolean get() = history.isNotEmpty()

    /** Jump to any item, keeping every decision made so far. */
    fun startAt(position: Int): ReviewSession = copy(index = position.coerceIn(0, items.size))

    fun keep(): ReviewSession = decide(Decision.KEEP)

    fun trash(): ReviewSession = decide(Decision.TRASH)

    private fun decide(decision: Decision): ReviewSession {
        val item = current ?: return this
        val previous = decisions[item.key]
        return copy(
            index = index + 1,
            decisions = decisions + (item.key to decision),
            history = history + SwipeRecord(item.key, decision, previous),
            // A fresh trash mark starts ticked; a keep has nothing to tick.
            unselected = unselected - item.key,
        )
    }

    /**
     * Reverts the last swipe and returns to that item. Returns the undone record, or null when
     * there is nothing to undo.
     */
    fun undo(): Pair<ReviewSession, SwipeRecord?> {
        val last = history.lastOrNull() ?: return this to null
        val position = items.indexOfFirst { it.key == last.key }
        val restored = if (last.previous == null) {
            decisions - last.key
        } else {
            decisions + (last.key to last.previous)
        }
        val session = copy(
            index = if (position >= 0) position else index,
            decisions = restored,
            history = history.dropLast(1),
        )
        return session to last
    }

    /** Ticks or unticks a marked item on the confirmation screen. Unmarked items are ignored. */
    fun toggleSelection(key: String): ReviewSession {
        if (decisions[key] != Decision.TRASH) return this
        return copy(unselected = if (key in unselected) unselected - key else unselected + key)
    }

    /**
     * Call after [trashed] items were moved to the trash. They leave the session. When no ticked
     * item is left, the unticked ones are no longer marked. Undo history is cleared, because
     * trashing cannot be undone from here.
     */
    fun confirmTrashed(trashed: Set<String>): ReviewSession {
        val remaining = removeItems(trashed)
        val stillSelected = remaining.selectedForTrash.isNotEmpty()
        val decisionsLeft = if (stillSelected) {
            remaining.decisions
        } else {
            remaining.decisions.filterNot { (key, decision) ->
                decision == Decision.TRASH && key in remaining.unselected
            }
        }
        return remaining.copy(
            decisions = decisionsLeft,
            unselected = if (stillSelected) remaining.unselected else emptySet(),
            history = emptyList(),
        )
    }

    /**
     * Replaces the items with a fresh gallery load. The current item stays current if it still
     * exists; decisions for items that are gone are dropped.
     */
    fun withItems(newItems: List<MediaItemRef>): ReviewSession {
        val newKeys = newItems.mapTo(HashSet()) { it.key }
        val currentKey = current?.key
        val newIndex = newItems.indexOfFirst { it.key == currentKey }.takeIf { it >= 0 }
            ?: items.take(index).count { it.key in newKeys }.coerceAtMost(newItems.size)
        return copy(
            items = newItems,
            index = newIndex,
            decisions = decisions.filterKeys { it in newKeys },
            history = history.filter { it.key in newKeys },
            unselected = unselected.filterTo(HashSet()) { it in newKeys },
        )
    }

    private fun removeItems(keys: Set<String>): ReviewSession {
        if (keys.isEmpty()) return this
        return withItems(items.filterNot { it.key in keys })
    }
}
