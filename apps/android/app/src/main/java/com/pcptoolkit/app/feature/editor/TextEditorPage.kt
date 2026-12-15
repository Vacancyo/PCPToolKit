/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * @file TextEditorPage.kt
 * @brief 全局共享文本编辑界面。
 */
package com.pcptoolkit.app.feature.editor

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pcptoolkit.app.feature.sandbox.SandboxFileArea
import com.pcptoolkit.app.feature.sandbox.SandboxFileRepository
import com.pcptoolkit.app.feature.script.ScriptEntry
import com.pcptoolkit.app.feature.script.ScriptStore
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpTextField
import com.pcptoolkit.app.ui.PcpToastState
import com.pcptoolkit.app.R
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * @brief 可被全局文本编辑器打开的文件目标。
 */
sealed interface TextEditorTarget {
    val displayName: String

    suspend fun read(context: Context): String

    suspend fun write(context: Context, text: String)
}

/**
 * @brief 沙箱内的文本文件。
 */
data class SandboxTextEditorTarget(
    val packageName: String,
    val area: SandboxFileArea,
    val relativePath: String,
    override val displayName: String
) : TextEditorTarget {
    override suspend fun read(context: Context): String = withContext(Dispatchers.IO) {
        SandboxFileRepository.readText(packageName, area, relativePath).text
    }

    override suspend fun write(context: Context, text: String) {
        withContext(Dispatchers.IO) {
            SandboxFileRepository.writeText(packageName, area, relativePath, text)
        }
    }
}

/**
 * @brief PCP 外部脚本目录中的文本文件。
 */
data class ScriptTextEditorTarget(
    val entry: ScriptEntry
) : TextEditorTarget {
    override val displayName: String = entry.name

    override suspend fun read(context: Context): String =
        ScriptStore.read(context, entry)
            ?: throw IOException("Unable to read ${entry.name}")

    override suspend fun write(context: Context, text: String) {
        withContext(Dispatchers.IO) {
            ScriptStore.write(context, entry, text)
        }
    }
}

/**
 * @brief 已加载的编辑器文档。
 */
data class LoadedTextDocument(
    val target: TextEditorTarget,
    val text: String
)

private data class EditorSnapshot(
    val value: TextFieldValue
)

/**
 * @brief 显示全局共享文本编辑器。
 */
@Composable
fun TextEditorPage(
    document: LoadedTextDocument,
    toastState: PcpToastState,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var value by remember(document) {
        mutableStateOf(TextFieldValue(document.text, selection = TextRange(0)))
    }
    var savedText by remember(document) { mutableStateOf(document.text) }
    val undoStack = remember(document) { mutableStateListOf<EditorSnapshot>() }
    val redoStack = remember(document) { mutableStateListOf<EditorSnapshot>() }
    var saving by remember { mutableStateOf(false) }
    var showCloseConfirmation by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var wholeWord by remember { mutableStateOf(false) }
    var activeMatch by remember { mutableIntStateOf(-1) }
    var scrollSelectionRequest by remember { mutableIntStateOf(0) }
    val keyboardController = LocalSoftwareKeyboardController.current

    val modified = value.text != savedText
    val matches = remember(value.text, searchQuery, caseSensitive, wholeWord) {
        findTextMatches(value.text, searchQuery, caseSensitive, wholeWord)
    }

    LaunchedEffect(value.text, searchQuery, caseSensitive, wholeWord) {
        activeMatch = -1
    }

    LaunchedEffect(searchVisible) {
        if (searchVisible) {
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    fun showToast(text: String, isError: Boolean = false) {
        scope.launch { toastState.show(text, isError) }
    }

    fun save(closeAfterSave: Boolean = false) {
        if (saving) return
        saving = true
        val textToSave = value.text
        scope.launch {
            val result = runCatching { document.target.write(context, textToSave) }
            saving = false
            result.onSuccess {
                savedText = textToSave
                showToast(t("editor.saved"))
                if (closeAfterSave) onClose()
            }.onFailure {
                showToast(
                    t("editor.save_failed") + ": " +
                        (it.message ?: it.javaClass.simpleName),
                    isError = true
                )
            }
        }
    }

    fun requestClose() {
        if (modified) {
            showCloseConfirmation = true
        } else {
            onClose()
        }
    }

    fun selectMatch(index: Int) {
        if (matches.isEmpty()) return
        val normalized = ((index % matches.size) + matches.size) % matches.size
        activeMatch = normalized
        value = value.copy(
            selection = matches[normalized],
            composition = null
        )
        scrollSelectionRequest++
    }

    fun replaceCurrentMatch() {
        val index = activeMatch
        if (index !in matches.indices || value.selection != matches[index]) {
            selectMatch(0)
            return
        }
        val match = matches[index]
        undoStack.add(EditorSnapshot(value))
        redoStack.clear()
        val nextText = value.text.replaceRange(match.start, match.end, replaceQuery)
        value = TextFieldValue(
            text = nextText,
            selection = TextRange(match.start + replaceQuery.length)
        )
        activeMatch = -1
    }

    fun replaceAllMatches() {
        if (matches.isEmpty()) return
        undoStack.add(EditorSnapshot(value))
        redoStack.clear()
        val nextText = buildString {
            var cursor = 0
            matches.forEach { match ->
                append(value.text, cursor, match.start)
                append(replaceQuery)
                cursor = match.end
            }
            append(value.text, cursor, value.text.length)
        }
        value = TextFieldValue(
            text = nextText,
            selection = TextRange(matches.first().start + replaceQuery.length)
        )
        activeMatch = -1
    }

    BackHandler {
        if (searchVisible) {
            searchVisible = false
            activeMatch = -1
        } else {
            requestClose()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding()
    ) {
        EditorActionBar(
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            onUndo = {
                if (undoStack.isNotEmpty()) {
                    redoStack.add(EditorSnapshot(value))
                    value = undoStack.removeAt(undoStack.lastIndex).value
                }
            },
            onRedo = {
                if (redoStack.isNotEmpty()) {
                    undoStack.add(EditorSnapshot(value))
                    value = redoStack.removeAt(redoStack.lastIndex).value
                }
            },
            onSave = { save() },
            onSearch = {
                searchVisible = !searchVisible
                if (!searchVisible) activeMatch = -1
            },
            onClose = ::requestClose
        )
        EditorInfoBar(
            fileName = document.target.displayName,
            modified = modified,
            position = editorPosition(value)
        )
        EditorTextArea(
            value = value,
            onValueChange = { next ->
                if (next.text != value.text) {
                    undoStack.add(EditorSnapshot(value))
                    redoStack.clear()
                }
                value = next
            },
            scrollSelectionRequest = scrollSelectionRequest,
            modifier = Modifier.weight(1f)
        )
        if (searchVisible) {
            EditorSearchPanel(
                query = searchQuery,
                replacement = replaceQuery,
                currentMatch = activeMatch,
                matchCount = matches.size,
                caseSensitive = caseSensitive,
                wholeWord = wholeWord,
                onQueryChange = { searchQuery = it },
                onReplacementChange = { replaceQuery = it },
                onToggleCaseSensitive = { caseSensitive = !caseSensitive },
                onToggleWholeWord = { wholeWord = !wholeWord },
                onPrevious = {
                    selectMatch(if (activeMatch < 0) matches.lastIndex else activeMatch - 1)
                },
                onNext = { selectMatch(if (activeMatch < 0) 0 else activeMatch + 1) },
                onReplace = ::replaceCurrentMatch,
                onReplaceAll = ::replaceAllMatches,
                onClose = {
                    searchVisible = false
                    activeMatch = -1
                }
            )
        }
    }

    if (saving) {
        SavingDialog()
    }

    if (showCloseConfirmation) {
        UnsavedChangesDialog(
            fileName = document.target.displayName,
            onDismiss = { showCloseConfirmation = false },
            onDiscard = {
                showCloseConfirmation = false
                onClose()
            },
            onSaveAndExit = {
                showCloseConfirmation = false
                save(closeAfterSave = true)
            }
        )
    }
}

@Composable
private fun EditorActionBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit
) {
    Surface(color = colorResource(R.color.pcp_top_bar)) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorIconButton(
                    icon = EditorIcon.UNDO,
                    description = t("editor.undo"),
                    enabled = canUndo,
                    onClick = onUndo,
                    modifier = Modifier.weight(1f)
                )
                EditorIconButton(
                    icon = EditorIcon.REDO,
                    description = t("editor.redo"),
                    enabled = canRedo,
                    onClick = onRedo,
                    modifier = Modifier.weight(1f)
                )
                EditorIconButton(
                    icon = EditorIcon.SAVE,
                    description = t("editor.save"),
                    onClick = onSave,
                    modifier = Modifier.weight(1f)
                )
                EditorIconButton(
                    icon = EditorIcon.SEARCH,
                    description = t("editor.search"),
                    onClick = onSearch,
                    modifier = Modifier.weight(1f)
                )
                EditorIconButton(
                    icon = EditorIcon.CLOSE,
                    description = t("editor.close"),
                    onClick = onClose,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun EditorInfoBar(
    fileName: String,
    modified: Boolean,
    position: String
) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (modified) "*$fileName" else fileName,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = position,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EditorSearchPanel(
    query: String,
    replacement: String,
    currentMatch: Int,
    matchCount: Int,
    caseSensitive: Boolean,
    wholeWord: Boolean,
    onQueryChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onToggleCaseSensitive: () -> Unit,
    onToggleWholeWord: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    val blue = Color(0xFF2563EB)
    val disabledBlue = blue.copy(alpha = 0.35f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(
                        Locale.getDefault(),
                        t("editor.search_results"),
                        if (currentMatch >= 0) currentMatch + 1 else 0,
                        matchCount
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onToggleCaseSensitive,
                    modifier = Modifier.semantics {
                        contentDescription = t("editor.case_sensitive")
                    }
                ) {
                    Text(
                        text = "Aa",
                        color = if (caseSensitive) blue else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(
                    onClick = onToggleWholeWord,
                    modifier = Modifier.semantics {
                        contentDescription = t("editor.whole_word")
                    }
                ) {
                    Text(
                        text = "W",
                        color = if (wholeWord) blue else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            SearchInputRow(
                label = t("editor.find"),
                value = query,
                onValueChange = onQueryChange,
                autoFocus = true
            )
            SearchInputRow(
                label = t("editor.replace"),
                value = replacement,
                onValueChange = onReplacementChange
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchTextAction(
                    text = t("editor.previous_match"),
                    enabled = matchCount > 0,
                    color = if (matchCount > 0) blue else disabledBlue,
                    onClick = onPrevious,
                    modifier = Modifier.weight(1f)
                )
                SearchTextAction(
                    text = t("editor.next_match"),
                    enabled = matchCount > 0,
                    color = if (matchCount > 0) blue else disabledBlue,
                    onClick = onNext,
                    modifier = Modifier.weight(1f)
                )
                SearchTextAction(
                    text = t("editor.replace"),
                    enabled = matchCount > 0,
                    color = if (matchCount > 0) blue else disabledBlue,
                    onClick = onReplace,
                    modifier = Modifier.weight(1f)
                )
                SearchTextAction(
                    text = t("editor.replace_all"),
                    enabled = matchCount > 0,
                    color = if (matchCount > 0) blue else disabledBlue,
                    onClick = onReplaceAll,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = t("common.cancel")
                        }
                ) {
                    Canvas(Modifier.size(22.dp)) {
                        val stroke = 2.dp.toPx()
                        drawLine(
                            blue,
                            Offset(size.width * 0.24f, size.height * 0.24f),
                            Offset(size.width * 0.76f, size.height * 0.76f),
                            stroke,
                            StrokeCap.Round
                        )
                        drawLine(
                            blue,
                            Offset(size.width * 0.76f, size.height * 0.24f),
                            Offset(size.width * 0.24f, size.height * 0.76f),
                            stroke,
                            StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    autoFocus: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.width(42.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        PcpTextField(
            value = value,
            onValueChange = onValueChange,
            underline = true,
            autoFocus = autoFocus,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SearchTextAction(
    text: String,
    enabled: Boolean,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorTextArea(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    scrollSelectionRequest: Int,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    // 缩放始终由图层完成，不改字号：不重排，松手也没有落字号的跳变。
    var previewScale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    var contentWidth by remember { mutableIntStateOf(0) }
    var contentHeight by remember { mutableIntStateOf(0) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    var viewportHeight by remember { mutableIntStateOf(0) }
    // 键盘动画期间视口会逐帧变小，文本最小高度不能跟着变，否则整篇文本每帧重排。
    var maxViewportHeight by remember { mutableIntStateOf(0) }
    var pinching by remember { mutableStateOf(false) }
    var caretRevealTick by remember { mutableIntStateOf(0) }
    var areaBottomInWindow by remember { mutableIntStateOf(0) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var handlesVisible by remember { mutableStateOf(false) }
    var textFocused by remember { mutableStateOf(false) }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val imeInsets = WindowInsets.ime

    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
    val digits = lineCount.toString().length.coerceAtLeast(1)
    val gutterText = remember(lineCount) {
        buildString {
            for (line in 1..lineCount) {
                if (line > 1) append('\n')
                append(line)
            }
        }
    }
    val fontSize = 13.sp
    val lineHeight = 20.sp
    val gutterWidth = (digits * 10 + 14).dp
    val textStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = FontFamily.Monospace,
        fontSize = fontSize,
        lineHeight = lineHeight
    )
    val lineHeightPx = with(density) { lineHeight.toPx() }
    val textPaddingPx = with(density) { 8.dp.toPx() }

    fun maxScrollX() = (contentWidth * previewScale - viewportWidth).coerceAtLeast(0f)
    fun maxScrollY() = (contentHeight * previewScale - viewportHeight).coerceAtLeast(0f)

    // 以视口中心为锚点缩放；已经贴边的一侧保持贴边，画面不会越过内容边缘。
    fun zoomBy(factor: Float) {
        if (!factor.isFinite() || factor <= 0f) return
        flingJob?.cancel()
        val total = previewScale
        val nextTotal = (total * factor).coerceIn(MIN_EDITOR_ZOOM, MAX_EDITOR_ZOOM)
        if (nextTotal == total) return
        val applied = nextTotal / total
        val maxXOld = maxScrollX()
        val maxYOld = maxScrollY()
        previewScale *= applied
        offsetX = zoomedOffset(offsetX, viewportWidth / 2f, applied, maxXOld, maxScrollX())
        offsetY = zoomedOffset(offsetY, viewportHeight / 2f, applied, maxYOld, maxScrollY())
    }

    fun startFling(velocityX: Float, velocityY: Float) {
        flingJob?.cancel()
        flingJob = scope.launch {
            var vx = velocityX
            var vy = velocityY
            var lastFrame = 0L
            while (isActive && (abs(vx) > 60f || abs(vy) > 60f)) {
                val frame = withFrameNanos { it }
                val elapsed = if (lastFrame == 0L) 0f else (frame - lastFrame) / 1_000_000f
                lastFrame = frame
                if (elapsed > 0f) {
                    offsetX = (offsetX - vx * elapsed / 1000f).coerceIn(0f, maxScrollX())
                    offsetY = (offsetY - vy * elapsed / 1000f).coerceIn(0f, maxScrollY())
                    val decay = 0.9985f.pow(elapsed)
                    vx *= decay
                    vy *= decay
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                areaBottomInWindow = it.boundsInWindow().bottom.roundToInt()
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var gesturePinching = false
                    var referenceDistance = 0f
                    var panning = false
                    var slop = 0f
                    var lastPosition = down.position
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    flingJob?.cancel()
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            val first = pressed[0]
                            val second = pressed[1]
                            val distance = (first.position - second.position).getDistance()
                            if (!gesturePinching) {
                                gesturePinching = true
                                panning = false
                                pinching = true
                                referenceDistance = distance
                            } else if (referenceDistance > 1f && distance > 1f) {
                                val factor = distance / referenceDistance
                                if (abs(factor - 1f) >= ZOOM_STEP_THRESHOLD) {
                                    zoomBy(factor)
                                    referenceDistance = distance
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1) {
                            val change = pressed[0]
                            val delta = change.position - lastPosition
                            lastPosition = change.position
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!gesturePinching) {
                                if (!panning && !change.isConsumed) {
                                    slop += delta.getDistance()
                                    if (slop > viewConfiguration.touchSlop) {
                                        panning = true
                                    }
                                }
                                if (panning && !change.isConsumed) {
                                    offsetX = (offsetX - delta.x).coerceIn(0f, maxScrollX())
                                    offsetY = (offsetY - delta.y).coerceIn(0f, maxScrollY())
                                    change.consume()
                                }
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                    if (gesturePinching) {
                        pinching = false
                        caretRevealTick++
                    } else if (panning) {
                        val velocity = tracker.calculateVelocity()
                        if (abs(velocity.x) > 80f || abs(velocity.y) > 80f) {
                            startFling(velocity.x, velocity.y)
                        }
                    }
                }
            }
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val gutterWidthPx = with(density) { gutterWidth.toPx() }
        val minimumTextWidth = (with(density) { viewportWidth.toDp() } - gutterWidth)
            .coerceAtLeast(1.dp)
        val dividerOffset = gutterWidth * previewScale - with(density) {
            offsetX.toDp()
        }
        // 正文下方留一截空档：最后一行不贴屏幕底边，也留出缩放的余量。
        val trailingSpace = if (lineCount * lineHeightPx > maxViewportHeight) {
            with(density) { maxViewportHeight.toDp() } * 0.4f
        } else {
            0.dp
        }
        val caretBottomMargin = with(density) { 8.dp.toPx() }
        val textOriginX = gutterWidthPx + textPaddingPx
        val textOriginY = textPaddingPx
        // 光标竖杠默认 2dp 粗、从 rect.left 往右画，中心在 left + 1dp。
        val cursorHalfWidthPx = with(density) { 1.dp.toPx() }

        // 文本下标 -> 屏幕坐标（光标行底部）。
        fun anchorOf(index: Int, centerOnBar: Boolean = false): Offset? {
            val result = layoutResult ?: return null
            val target = index.coerceIn(0, value.text.length)
            val rect = result.getCursorRect(target)
            val barCenter = if (centerOnBar) cursorHalfWidthPx else 0f
            return Offset(
                (textOriginX + rect.left + barCenter) * previewScale - offsetX,
                (textOriginY + rect.bottom) * previewScale - offsetY
            )
        }

        // 屏幕坐标 -> 文本下标。
        fun indexAt(screen: Offset): Int? {
            val result = layoutResult ?: return null
            val x = (screen.x + offsetX) / previewScale - textOriginX
            val y = (screen.y + offsetY) / previewScale - textOriginY - lineHeightPx / 2f
            return result.getOffsetForPosition(Offset(x, y))
        }

        LaunchedEffect(scrollSelectionRequest) {
            if (scrollSelectionRequest <= 0 || value.selection.collapsed || value.text.isEmpty()) {
                return@LaunchedEffect
            }
            val textLayout = textMeasurer.measure(
                text = AnnotatedString(value.text),
                style = textStyle,
                softWrap = false,
                maxLines = Int.MAX_VALUE,
                constraints = Constraints()
            )
            val start = minOf(value.selection.start, value.selection.end)
                .coerceIn(0, value.text.lastIndex)
            val box = textLayout.getBoundingBox(start)
            val textStartPx = (gutterWidthPx + textPaddingPx) * previewScale
            offsetX = (textStartPx + box.left * previewScale - viewportWidth / 3f)
                .coerceIn(0f, maxScrollX())
            offsetY = (textPaddingPx * previewScale + box.top * previewScale -
                viewportHeight / 3f).coerceIn(0f, maxScrollY())
        }
        // 输入法遮住光标所在行时，让文本随键盘一起上移；双指缩放期间不参与。
        // 常驻协程跟随键盘动画，每帧只做 O(1) 计算，不重启、不遍历文本。
        val imeVisible = WindowInsets.isImeVisible
        val latestSelection by rememberUpdatedState(value.selection)
        val latestTextLength by rememberUpdatedState(value.text.length)

        fun revealCaret() {
            if (pinching || viewportHeight <= 0) return
            val result = layoutResult ?: return
            val bottomInset = imeInsets.getBottom(density)
            if (bottomInset <= 0) return
            val coveredBottom = (areaBottomInWindow - (windowHeight - bottomInset)).coerceAtLeast(0)
            val paneBottom = viewportHeight - caretBottomMargin
            // 文本区本身也会被 imePadding 压缩，取两者中更靠上的可视底边。
            val visibleBottom = minOf(paneBottom, viewportHeight - coveredBottom - caretBottomMargin)
            if (visibleBottom <= 0f) return
            val caret = latestSelection.end.coerceIn(0, latestTextLength)
            val caretBottom = (textOriginY + result.getCursorRect(caret).bottom) * previewScale
            if (caretBottom - offsetY <= visibleBottom) return
            offsetY = (caretBottom - visibleBottom).coerceIn(0f, maxScrollY())
        }

        LaunchedEffect(imeVisible) {
            if (!imeVisible) return@LaunchedEffect
            snapshotFlow { imeInsets.getBottom(density) }.collect { revealCaret() }
        }

        LaunchedEffect(value.selection, caretRevealTick) {
            revealCaret()
            withFrameNanos { }
            if (!pinching) {
                revealCaret()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    viewportWidth = it.width
                    viewportHeight = it.height
                    if (it.height > maxViewportHeight) {
                        maxViewportHeight = it.height
                    }
                    // 键盘收起时视口变高、滚动上限变小，把越界的偏移逐帧收回来。
                    offsetX = offsetX.coerceIn(0f, maxScrollX())
                    offsetY = offsetY.coerceIn(0f, maxScrollY())
                }
                .clipToBounds()
        ) {
            Box(
                modifier = Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .graphicsLayer {
                        scaleX = previewScale
                        scaleY = previewScale
                        translationX = -offsetX
                        translationY = -offsetY
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                Column(
                    modifier = Modifier
                        .onSizeChanged { size ->
                            contentWidth = size.width
                            contentHeight = size.height
                            offsetX = offsetX.coerceIn(0f, maxScrollX())
                            offsetY = offsetY.coerceIn(0f, maxScrollY())
                        }
                ) {
                Row {
                    Column(
                        modifier = Modifier
                            .width(gutterWidth)
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        // 行号用单个 Text 绘制：缩放时只重排一次，而不是每行一个组合项。
                        Text(
                            text = gutterText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 7.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            textAlign = TextAlign.End,
                            softWrap = false
                        )
                    }
                    val selectionColors = LocalTextSelectionColors.current
                    CompositionLocalProvider(
                        // 原生手柄按未缩放的排版坐标摆放，缩放后必然错位；统一隐藏，改用自绘手柄。
                        LocalTextSelectionColors provides TextSelectionColors(
                            handleColor = Color.Transparent,
                            backgroundColor = selectionColors.backgroundColor
                        )
                    ) {
                        BasicTextField(
                            value = value,
                            onValueChange = { next ->
                                // 选区变化（点击/拖选）时显示手柄，打字时收起。
                                handlesVisible = textFocused && next.text == value.text
                                onValueChange(next)
                            },
                            onTextLayout = { layoutResult = it },
                            modifier = Modifier
                                .onFocusChanged { textFocused = it.isFocused }
                                .widthIn(min = minimumTextWidth)
                                .heightIn(min = with(density) { maxViewportHeight.toDp() })
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            textStyle = textStyle,
                            cursorBrush = if (pinching) {
                                SolidColor(Color.Transparent)
                            } else {
                                SolidColor(MaterialTheme.colorScheme.primary)
                            }
                        )
                    }
                }
                if (trailingSpace > 0.dp) {
                    Spacer(Modifier.height(trailingSpace))
                }
                }
            }
            Box(
                modifier = Modifier
                    .offset(x = dividerOffset - 1.dp)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            val showHandles = handlesVisible && textFocused && !pinching
            if (showHandles) {
                val handleColor = MaterialTheme.colorScheme.primary
                if (value.selection.collapsed) {
                    EditorHandle(
                        kind = HandleKind.CURSOR,
                        color = handleColor,
                        anchor = { anchorOf(value.selection.end, centerOnBar = true) },
                        onDragTo = { position ->
                            indexAt(position)?.let { index ->
                                onValueChange(value.copy(selection = TextRange(index)))
                            }
                        }
                    )
                } else {
                    val selStart = minOf(value.selection.start, value.selection.end)
                    val selEnd = maxOf(value.selection.start, value.selection.end)
                    EditorHandle(
                        kind = HandleKind.LEFT,
                        color = handleColor,
                        anchor = { anchorOf(selStart) },
                        onDragTo = { position ->
                            indexAt(position)?.let { index ->
                                onValueChange(
                                    value.copy(selection = TextRange(minOf(index, selEnd), selEnd))
                                )
                            }
                        }
                    )
                    EditorHandle(
                        kind = HandleKind.RIGHT,
                        color = handleColor,
                        anchor = { anchorOf(selEnd) },
                        onDragTo = { position ->
                            indexAt(position)?.let { index ->
                                onValueChange(
                                    value.copy(selection = TextRange(selStart, maxOf(index, selStart)))
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorIconButton(
    icon: EditorIcon,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = 2.dp.toPx()
            when (icon) {
                EditorIcon.UNDO -> drawCurvedArrow(color, stroke, mirrored = false)
                EditorIcon.REDO -> drawCurvedArrow(color, stroke, mirrored = true)
                EditorIcon.SAVE -> {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(size.width * 0.18f, size.height * 0.14f),
                        size = Size(size.width * 0.64f, size.height * 0.72f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                        style = Stroke(stroke)
                    )
                    drawRect(
                        color = color,
                        topLeft = Offset(size.width * 0.33f, size.height * 0.2f),
                        size = Size(size.width * 0.34f, size.height * 0.22f),
                        style = Stroke(stroke * 0.8f)
                    )
                    drawCircle(
                        color = color,
                        radius = size.minDimension * 0.12f,
                        center = Offset(size.width * 0.5f, size.height * 0.66f),
                        style = Stroke(stroke * 0.8f)
                    )
                }
                EditorIcon.SEARCH -> {
                    drawCircle(
                        color = color,
                        radius = size.minDimension * 0.25f,
                        center = Offset(size.width * 0.42f, size.height * 0.42f),
                        style = Stroke(stroke)
                    )
                    drawLine(
                        color,
                        Offset(size.width * 0.6f, size.height * 0.6f),
                        Offset(size.width * 0.82f, size.height * 0.82f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                EditorIcon.CLOSE -> {
                    drawLine(
                        color,
                        Offset(size.width * 0.25f, size.height * 0.25f),
                        Offset(size.width * 0.75f, size.height * 0.75f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color,
                        Offset(size.width * 0.75f, size.height * 0.25f),
                        Offset(size.width * 0.25f, size.height * 0.75f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private const val ARROW_HEAD_ANGLE = 0.6f
private const val MIN_EDITOR_ZOOM = 0.5f
private const val MAX_EDITOR_ZOOM = 2.0f
private const val ZOOM_STEP_THRESHOLD = 0.008f

/** 缩放时判定是否已贴边的容差（像素）。 */
private const val EDGE_TOLERANCE = 1f

/**
 * @brief 计算以 [center] 为锚点缩放后的滚动偏移。
 *
 * 已经贴边的一侧保持贴边（不会越过内容边缘），其余情况让锚点处的内容停在原地。
 * @param offset 当前滚动偏移。
 * @param center 视口中心（锚点）。
 * @param appliedScale 本次实际生效的缩放比例。
 * @param maxOld 缩放前可滚动的上限。
 * @param maxNew 缩放后可滚动的上限。
 * @return 新的滚动偏移。
 */
internal fun zoomedOffset(
    offset: Float,
    center: Float,
    appliedScale: Float,
    maxOld: Float,
    maxNew: Float
): Float = when {
    offset <= EDGE_TOLERANCE -> 0f
    offset >= maxOld - EDGE_TOLERANCE -> maxNew
    else -> ((offset + center) * appliedScale - center).coerceIn(0f, maxNew)
}

/**
 * @brief 绘制拱形弯曲箭头，用于撤销/重做。
 * @param color 线条颜色。
 * @param stroke 线宽（像素）。
 * @param mirrored 是否水平镜像（重做方向）。
 */
private fun DrawScope.drawCurvedArrow(color: Color, stroke: Float, mirrored: Boolean) {
    fun x(fraction: Float) = (if (mirrored) 1f - fraction else fraction) * size.width
    fun y(fraction: Float) = fraction * size.height
    val tip = Offset(x(0.24f), y(0.56f))
    val control = Offset(x(0.54f), y(0.18f))
    val path = Path().apply {
        moveTo(x(0.80f), y(0.76f))
        cubicTo(x(0.80f), y(0.26f), control.x, control.y, tip.x, tip.y)
    }
    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    val dx = tip.x - control.x
    val dy = tip.y - control.y
    val length = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
    val backX = -dx / length
    val backY = -dy / length
    val cosAngle = cos(ARROW_HEAD_ANGLE)
    val sinAngle = sin(ARROW_HEAD_ANGLE)
    val barbLength = size.minDimension * 0.3f
    val barb1 = Offset(backX * cosAngle - backY * sinAngle, backX * sinAngle + backY * cosAngle)
    val barb2 = Offset(backX * cosAngle + backY * sinAngle, -backX * sinAngle + backY * cosAngle)
    drawLine(color, tip, tip + barb1 * barbLength, stroke, StrokeCap.Round)
    drawLine(color, tip, tip + barb2 * barbLength, stroke, StrokeCap.Round)
}

private enum class HandleKind { CURSOR, LEFT, RIGHT }

/**
 * @brief 自绘光标/选择手柄。
 *
 * 位置由文本排版坐标换算成屏幕坐标（含缩放与滚动），因此和闪烁的光标始终一致；
 * 手柄大小固定，不随缩放变化。
 * @param kind 手柄类型。
 * @param color 手柄颜色。
 * @param anchor 手柄尖角应贴住的屏幕坐标（光标行底部）。
 * @param onDragTo 拖动到的屏幕坐标。
 */
@Composable
private fun EditorHandle(
    kind: HandleKind,
    color: Color,
    anchor: () -> Offset?,
    onDragTo: (Offset) -> Unit
) {
    val density = LocalDensity.current
    val radius = with(density) { 10.dp.toPx() }
    val currentAnchor by rememberUpdatedState(anchor)
    val currentDrag by rememberUpdatedState(onDragTo)
    Box(
        modifier = Modifier
            .offset {
                val point = currentAnchor()
                if (point == null) {
                    IntOffset(-100000, -100000)
                } else {
                    IntOffset((point.x - 2 * radius).roundToInt(), point.y.roundToInt())
                }
            }
            .size(with(density) { 40.dp })
            .pointerInput(Unit) {
                var dragStart = Offset.Zero
                var moved = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        dragStart = currentAnchor() ?: Offset.Zero
                        moved = Offset.Zero
                    },
                    onDrag = { change, delta ->
                        change.consume()
                        moved += delta
                        currentDrag(dragStart + moved)
                    }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = radius
            val square = CornerRadius.Zero
            val rounded = CornerRadius(r, r)
            when (kind) {
                HandleKind.CURSOR -> {
                    val cx = 2 * r
                    val cy = r * 1.4142f
                    // 正方形旋转 45°，左上角变成朝上的尖角，正好落在光标行底部。
                    rotate(45f, pivot = Offset(cx, cy)) {
                        drawPath(
                            Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        cx - r, cy - r, cx + r, cy + r,
                                        square, rounded, rounded, rounded
                                    )
                                )
                            },
                            color
                        )
                    }
                }
                HandleKind.LEFT -> drawPath(
                    Path().apply {
                        addRoundRect(
                            RoundRect(0f, 0f, 2 * r, 2 * r, rounded, square, rounded, rounded)
                        )
                    },
                    color
                )
                HandleKind.RIGHT -> drawPath(
                    Path().apply {
                        addRoundRect(
                            RoundRect(2 * r, 0f, 4 * r, 2 * r, square, rounded, rounded, rounded)
                        )
                    },
                    color
                )
            }
        }
    }
}

private enum class EditorIcon {
    UNDO,
    REDO,
    SAVE,
    SEARCH,
    CLOSE
}

@Composable
private fun SavingDialog() {
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                Text(
                    text = t("editor.loading"),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Composable
private fun UnsavedChangesDialog(
    fileName: String,
    onDismiss: () -> Unit,
    onDiscard: () -> Unit,
    onSaveAndExit: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column {
                Text(
                    text = fileName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                HorizontalDivider()
                Text(
                    text = t("editor.unsaved_prompt"),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDiscard) {
                        Text(t("editor.discard"), color = Color(0xFF2563EB))
                    }
                    TextButton(onClick = onSaveAndExit) {
                        Text(t("editor.save_and_exit"), color = Color(0xFF2563EB))
                    }
                }
            }
        }
    }
}

private fun editorPosition(value: TextFieldValue): String {
    val text = value.text
    val cursor = value.selection.end.coerceIn(0, text.length)
    val beforeCursor = text.substring(0, cursor)
    val line = beforeCursor.count { it == '\n' } + 1
    val column = cursor - beforeCursor.lastIndexOf('\n')
    val selectedCount = if (value.selection.collapsed) {
        0
    } else {
        val start = minOf(value.selection.start, value.selection.end).coerceAtLeast(0)
        val end = maxOf(value.selection.start, value.selection.end).coerceAtMost(text.length)
        text.codePointCount(start, end)
    }
    return if (selectedCount > 0) "$line:$column ($selectedCount)" else "$line:$column"
}

private fun findTextMatches(
    text: String,
    query: String,
    caseSensitive: Boolean,
    wholeWord: Boolean
): List<TextRange> {
    if (query.isEmpty() || text.isEmpty()) return emptyList()
    val haystack = if (caseSensitive) text else text.lowercase()
    val needle = if (caseSensitive) query else query.lowercase()
    if (needle.isEmpty()) return emptyList()
    val queryStartsWord = needle.first().isWordCharacter()
    val queryEndsWord = needle.last().isWordCharacter()
    val matches = mutableListOf<TextRange>()
    var offset = haystack.indexOf(needle)
    while (offset >= 0) {
        val end = offset + needle.length
        val wholeWordMatches = !wholeWord ||
            (
                (!queryStartsWord || offset == 0 ||
                    !haystack[offset - 1].isWordCharacter()) &&
                    (!queryEndsWord || end == haystack.length ||
                        !haystack[end].isWordCharacter())
                )
        if (wholeWordMatches) {
            matches.add(TextRange(offset, end))
        }
        offset = haystack.indexOf(needle, offset + 1)
    }
    return matches
}

private fun Char.isWordCharacter(): Boolean =
    isLetterOrDigit() || this == '_'
