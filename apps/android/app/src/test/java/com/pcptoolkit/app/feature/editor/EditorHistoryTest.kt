package com.pcptoolkit.app.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorHistoryTest {
    private fun snap(text: String, cursor: Int = 0) =
        TextFieldValue(text, selection = TextRange(cursor))

    @Test
    fun limitCountsUndoAndRedoTogether() {
        val history = EditorHistory(maxSteps = 100)
        var current = snap("0")
        repeat(101) { index ->
            history.recordBeforeEdit(current)
            current = snap((index + 1).toString())
        }
        assertEquals(100, history.undoCount)
        assertEquals(0, history.redoCount)
        // 最旧的状态被淘汰，当前状态可以连续撤回到第 2 个快照
        var steps = 0
        while (true) {
            val previous = history.undo(current) ?: break
            current = previous
            steps++
        }
        assertEquals(100, steps)
        assertEquals("1", current.text)
    }

    @Test
    fun byteBudgetEvictsOldestAcrossBothStacks() {
        val unit = snap("x".repeat(100))
        val cost = 2L * 100 + 128L
        val history = EditorHistory(maxSteps = 100, maxBytes = cost * 3)
        var current = unit
        repeat(6) { i ->
            history.recordBeforeEdit(current.copy(text = "x".repeat(100 + i)))
            current = current.copy(text = "x".repeat(101 + i))
        }
        assertTrue(history.estimatedBytes <= cost * 3)
        assertTrue(history.undoCount <= 3)
    }

    @Test
    fun oversizedSnapshotClearsOnlyThatDirection() {
        val history = EditorHistory(maxSteps = 100, maxBytes = 300)
        val small = snap("ok")
        history.recordBeforeEdit(small)
        val large = snap("y".repeat(200))
        history.recordBeforeEdit(large)
        assertEquals(0, history.undoCount)
        assertEquals(0, history.redoCount)
        // 大快照无法进入历史，两个方向都不能越过它去访问更早状态
        assertNull(history.undo(large))
        assertNull(history.redo(large))
        assertEquals(0L, history.estimatedBytes)
        // 之后的小文本编辑仍可正常记录
        history.recordBeforeEdit(small)
        assertTrue(history.canUndo)
        assertEquals(small.text, history.undo(snap("next"))?.text)
    }

    @Test
    fun undoRedoPreservesSelectionAndNewEditClearsRedo() {
        val history = EditorHistory()
        val first = snap("abc", 1)
        val second = snap("abcd", 4)
        val third = snap("abcd!", 5)
        history.recordBeforeEdit(first)
        history.recordBeforeEdit(second)
        var current = third
        current = history.undo(current)!!
        assertEquals(second, current)
        assertTrue(history.canRedo)
        current = history.undo(current)!!
        assertEquals(first, current)
        current = history.redo(current)!!
        assertEquals(second, current)
        history.recordBeforeEdit(current)
        assertFalse(history.canRedo)
        current = history.undo(current)!!
        assertEquals(second, current)
        current = history.undo(current)!!
        assertEquals(first, current)
        assertEquals("abc", current.text)
        assertEquals(TextRange(1), current.selection)
    }

    @Test
    fun emptyStacksAndZeroLimitsAreSafe() {
        val empty = EditorHistory()
        assertFalse(empty.canUndo)
        assertFalse(empty.canRedo)
        assertNull(empty.undo(snap("a")))
        assertNull(empty.redo(snap("a")))
        assertEquals(0L, empty.estimatedBytes)
        val zero = EditorHistory(maxSteps = 0)
        zero.recordBeforeEdit(snap("a"))
        assertFalse(zero.canUndo)
        assertEquals(0L, zero.estimatedBytes)
    }
}
