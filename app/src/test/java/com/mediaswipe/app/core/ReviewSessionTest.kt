package com.mediaswipe.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewSessionTest {

    private fun item(id: Long) = MediaItemRef(
        id = id,
        volume = "external_primary",
        isVideo = false,
        durationMs = 0,
        dateTakenMs = 1_000_000 - id,
    )

    private val items = (1L..5L).map(::item)
    private val session = ReviewSession(items)

    private fun key(id: Long) = item(id).key

    @Test
    fun startsAtTappedItemAndMovesForwardInOrder() {
        var s = session.startAt(2)
        assertEquals(3L, s.current?.id)
        s = s.keep()
        assertEquals(4L, s.current?.id)
        s = s.trash()
        assertEquals(5L, s.current?.id)
        assertEquals(mapOf(key(3) to Decision.KEEP, key(4) to Decision.TRASH), s.decisions)
    }

    @Test
    fun startAtClampsOutOfRangePositions() {
        assertEquals(0, session.startAt(-3).index)
        assertTrue(session.startAt(99).isAtEnd)
    }

    @Test
    fun lastSwipeReachesEndAndFurtherSwipesDoNothing() {
        val atEnd = session.startAt(4).trash()
        assertTrue(atEnd.isAtEnd)
        assertNull(atEnd.current)
        assertSame(atEnd, atEnd.keep())
        assertSame(atEnd, atEnd.trash())
        assertEquals(listOf(5L), atEnd.marked.map { it.id })
    }

    @Test
    fun undoRestoresIndexAndPreviousDecision() {
        val s = session.startAt(1).trash().keep()
        val (undone, record) = s.undo()
        assertEquals(SwipeRecord(key(3), Decision.KEEP, null), record)
        assertEquals(2, undone.index)
        assertEquals(mapOf(key(2) to Decision.TRASH), undone.decisions)

        val (twice, _) = undone.undo()
        assertEquals(1, twice.index)
        assertTrue(twice.decisions.isEmpty())
        assertFalse(twice.canUndo)
    }

    @Test
    fun undoRestoresEarlierDecisionWhenItemWasSwipedTwice() {
        val s = session.trash().startAt(0).keep()
        val (undone, record) = s.undo()
        assertEquals(Decision.TRASH, record?.previous)
        assertEquals(Decision.TRASH, undone.decisions[key(1)])
    }

    @Test
    fun undoWithNoHistoryDoesNothing() {
        val (undone, record) = session.undo()
        assertSame(session, undone)
        assertNull(record)
    }

    @Test
    fun undoReturnsToItemEvenAfterJumpingElsewhere() {
        val s = session.startAt(1).trash().startAt(4)
        val (undone, _) = s.undo()
        assertEquals(1, undone.index)
    }

    @Test
    fun jumpingToAnotherItemKeepsEarlierDecisions() {
        val s = session.startAt(0).trash().startAt(3).keep()
        assertEquals(mapOf(key(1) to Decision.TRASH, key(4) to Decision.KEEP), s.decisions)
        assertEquals(listOf(1L), s.marked.map { it.id })
    }

    @Test
    fun unselectedItemsAreLeftOutOfSelection() {
        val s = session.trash().trash().trash().toggleSelection(key(2))
        assertEquals(listOf(1L, 2L, 3L), s.marked.map { it.id })
        assertEquals(listOf(1L, 3L), s.selectedForTrash.map { it.id })

        val reselected = s.toggleSelection(key(2))
        assertEquals(listOf(1L, 2L, 3L), reselected.selectedForTrash.map { it.id })
    }

    @Test
    fun toggleSelectionIgnoresItemsNotMarked() {
        val s = session.keep()
        assertSame(s, s.toggleSelection(key(1)))
        assertSame(s, s.toggleSelection(key(5)))
    }

    @Test
    fun swipingLeftAgainReticksAnUntickedItem() {
        val s = session.trash().toggleSelection(key(1)).startAt(0).trash()
        assertEquals(listOf(1L), s.selectedForTrash.map { it.id })
    }

    @Test
    fun confirmTrashedRemovesItemsAndKeepsCurrentItem() {
        // Marked 1 and 2, kept 3, now looking at 4.
        val s = session.trash().trash().keep()
        val after = s.confirmTrashed(setOf(key(1), key(2)))
        assertEquals(listOf(3L, 4L, 5L), after.items.map { it.id })
        assertEquals(4L, after.current?.id)
        assertEquals(mapOf(key(3) to Decision.KEEP), after.decisions)
        assertFalse(after.canUndo)
    }

    @Test
    fun confirmTrashedDropsUntickedMarksOnceNothingIsSelected() {
        val s = session.trash().trash().toggleSelection(key(2))
        val after = s.confirmTrashed(setOf(key(1)))
        assertTrue(after.marked.isEmpty())
        assertTrue(after.unselected.isEmpty())
        assertEquals(listOf(2L, 3L, 4L, 5L), after.items.map { it.id })
    }

    @Test
    fun confirmTrashedOfPartOfSelectionKeepsTheRestMarked() {
        val s = session.trash().trash().trash().toggleSelection(key(3))
        val after = s.confirmTrashed(setOf(key(1)))
        assertEquals(listOf(2L, 3L), after.marked.map { it.id })
        assertEquals(listOf(2L), after.selectedForTrash.map { it.id })
    }

    @Test
    fun confirmTrashedWithCurrentItemRemovedMovesToNextOne() {
        val s = session.startAt(2)
        val after = s.confirmTrashed(setOf(key(3)))
        assertEquals(4L, after.current?.id)
    }

    @Test
    fun withItemsFollowsCurrentItemWhenNewItemsArriveOnTop() {
        val s = session.startAt(2)
        val after = s.withItems(listOf(item(0)) + items)
        assertEquals(3L, after.current?.id)
        assertEquals(3, after.index)
    }

    @Test
    fun withItemsDropsDecisionsForItemsThatAreGone() {
        val s = session.trash().keep()
        val after = s.withItems(items.drop(1))
        assertEquals(mapOf(key(2) to Decision.KEEP), after.decisions)
        assertEquals(listOf(key(2)), after.history.map { it.key })
    }

    @Test
    fun emptySessionIsAtEndAndIgnoresSwipes() {
        val empty = ReviewSession()
        assertTrue(empty.isAtEnd)
        assertSame(empty, empty.keep())
        assertEquals(0, empty.startAt(3).index)
        assertTrue(empty.marked.isEmpty())
    }

    @Test
    fun singleItemSession() {
        val s = ReviewSession(listOf(item(7))).trash()
        assertTrue(s.isAtEnd)
        assertEquals(listOf(7L), s.selectedForTrash.map { it.id })
        val after = s.confirmTrashed(setOf(item(7).key))
        assertTrue(after.items.isEmpty())
        assertEquals(0, after.index)
    }
}
