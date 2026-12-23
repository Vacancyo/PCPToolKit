/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file EditorHistory.kt
 * @brief 文本编辑器的有界撤销/重做历史（两栈合计最多 100 条、估算约 16 MiB）。
 */
package com.pcptoolkit.app.feature.editor

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

internal class EditorHistory(
    private val maxSteps: Int = 100,
    private val maxBytes: Long = 16L * 1024 * 1024
) {
    init {
        require(maxSteps >= 0) { "maxSteps must be non-negative" }
        require(maxBytes >= 0L) { "maxBytes must be non-negative" }
    }

    private val undo = mutableStateListOf<TextFieldValue>()
    private val redo = mutableStateListOf<TextFieldValue>()
    private var bytes = 0L

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()
    val undoCount: Int get() = undo.size
    val redoCount: Int get() = redo.size
    val estimatedBytes: Long get() = bytes

    // ponytail: 按 UTF-16 文本长度粗估，不包含 Android 堆与 span 精确布局开销
    private fun cost(value: TextFieldValue): Long = 2L * value.text.length + 128L

    private fun removeAt(stack: MutableList<TextFieldValue>, index: Int): TextFieldValue =
        stack.removeAt(index).also { bytes -= cost(it) }

    private fun clear(stack: MutableList<TextFieldValue>) {
        stack.forEach { bytes -= cost(it) }
        stack.clear()
    }

    private fun push(stack: MutableList<TextFieldValue>, value: TextFieldValue) {
        val valueCost = cost(value)
        if (valueCost > maxBytes || maxSteps == 0) {
            // 当前快照无法保留时，更早历史不能越过它，直接清空该方向。
            clear(stack)
            return
        }
        stack.add(value)
        bytes += valueCost
        while (undo.size + redo.size > maxSteps || bytes > maxBytes) {
            val victim = when {
                undo.size > redo.size -> undo
                redo.isNotEmpty() -> redo
                else -> undo
            }
            removeAt(victim, 0)
        }
    }

    /** 在任何会修改文本的编辑前调用：清空 redo 并记录当前状态。 */
    fun recordBeforeEdit(current: TextFieldValue) {
        clear(redo)
        push(undo, current)
    }

    /** 撤销并返回上一步完整快照；无可撤销时返回 null。 */
    fun undo(current: TextFieldValue): TextFieldValue? {
        if (undo.isEmpty()) return null
        val previous = removeAt(undo, undo.lastIndex)
        push(redo, current)
        return previous
    }

    /** 重做并返回下一步完整快照；无可重做时返回 null。 */
    fun redo(current: TextFieldValue): TextFieldValue? {
        if (redo.isEmpty()) return null
        val next = removeAt(redo, redo.lastIndex)
        push(undo, current)
        return next
    }
}

/** 仅用于纯 JVM 测试构造 TextFieldValue，避免测试直接依赖 Compose 运行时实现。 */
internal fun editorSnapshot(text: String, selectionStart: Int = 0, selectionEnd: Int = selectionStart) =
    TextFieldValue(text, selection = TextRange(selectionStart, selectionEnd))
