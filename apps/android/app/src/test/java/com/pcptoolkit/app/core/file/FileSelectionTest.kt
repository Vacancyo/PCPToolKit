package com.pcptoolkit.app.core.file

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSelectionTest {
    private val keys = listOf("a", "b", "c", "d", "e")

    @Test
    fun swipeSelectsRangeAndThenClearsAnchor() {
        var state = FileSelection().toggle("b")
        assertTrue(state.active)
        assertEquals(setOf("b"), state.selected)
        assertEquals("b", state.anchor)
        state = state.swipe("d", keys)
        assertEquals(setOf("b", "c", "d"), state.selected)
        assertNull(state.anchor)
        // 已选中的行再次滑动不扩大选择
        assertEquals(state, state.swipe("d", keys))
        // 锚点为空退化为普通选中
        state = state.swipe("a", keys)
        assertEquals(setOf("a", "b", "c", "d"), state.selected)
        assertEquals("a", state.anchor)
    }

    @Test
    fun toggleAnchorRemoveAndMissingAnchorFallback() {
        var state = FileSelection().toggle("c")
        assertEquals("c", state.anchor)
        state = state.toggle("c")
        assertFalse(state.active)
        assertNull(state.anchor)
        assertNull(state.anchor)

        state = FileSelection(selected = setOf("b"), anchor = "not-in-list")
        state = state.swipe("d", keys)
        assertEquals(setOf("b", "d"), state.selected)
        assertEquals("d", state.anchor)
    }

    @Test
    fun selectAllInvertClearAndReconcile() {
        assertEquals(setOf("a", "b"), FileSelection().selectAll(listOf("a", "b")).selected)
        val inverted = FileSelection(selected = setOf("b", "c")).invert(keys)
        assertEquals(setOf("a", "d", "e"), inverted.selected)
        assertNull(inverted.anchor)
        assertEquals(FileSelection(), inverted.clear())
        val reconciled = FileSelection(selected = setOf("a", "x"), anchor = "a").reconcile(setOf("a", "b"))
        assertEquals(setOf("a"), reconciled.selected)
        assertEquals("a", reconciled.anchor)
        val empty = FileSelection(selected = setOf("x"), anchor = "x").reconcile(setOf("a"))
        assertFalse(empty.active)
        assertNull(empty.anchor)
        // 原页面仅在空选中时清锚点
        assertEquals("gone", FileSelection(selected = setOf("a"), anchor = "gone").reconcile(setOf("a")).anchor)
    }
}
