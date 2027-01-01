/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
 * even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If
 * not, see <https://www.gnu.org/licenses/>.
 *
 * @file ScriptsPage.kt
 * @brief 脚本管理界面。
 *
 * 该代码文件实现 PCP 外部脚本目录、脚本列表和预制脚本的管理操作。
 */
package com.pcptoolkit.app.feature.script

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pcptoolkit.app.feature.editor.ScriptTextEditorTarget
import com.pcptoolkit.app.feature.editor.TextEditorTarget
import com.pcptoolkit.app.core.file.BookmarkStore
import com.pcptoolkit.app.core.file.FileProperties
import com.pcptoolkit.app.core.file.FileSelection
import com.pcptoolkit.app.core.file.formatFileSize
import com.pcptoolkit.app.core.file.formatModifiedTime
import com.pcptoolkit.app.core.file.shareFiles
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpTextField
import com.pcptoolkit.app.ui.PcpBatchDeleteDialog
import com.pcptoolkit.app.ui.PcpActionDialog
import com.pcptoolkit.app.ui.PcpActionIcon
import com.pcptoolkit.app.ui.PcpDialogAction
import com.pcptoolkit.app.ui.PcpPropertiesDialog
import com.pcptoolkit.app.ui.PcpPropertyItem
import com.pcptoolkit.app.ui.PcpRenameDialog
import com.pcptoolkit.app.ui.PcpCategoryTabs
import com.pcptoolkit.app.ui.PcpColors
import com.pcptoolkit.app.ui.PcpFileIcon
import com.pcptoolkit.app.ui.PcpFileKind
import com.pcptoolkit.app.ui.PcpFileRowContent
import com.pcptoolkit.app.ui.PcpSelectableFileRow
import com.pcptoolkit.app.ui.PcpSelectionToolBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val PRESET_DIR = "scripts"

private enum class ScriptSection(val titleKey: String) {
    LIST("scripts.list"),
    PRESETS("scripts.preset")
}

/**
 * @brief 显示脚本管理页面。
 */
@Composable
internal fun ScriptsPage(
    onEditText: (TextEditorTarget) -> Unit,
    onToast: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(ScriptSection.LIST) }
    var scripts by remember { mutableStateOf(emptyList<ScriptEntry>()) }
    val presets = remember {
        context.assets.list(PRESET_DIR)
            ?.filter { it.endsWith(ScriptStore.EXTENSION, ignoreCase = true) }
            ?.sorted()
            .orEmpty()
    }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<ScriptEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<List<ScriptEntry>?>(null) }
    var deleteBatchMode by remember { mutableStateOf(false) }
    var pendingRename by remember { mutableStateOf<ScriptEntry?>(null) }
    var renameName by remember { mutableStateOf("") }
    var pendingExport by remember { mutableStateOf<List<ScriptEntry>?>(null) }
    var pendingProperties by remember { mutableStateOf<FileProperties?>(null) }
    var selection by remember { mutableStateOf(FileSelection()) }
    val bookmarkPrefs = remember(context) {
        context.getSharedPreferences("script_bookmarks", Context.MODE_PRIVATE)
    }
    val bookmarkStore = remember(bookmarkPrefs) { BookmarkStore(bookmarkPrefs) }
    var bookmarkedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    fun reportFailure(action: String, error: Throwable) {
        onToast(
            "$action: ${error.message ?: error.javaClass.simpleName}",
            true
        )
    }

    fun clearSelection() {
        selection = selection.clear()
    }

    fun bookmarkKey(): String = context.packageName

    fun bookmarksForCurrentDirectory(): Set<String> =
        bookmarkStore.read(bookmarkKey())

    fun toggleBookmark(entry: ScriptEntry) {
        bookmarkedPaths = bookmarkStore.toggle(bookmarkKey(), entry.name)
    }

    fun reload(showRefreshIndicator: Boolean = false) {
        if (showRefreshIndicator) {
            refreshing = true
        } else {
            loading = true
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ScriptStore.list(context)
            }
            loading = false
            refreshing = false
            if (result == null) {
                scripts = emptyList()
                bookmarkedPaths = emptySet()
                clearSelection()
                onToast(t("scripts.read_failed"), true)
            } else {
                val validNames = result.mapTo(mutableSetOf()) { it.name }
                val currentBookmarks = bookmarksForCurrentDirectory()
                val marked = currentBookmarks.intersect(validNames)
                if (marked != currentBookmarks) {
                    bookmarkStore.write(bookmarkKey(), marked)
                }
                scripts = result.sortedWith(
                    compareByDescending<ScriptEntry> { it.name in marked }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                )
                bookmarkedPaths = marked
                selection = selection.reconcile(validNames)
            }
        }
    }

    fun addPreset(name: String) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ScriptStore.addPreset(context, name) }
            }
            busy = false
            result.onSuccess {
                reload()
            }.onFailure {
                reportFailure(t("scripts.add_failed"), it)
            }
        }
    }

    fun deleteEntries(entries: List<ScriptEntry>) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    entries.forEach { ScriptStore.delete(context, it) }
                }
            }
            busy = false
            result.onSuccess {
                clearSelection()
                reload()
            }.onFailure {
                clearSelection()
                reload()
                reportFailure(t("scripts.delete_failed"), it)
            }
        }
    }

    fun renameEntry() {
        val entry = pendingRename ?: return
        val requestedName = renameName.trim()
        if (requestedName.isBlank()) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ScriptStore.rename(context, entry, requestedName) }
            }
            busy = false
            result.onSuccess {
                pendingRename = null
                renameName = ""
                reload()
            }.onFailure {
                reportFailure(t("scripts.rename_failed"), it)
            }
        }
    }

    fun showProperties(entry: ScriptEntry) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ScriptStore.getProperties(context, entry) }
            }
            busy = false
            result.onSuccess { pendingProperties = it }
                .onFailure {
                    reportFailure(t("scripts.properties_failed"), it)
                }
        }
    }

    fun shareEntries(entries: List<ScriptEntry>) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ScriptStore.prepareShareFiles(context, entries) }
            }
            busy = false
            result.onSuccess { files ->
                runCatching {
                    shareFiles(context, files, t("scripts.share"))
                    clearSelection()
                }.onFailure {
                    reportFailure(t("scripts.share_failed"), it)
                }
            }.onFailure {
                reportFailure(t("scripts.share_failed"), it)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { ScriptStore.importScript(context, uri) }
                }
                busy = false
                result.onSuccess {
                    section = ScriptSection.LIST
                    reload()
                }.onFailure {
                    reportFailure(t("scripts.import_failed"), it)
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val target = pendingExport
        pendingExport = null
        if (uri != null && target != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        ScriptStore.exportEntriesToUri(context, target, uri)
                    }
                }
                busy = false
                result.onSuccess {
                    clearSelection()
                }.onFailure {
                    reportFailure(t("scripts.export_failed"), it)
                }
            }
        }
    }

    fun selectBySwipe(entry: ScriptEntry) {
        selection = selection.swipe(entry.name, scripts.map { it.name })
    }

    fun handleScriptClick(entry: ScriptEntry) {
        if (selection.active) {
            selection = selection.toggle(entry.name)
        } else {
            onEditText(ScriptTextEditorTarget(entry))
        }
    }

    BackHandler(enabled = selection.active) {
        clearSelection()
    }

    LaunchedEffect(Unit) {
        reload()
    }

    pendingAction?.let { entry ->
        val actionEntries = if (selection.active &&
            entry.name in selection.selected
        ) {
            scripts.filter { it.name in selection.selected }
        } else {
            listOf(entry)
        }
        val primary = actionEntries.first()
        val heading = if (actionEntries.size > 1) {
            String.format(
                Locale.getDefault(),
                t("scripts.multi_item_name"),
                primary.name,
                actionEntries.size - 1
            )
        } else {
            primary.name
        }
        PcpActionDialog(
            title = heading,
            onDismiss = { pendingAction = null },
            actions = listOf(
                PcpDialogAction(
                    t("scripts.delete"),
                    PcpActionIcon.DELETE,
                    column = 0,
                    destructive = true
                ) {
                    pendingAction = null
                    deleteBatchMode = selection.active
                    pendingDelete = actionEntries
                },
                PcpDialogAction(
                    t("scripts.properties"),
                    PcpActionIcon.PROPERTIES,
                    column = 0,
                    enabled = actionEntries.size == 1 && !selection.active
                ) {
                    if (actionEntries.size == 1 && !selection.active) {
                        pendingAction = null
                        showProperties(actionEntries.first())
                    }
                },
                PcpDialogAction(t("scripts.export"), PcpActionIcon.EXPORT, column = 0) {
                    pendingAction = null
                    pendingExport = actionEntries
                    exportLauncher.launch(
                        if (actionEntries.size > 1) {
                            "PCP-scripts.zip"
                        } else {
                            actionEntries.first().name
                        }
                    )
                },
                PcpDialogAction(
                    t("scripts.rename"),
                    PcpActionIcon.RENAME,
                    column = 1,
                    enabled = actionEntries.size == 1 && !selection.active
                ) {
                    if (actionEntries.size == 1 && !selection.active) {
                        pendingAction = null
                        pendingRename = actionEntries.first()
                        renameName = actionEntries.first().name
                    }
                },
                PcpDialogAction(t("scripts.share"), PcpActionIcon.SHARE, column = 1) {
                    pendingAction = null
                    shareEntries(actionEntries)
                }
            )
        )
    }

    pendingDelete?.let { entries ->
        DeleteScriptsDialog(
            entries = entries,
            batchMode = deleteBatchMode,
            onConfirm = {
                pendingDelete = null
                deleteBatchMode = false
                deleteEntries(entries)
            },
            onDismiss = {
                pendingDelete = null
                deleteBatchMode = false
            }
        )
    }

    pendingRename?.let {
        PcpRenameDialog(
            title = t("scripts.rename"),
            name = renameName,
            hint = t("scripts.name"),
            onNameChange = { renameName = it },
            onConfirm = ::renameEntry,
            onDismiss = {
                pendingRename = null
                renameName = ""
            }
        )
    }

    pendingProperties?.let { properties ->
        val modifiedTime = formatModifiedTime(properties.lastModified)
        PcpPropertiesDialog(
            title = t("scripts.properties"),
            closeLabel = t("scripts.close"),
            onDismiss = { pendingProperties = null },
            items = listOf(
                PcpPropertyItem(t("scripts.name"), properties.name),
                PcpPropertyItem(t("scripts.type"), t("scripts.type_file")),
                PcpPropertyItem(t("scripts.size"), formatFileSize(properties.size)),
                PcpPropertyItem(t("scripts.modified"), modifiedTime),
                PcpPropertyItem(t("scripts.permissions"), properties.permissions, monospace = true),
                PcpPropertyItem(t("scripts.owner"), properties.owner),
                PcpPropertyItem(t("scripts.group"), properties.group)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Spacer(Modifier.height(8.dp))
            PcpCategoryTabs(
                labels = ScriptSection.entries.map { t(it.titleKey) },
                selectedIndex = section.ordinal,
                onSelect = {
                    clearSelection()
                    section = ScriptSection.entries[it]
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (busy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(t("scripts.working"))
                    }
                }

                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { reload(showRefreshIndicator = true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 76.dp)
                    ) {
                        when {
                            loading -> item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                            section == ScriptSection.LIST && scripts.isEmpty() -> item {
                                EmptyScriptsMessage(t("scripts.no_scripts"))
                            }
                            section == ScriptSection.PRESETS && presets.isEmpty() -> item {
                                EmptyScriptsMessage(t("scripts.no_presets"))
                            }
                            section == ScriptSection.LIST -> items(scripts, key = { it.name }) { entry ->
                                PcpSelectableFileRow(
                                    itemKey = entry.name,
                                    bookmarked = entry.name in bookmarkedPaths,
                                    selected = entry.name in selection.selected,
                                    selectionMode = selection.active,
                                    onOpen = { handleScriptClick(entry) },
                                    onLongPress = if (!selection.active ||
                                        entry.name in selection.selected
                                    ) {
                                        { pendingAction = entry }
                                    } else {
                                        null
                                    },
                                    onSelect = { selectBySwipe(entry) },
                                    onBookmark = { toggleBookmark(entry) }
                                ) {
                                    PcpFileIcon(kind = PcpFileKind.TEXT)
                                    Spacer(Modifier.width(12.dp))
                                    PcpFileRowContent(
                                        name = entry.name,
                                        lastModified = entry.lastModified,
                                        size = entry.size,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            else -> items(presets, key = { it }) { name ->
                                PresetRow(
                                    name = name,
                                    enabled = !busy,
                                    onAdd = { addPreset(name) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }
        }

        if (!selection.active) {
            ScriptToolBar(
                enabled = !busy,
                onAdd = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            )
        } else {
            PcpSelectionToolBar(
                enabled = !busy,
                onSelectAll = {
                    selection = selection.selectAll(scripts.map { it.name })
                },
                onClear = ::clearSelection,
                onInvert = {
                    selection = selection.invert(scripts.map { it.name })
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun EmptyScriptsMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PresetRow(
    name: String,
    enabled: Boolean,
    onAdd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PcpFileIcon(kind = PcpFileKind.TEXT)
        Spacer(Modifier.width(12.dp))
        Text(
            text = name,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        TextButton(
            onClick = onAdd,
            enabled = enabled
        ) {
            Text(t("scripts.add"))
        }
    }
}

@Composable
private fun ScriptToolBar(
    enabled: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    }
    Surface(
        modifier = modifier,
        color = PcpColors.PRIMARY_4,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onAdd,
                enabled = enabled,
                modifier = Modifier
                    .size(64.dp)
                    .semantics { contentDescription = t("scripts.import") }
            ) {
                Canvas(Modifier.size(24.dp)) {
                    val stroke = 2.dp.toPx()
                    drawLine(
                        color = color,
                        start = Offset(size.width * 0.25f, size.height * 0.5f),
                        end = Offset(size.width * 0.75f, size.height * 0.5f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(size.width * 0.5f, size.height * 0.25f),
                        end = Offset(size.width * 0.5f, size.height * 0.75f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteScriptsDialog(
    entries: List<ScriptEntry>,
    batchMode: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = if (batchMode) {
        String.format(
            Locale.getDefault(),
            t("scripts.delete_many_title"),
            entries.size
        )
    } else {
        t("scripts.delete_title")
    }
    val displayName = entries.first().name
    val remainingLabel = if (entries.size > 1) {
        String.format(
            Locale.getDefault(),
            t("scripts.and_other_items"),
            entries.size - 1
        )
    } else null
    PcpBatchDeleteDialog(
        title = title,
        displayName = displayName,
        remainingLabel = remainingLabel,
        warning = t("scripts.delete_warning"),
        confirmLabel = t("scripts.delete"),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
