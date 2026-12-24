/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * @file SandboxFilePage.kt
 * @brief 沙箱应用文件管理界面。
 */
package com.pcptoolkit.app.feature.sandbox

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pcptoolkit.app.feature.editor.SandboxTextEditorTarget
import com.pcptoolkit.app.feature.editor.TextEditorTarget
import com.pcptoolkit.app.core.file.LatestRequestGate
import com.pcptoolkit.app.core.file.BookmarkStore
import com.pcptoolkit.app.core.file.FileSelection
import com.pcptoolkit.app.core.file.formatFileSize
import com.pcptoolkit.app.core.file.formatModifiedTime
import com.pcptoolkit.app.core.file.shareFiles
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpBatchDeleteDialog
import com.pcptoolkit.app.ui.PcpActionDialog
import com.pcptoolkit.app.ui.PcpActionIcon
import com.pcptoolkit.app.ui.PcpDialogAction
import com.pcptoolkit.app.ui.PcpPropertiesDialog
import com.pcptoolkit.app.ui.PcpPropertyItem
import com.pcptoolkit.app.ui.PcpRenameDialog
import com.pcptoolkit.app.ui.PcpTextField
import com.pcptoolkit.app.ui.PcpCategoryTabs
import com.pcptoolkit.app.ui.PcpColors
import com.pcptoolkit.app.ui.PcpFileIcon
import com.pcptoolkit.app.ui.PcpFileKind
import com.pcptoolkit.app.ui.PcpFileRowContent
import com.pcptoolkit.app.ui.PcpSelectableFileRow
import com.pcptoolkit.app.ui.PcpSelectionToolBar
import com.pcptoolkit.app.ui.pcpFileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SandboxFilePage(
    app: SandboxApp,
    onBack: () -> Unit,
    onEditText: (TextEditorTarget) -> Unit,
    onToast: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var area by remember { mutableStateOf(SandboxFileArea.APK) }
    var relativePath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(emptyList<SandboxFileEntry>()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<List<SandboxFileEntry>?>(null) }
    var pendingDelete by remember { mutableStateOf<List<SandboxFileEntry>?>(null) }
    var deleteBatchMode by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<SandboxFileEntry?>(null) }
    var pendingProperties by remember { mutableStateOf<SandboxFileProperties?>(null) }
    var pendingRename by remember { mutableStateOf<SandboxFileEntry?>(null) }
    var renameName by remember { mutableStateOf("") }
    var transferRequest by remember { mutableStateOf<FileTransferRequest?>(null) }
    var transferVisible by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newEntryName by remember { mutableStateOf("") }
    var pendingImportConflict by remember { mutableStateOf<PendingSandboxImport?>(null) }
    var importConflictPolicy by remember {
        mutableStateOf<SandboxImportConflictAction?>(null)
    }
    val backHistory = remember { mutableStateListOf<String>() }
    val forwardHistory = remember { mutableStateListOf<String>() }
    val bookmarkPrefs = remember(context) {
        context.getSharedPreferences("sandbox_file_bookmarks", Context.MODE_PRIVATE)
    }
    val bookmarkStore = remember(bookmarkPrefs) { BookmarkStore(bookmarkPrefs) }
    var bookmarkedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selection by remember { mutableStateOf(FileSelection()) }
    val listGate = remember { LatestRequestGate<FileListRequest>() }
    var listJob by remember { mutableStateOf<Job?>(null) }
    var loadedIdentity by remember { mutableStateOf<FileListRequest?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            listGate.invalidate()
            listJob?.cancel()
        }
    }

    fun currentRequest(): FileListRequest = FileListRequest(app.packageName, area, relativePath)

    fun isLatest(token: Long, key: FileListRequest): Boolean =
        key == currentRequest() && listGate.isCurrent(token, key)

    fun invalidateList() {
        listGate.invalidate()
        listJob?.cancel()
        loadedIdentity = null
        loading = true
        refreshing = false
    }

    fun directoryReady(): Boolean =
        loadedIdentity == currentRequest() && !loading && !refreshing

    fun closeTransfer() {
        transferVisible = false
        scope.launch {
            delay(280)
            if (!transferVisible) transferRequest = null
        }
    }

    fun reportFailure(action: String, error: Throwable) {
        onToast(
            "$action: ${error.message ?: error.javaClass.simpleName}",
            true
        )
    }

    fun bookmarkKey(targetArea: SandboxFileArea, targetPath: String): String =
        "${app.packageName}|${targetArea.name}|$targetPath"

    fun bookmarksFor(
        targetArea: SandboxFileArea,
        targetPath: String
    ): Set<String> = bookmarkStore.read(bookmarkKey(targetArea, targetPath))

    fun toggleBookmark(entry: SandboxFileEntry): Boolean {
        val next = bookmarkStore.toggle(bookmarkKey(area, relativePath), entry.relativePath)
        bookmarkedPaths = next
        return entry.relativePath in next
    }

    fun clearBookmark(
        targetArea: SandboxFileArea,
        targetPath: String,
        entryPath: String
    ) {
        val key = bookmarkKey(targetArea, targetPath)
        val next = bookmarkStore.remove(key, entryPath) ?: return
        if (targetArea == area && targetPath == relativePath) {
            bookmarkedPaths = next
        }
    }

    fun clearSelection() {
        selection = selection.clear()
    }

    fun reload(showRefreshIndicator: Boolean = false) {
        val request = FileListRequest(app.packageName, area, relativePath)
        val token = listGate.begin(request)
        listJob?.cancel()
        loadedIdentity = null
        if (showRefreshIndicator) {
            refreshing = true
        } else {
            loading = true
        }
        listJob = scope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    SandboxFileRepository.list(request.packageName, request.area, request.path)
                }
                if (!isLatest(token, request)) return@launch
                // 接受结果时再读取当前收藏并 prune，避免旧请求覆盖用户期间的操作。
                val marked = bookmarksFor(request.area, request.path)
                val validPaths = files.mapTo(mutableSetOf()) { it.relativePath }
                val pruned = marked.intersect(validPaths)
                if (pruned != marked) {
                    bookmarkPrefs.edit()
                        .putStringSet(bookmarkKey(request.area, request.path), pruned)
                        .apply()
                }
                entries = files.sortedWith(
                    compareByDescending<SandboxFileEntry> { it.relativePath in pruned }
                        .thenByDescending { it.isDirectory }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                )
                bookmarkedPaths = pruned
                selection = selection.reconcile(validPaths)
                loadedIdentity = request
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (!isLatest(token, request)) return@launch
                entries = emptyList()
                bookmarkedPaths = emptySet()
                reportFailure(t("sandbox.files.read_failed"), error)
            } finally {
                if (isLatest(token, request)) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }

    fun navigateTo(path: String) {
        if (path == relativePath) return
        invalidateList()
        clearSelection()
        backHistory.add(relativePath)
        forwardHistory.clear()
        relativePath = path
    }

    fun navigateBack() {
        if (backHistory.isEmpty()) return
        invalidateList()
        clearSelection()
        forwardHistory.add(relativePath)
        relativePath = backHistory.removeAt(backHistory.lastIndex)
    }

    fun navigateForward() {
        if (forwardHistory.isEmpty()) return
        invalidateList()
        clearSelection()
        backHistory.add(relativePath)
        relativePath = forwardHistory.removeAt(forwardHistory.lastIndex)
    }

    fun navigateUp() {
        if (relativePath.isBlank()) return
        navigateTo(parentPath(relativePath))
    }

    fun switchArea(nextArea: SandboxFileArea) {
        if (nextArea == area) return
        invalidateList()
        clearSelection()
        area = nextArea
        relativePath = ""
        backHistory.clear()
        forwardHistory.clear()
    }

    fun selectBySwipe(entry: SandboxFileEntry) {
        selection = selection.swipe(entry.relativePath, entries.map { it.relativePath })
    }

    fun handleEntryClick(entry: SandboxFileEntry) {
        if (selection.active) {
            selection = selection.toggle(entry.relativePath)
            return
        }
        if (!directoryReady()) return
        if (entry.isDirectory) {
            navigateTo(entry.relativePath)
        } else if (entry.isEditableText) {
            onEditText(
                SandboxTextEditorTarget(
                    packageName = app.packageName,
                    area = area,
                    relativePath = entry.relativePath,
                    displayName = entry.name
                )
            )
        }
    }

    BackHandler {
        when {
            transferVisible -> {
                closeTransfer()
                reload()
            }
            selection.active -> clearSelection()
            relativePath.isNotBlank() -> navigateUp()
            else -> onBack()
        }
    }

    fun importCandidate(
        candidate: PendingSandboxImport,
        action: SandboxImportConflictAction
    ) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SandboxFileRepository.importFile(
                        context,
                        app.packageName,
                        candidate.area,
                        candidate.directoryPath,
                        candidate.source,
                        candidate.displayName,
                        action
                    )
                }
            }
            busy = false
            result.onSuccess { reload() }
                .onFailure {
                    reportFailure(t("sandbox.files.import_failed"), it)
                }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val importArea = area
            val importPath = relativePath
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        SandboxFileRepository.inspectImport(
                            context,
                            app.packageName,
                            importArea,
                            importPath,
                            uri
                        )
                    }
                }
                busy = false
                result.onSuccess { candidate ->
                    val pending = PendingSandboxImport(
                        source = uri,
                        area = importArea,
                        directoryPath = importPath,
                        displayName = candidate.displayName
                    )
                    if (!candidate.targetExists) {
                        importCandidate(pending, SandboxImportConflictAction.REPLACE)
                    } else {
                        val policy = importConflictPolicy
                        if (policy == null) {
                            pendingImportConflict = pending
                        } else {
                            importCandidate(pending, policy)
                        }
                    }
                }.onFailure {
                    reportFailure(t("sandbox.files.import_failed"), it)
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
                        SandboxFileRepository.exportEntriesToUri(
                            context,
                            app.packageName,
                            area,
                            target,
                            uri
                        )
                    }
                }
                busy = false
                result.onSuccess {
                    clearSelection()
                }.onFailure {
                    reportFailure(t("sandbox.files.export_failed"), it)
                }
            }
        }
    }

    fun createEntry(isDirectory: Boolean) {
        if (newEntryName.isBlank()) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SandboxFileRepository.createEntry(
                        app.packageName,
                        area,
                        relativePath,
                        newEntryName,
                        isDirectory
                    )
                }
            }
            busy = false
            result.onSuccess {
                showCreateDialog = false
                newEntryName = ""
                reload()
            }.onFailure {
                reportFailure(t("sandbox.files.create_failed"), it)
            }
        }
    }

    fun renameEntry() {
        val entry = pendingRename ?: return
        val newName = renameName.trim()
        if (newName.isBlank()) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SandboxFileRepository.rename(
                        app.packageName,
                        area,
                        entry,
                        newName
                    )
                }
            }
            busy = false
            result.onSuccess {
                pendingRename = null
                renameName = ""
                reload()
            }.onFailure {
                reportFailure(t("sandbox.files.rename_failed"), it)
            }
        }
    }

    fun showProperties(entry: SandboxFileEntry) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SandboxFileRepository.getProperties(app.packageName, area, entry)
                }
            }
            busy = false
            result.onSuccess { pendingProperties = it }
                .onFailure {
                    reportFailure(t("sandbox.files.properties_failed"), it)
                }
        }
    }

    fun shareEntries(entries: List<SandboxFileEntry>) {
        if (entries.isEmpty() || entries.any { it.isDirectory }) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SandboxFileRepository.prepareShareFiles(
                        context,
                        app.packageName,
                        area,
                        entries
                    )
                }
            }
            busy = false
            result.onSuccess { files ->
                runCatching {
                    shareFiles(context, files, t("sandbox.files.share"))
                    clearSelection()
                }.onFailure {
                    reportFailure(t("sandbox.files.share_failed"), it)
                }
            }.onFailure {
                reportFailure(t("sandbox.files.share_failed"), it)
            }
        }
    }

    LaunchedEffect(app.packageName, area, relativePath) {
        reload()
    }

    if (showAddDialog) {
        AddFileDialog(
            onNew = {
                showAddDialog = false
                showCreateDialog = true
            },
            onImport = {
                showAddDialog = false
                importLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showCreateDialog) {
        CreateEntryDialog(
            name = newEntryName,
            onNameChange = { newEntryName = it },
            onFile = { createEntry(isDirectory = false) },
            onDirectory = { createEntry(isDirectory = true) },
            onDismiss = {
                showCreateDialog = false
                newEntryName = ""
            }
        )
    }

    pendingAction?.let { entry ->
        val actionEntries = if (selection.active &&
            entry.relativePath in selection.selected
        ) {
            entries.filter { it.relativePath in selection.selected }
        } else {
            listOf(entry)
        }
        val primary = actionEntries.first()
        val heading = if (actionEntries.size > 1) {
            String.format(
                Locale.getDefault(),
                t("sandbox.files.multi_item_name"),
                primary.name,
                actionEntries.size - 1
            )
        } else {
            primary.name
        }
        val singleEditable = actionEntries.size == 1 && !selection.active
        PcpActionDialog(
            title = heading,
            onDismiss = { pendingAction = null },
            actions = listOf(
                PcpDialogAction(t("sandbox.files.copy"), PcpActionIcon.COPY, column = 0) {
                    pendingAction = null
                    transferRequest = FileTransferRequest(
                        entries = actionEntries,
                        batchMode = selection.active,
                        sourceArea = area,
                        sourcePath = relativePath,
                        mode = FileTransferMode.COPY
                    )
                    transferVisible = true
                },
                PcpDialogAction(
                    t("sandbox.files.delete"),
                    PcpActionIcon.DELETE,
                    column = 0,
                    destructive = true
                ) {
                    pendingAction = null
                    deleteBatchMode = selection.active
                    pendingDelete = actionEntries
                },
                PcpDialogAction(
                    t("sandbox.files.properties"),
                    PcpActionIcon.PROPERTIES,
                    column = 0,
                    enabled = singleEditable
                ) {
                    if (actionEntries.size == 1 && !selection.active) {
                        pendingAction = null
                        showProperties(actionEntries.first())
                    }
                },
                PcpDialogAction(t("sandbox.files.export"), PcpActionIcon.EXPORT, column = 0) {
                    pendingAction = null
                    pendingExport = actionEntries
                    exportLauncher.launch(
                        if (actionEntries.size > 1) {
                            "PCP-export.zip"
                        } else {
                            val target = actionEntries.first()
                            if (target.isDirectory) "${target.name}.zip" else target.name
                        }
                    )
                },
                PcpDialogAction(t("sandbox.files.move"), PcpActionIcon.MOVE, column = 1) {
                    pendingAction = null
                    transferRequest = FileTransferRequest(
                        entries = actionEntries,
                        batchMode = selection.active,
                        sourceArea = area,
                        sourcePath = relativePath,
                        mode = FileTransferMode.MOVE
                    )
                    transferVisible = true
                },
                PcpDialogAction(
                    t("sandbox.files.rename"),
                    PcpActionIcon.RENAME,
                    column = 1,
                    enabled = singleEditable
                ) {
                    if (actionEntries.size == 1 && !selection.active) {
                        pendingAction = null
                        pendingRename = actionEntries.first()
                        renameName = actionEntries.first().name
                    }
                },
                PcpDialogAction(
                    t("sandbox.files.share"),
                    PcpActionIcon.SHARE,
                    column = 1,
                    enabled = actionEntries.all { !it.isDirectory }
                ) {
                    pendingAction = null
                    shareEntries(actionEntries)
                }
            )
        )
    }

    pendingRename?.let {
        PcpRenameDialog(
            title = t("sandbox.files.rename"),
            name = renameName,
            hint = t("sandbox.files.name"),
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
            title = t("sandbox.files.properties"),
            closeLabel = t("sandbox.files.close"),
            onDismiss = { pendingProperties = null },
            items = listOf(
                PcpPropertyItem(t("sandbox.files.name"), properties.name),
                PcpPropertyItem(
                    t("sandbox.files.type"),
                    t(
                        if (properties.isDirectory) "sandbox.files.folder"
                        else "sandbox.files.file"
                    )
                ),
                PcpPropertyItem(
                    t("sandbox.files.size"),
                    if (properties.isDirectory) "—" else formatFileSize(properties.size)
                ),
                PcpPropertyItem(t("sandbox.files.modified"), modifiedTime),
                PcpPropertyItem(t("sandbox.files.permissions"), properties.permissions, monospace = true),
                PcpPropertyItem(t("sandbox.files.owner"), properties.owner),
                PcpPropertyItem(t("sandbox.files.group"), properties.group)
            )
        )
    }

    pendingImportConflict?.let { candidate ->
        FileConflictDialog(
            fileName = candidate.displayName,
            onDismiss = { pendingImportConflict = null },
            onConfirm = { action, applyToFollowing ->
                pendingImportConflict = null
                importConflictPolicy = if (applyToFollowing) action else null
                importCandidate(candidate, action)
            }
        )
    }

    pendingDelete?.let { files ->
        DeleteEntryDialog(
            entries = files,
            batchMode = deleteBatchMode,
            onConfirm = {
                pendingDelete = null
                deleteBatchMode = false
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            files.forEach {
                                SandboxFileRepository.delete(app.packageName, area, it)
                            }
                        }
                    }
                    busy = false
                    result.onSuccess {
                        clearSelection()
                        reload()
                    }.onFailure {
                        clearSelection()
                        reload()
                        reportFailure(t("sandbox.files.delete_failed"), it)
                    }
                }
            },
            onDismiss = {
                pendingDelete = null
                deleteBatchMode = false
            }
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
                labels = SandboxFileArea.entries.map { t(it.titleKey) },
                selectedIndex = area.ordinal,
                onSelect = { switchArea(SandboxFileArea.entries[it]) }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Text(
                    text = displayPath(area, relativePath),
                    modifier = Modifier.padding(
                        start = 26.dp,
                        end = 26.dp,
                        top = 8.dp,
                        bottom = 6.dp
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis
                )

                if (busy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 26.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(t("sandbox.files.working"))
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
                        if (relativePath.isNotBlank()) {
                            item(key = "parent-directory") {
                                SandboxParentRow(
                                    enabled = !selection.active,
                                    onClick = ::navigateUp
                                )
                            }
                        }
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
                            entries.isEmpty() -> item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = t("sandbox.files.empty"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            else -> items(entries, key = { it.relativePath }) { entry ->
                                PcpSelectableFileRow(
                                    itemKey = entry.relativePath,
                                    bookmarked = entry.relativePath in bookmarkedPaths,
                                    selected = entry.relativePath in selection.selected,
                                    selectionMode = selection.active,
                                    onOpen = { handleEntryClick(entry) },
                                    onLongPress = if (!selection.active ||
                                        entry.relativePath in selection.selected
                                    ) {
                                        { pendingAction = entry }
                                    } else {
                                        null
                                    },
                                    onSelect = { selectBySwipe(entry) },
                                    onBookmark = { toggleBookmark(entry) }
                                ) {
                                    FileEntryIcon(entry = entry, apkIcon = app.icon)
                                    Spacer(Modifier.width(12.dp))
                                    PcpFileRowContent(
                                        name = entry.name,
                                        lastModified = entry.lastModified,
                                        size = if (entry.isDirectory) null else entry.size,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }
        }

        if (!selection.active) {
            FileToolBar(
                canGoBack = backHistory.isNotEmpty(),
                canGoForward = forwardHistory.isNotEmpty(),
                canGoUp = relativePath.isNotBlank(),
                enabled = !busy && directoryReady(),
                onBack = ::navigateBack,
                onForward = ::navigateForward,
                onAdd = { showAddDialog = true },
                onUp = ::navigateUp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            )
        } else {
            PcpSelectionToolBar(
                enabled = !busy,
                onSelectAll = {
                    selection = selection.selectAll(entries.map { it.relativePath })
                },
                onClear = ::clearSelection,
                onInvert = {
                    selection = selection.invert(entries.map { it.relativePath })
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            )
        }
    }

    if (transferRequest != null) {
        Dialog(
            onDismissRequest = {
                closeTransfer()
                reload()
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = transferVisible,
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(200)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.32f))
                            .clickable(
                                interactionSource = remember {
                                    androidx.compose.foundation.interaction.MutableInteractionSource()
                                },
                                indication = null
                            ) {
                                closeTransfer()
                                reload()
                            }
                    )
                }

                AnimatedVisibility(
                    visible = transferVisible,
                    enter = slideInVertically(
                        animationSpec = tween(
                            durationMillis = 300,
                            delayMillis = 80,
                            easing = FastOutSlowInEasing
                        ),
                        initialOffsetY = { it }
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        targetOffsetY = { it }
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                ) {
                    transferRequest?.let { request ->
                        FileTransferSheet(
                            app = app,
                            request = request,
                            active = transferVisible,
                            bookmarksFor = ::bookmarksFor,
                            onClose = {
                                closeTransfer()
                                reload()
                            },
                            onToast = onToast,
                            onCompleted = { mode, _, _, transferredCount ->
                                closeTransfer()
                                clearSelection()
                                reload()
                                if (transferredCount > 0) {
                                    onToast(
                                        t(
                                            if (mode == FileTransferMode.COPY) {
                                                "sandbox.files.copied"
                                            } else {
                                                "sandbox.files.moved"
                                            }
                                        ),
                                        false
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileTransferSheet(
    app: SandboxApp,
    request: FileTransferRequest,
    active: Boolean,
    bookmarksFor: (SandboxFileArea, String) -> Set<String>,
    onClose: () -> Unit,
    onToast: (String, Boolean) -> Unit,
    onCompleted: (
        FileTransferMode,
        SandboxFileArea,
        String,
        Int
    ) -> Unit
) {
    val scope = rememberCoroutineScope()
    var targetArea by remember(request) { mutableStateOf(request.sourceArea) }
    var targetPath by remember(request) { mutableStateOf(request.sourcePath) }
    var targetEntries by remember(request) {
        mutableStateOf(emptyList<SandboxFileEntry>())
    }
    var targetBookmarks by remember(request) { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember(request) { mutableStateOf(true) }
    var busy by remember(request) { mutableStateOf(false) }
    var newFolderOpen by remember(request) { mutableStateOf(false) }
    var newFolderName by remember(request) { mutableStateOf("") }
    var conflictOpen by remember(request) { mutableStateOf(false) }
    var conflictIndex by remember(request) { mutableStateOf<Int?>(null) }
    var conflictPolicy by remember(request) {
        mutableStateOf<SandboxImportConflictAction?>(null)
    }
    var completedTransfers by remember(request) { mutableStateOf(0) }
    var nextTransferIndex by remember(request) { mutableStateOf(0) }
    val targetGate = remember(request) { LatestRequestGate<FileListRequest>() }
    var targetJob by remember(request) { mutableStateOf<Job?>(null) }
    var loadedIdentity by remember(request) { mutableStateOf<FileListRequest?>(null) }
    DisposableEffect(request) {
        onDispose {
            targetGate.invalidate()
            targetJob?.cancel()
        }
    }
    fun currentKey(): FileListRequest = FileListRequest(app.packageName, targetArea, targetPath)

    fun isLatest(token: Long, key: FileListRequest): Boolean =
        active && key == currentKey() && targetGate.isCurrent(token, key)

    fun targetReady(): Boolean {
        val jobActive = targetJob?.isActive == true
        return active && loadedIdentity == currentKey() && !loading && !jobActive
    }

    // 关闭动画一开始就同步使旧列表失效，不能等到 DisposableEffect。
    if (!active) {
        targetGate.invalidate()
        targetJob?.cancel()
        loadedIdentity = null
        loading = true
    }

    fun changeTarget(nextArea: SandboxFileArea, nextPath: String) {
        if (nextArea == targetArea && nextPath == targetPath) return
        targetGate.invalidate()
        targetJob?.cancel()
        loadedIdentity = null
        targetEntries = emptyList()
        targetBookmarks = emptySet()
        loading = true
        busy = false
        conflictOpen = false
        conflictIndex = null
        targetArea = nextArea
        targetPath = nextPath
    }

    fun loadTarget() {
        val key = FileListRequest(app.packageName, targetArea, targetPath)
        val token = targetGate.begin(key)
        targetJob?.cancel()
        loadedIdentity = null
        loading = true
        targetJob = scope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    SandboxFileRepository.list(key.packageName, key.area, key.path)
                }
                if (!isLatest(token, key)) return@launch
                val marked = bookmarksFor(key.area, key.path)
                targetEntries = files.sortedWith(
                    compareByDescending<SandboxFileEntry> { it.relativePath in marked }
                        .thenByDescending { it.isDirectory }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                )
                targetBookmarks = marked
                loadedIdentity = key
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (!isLatest(token, key)) return@launch
                targetEntries = emptyList()
                targetBookmarks = emptySet()
                onToast(
                    t("sandbox.files.read_failed") + ": " +
                        (error.message ?: error.javaClass.simpleName),
                    true
                )
            } finally {
                if (isLatest(token, key)) loading = false
            }
        }
    }

    LaunchedEffect(targetArea, targetPath) {
        loadTarget()
    }

    val sourceParent = parentPath(request.entry.relativePath)
    val targetInsideSource = request.entries.any { entry ->
        entry.isDirectory &&
            targetArea == request.sourceArea &&
            (
                targetPath == entry.relativePath ||
                    targetPath.startsWith(entry.relativePath + "/")
                )
    }
    val sameDirectory = targetArea == request.sourceArea &&
        targetPath == sourceParent
    val canConfirm = !busy && targetReady() && !sameDirectory && !targetInsideSource

    fun createFolder() {
        val name = newFolderName.trim()
        if (name.isBlank() || busy || !targetReady()) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SandboxFileRepository.createEntry(
                        app.packageName,
                        targetArea,
                        targetPath,
                        name,
                        isDirectory = true
                    )
                }
            }
            busy = false
            result.onSuccess {
                newFolderOpen = false
                newFolderName = ""
                loadTarget()
            }.onFailure {
                onToast(
                    t("sandbox.files.create_failed") + ": " +
                        (it.message ?: it.javaClass.simpleName),
                    true
                )
            }
        }
    }

    fun performTransfer(
        startIndex: Int = 0,
        firstAction: SandboxImportConflictAction? = null
    ) {
        if (!canConfirm) return
        busy = true
        scope.launch {
            for (index in startIndex until request.entries.size) {
                val entry = request.entries[index]
                val action = if (index == startIndex) firstAction else conflictPolicy
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        if (request.mode == FileTransferMode.COPY) {
                            SandboxFileRepository.copy(
                                app.packageName,
                                request.sourceArea,
                                entry,
                                targetArea,
                                targetPath,
                                action
                            )
                        } else {
                            SandboxFileRepository.move(
                                app.packageName,
                                request.sourceArea,
                                entry,
                                targetArea,
                                targetPath,
                                action
                            )
                        }
                    }
                }
                val error = result.exceptionOrNull()
                if (error != null) {
                    if (error.message == "file_exists" && action == null) {
                        conflictIndex = index
                        nextTransferIndex = index
                        conflictOpen = true
                        busy = false
                        return@launch
                    }
                    busy = false
                    onToast(
                        t(
                            if (request.mode == FileTransferMode.COPY) {
                                "sandbox.files.copy_failed"
                            } else {
                                "sandbox.files.move_failed"
                            }
                        ) + ": " + (error.message ?: error.javaClass.simpleName),
                        true
                    )
                    return@launch
                }
                if (result.getOrNull() != null) {
                    completedTransfers++
                }
                nextTransferIndex = index + 1
            }
            busy = false
            conflictIndex = null
            conflictPolicy = null
            nextTransferIndex = 0
            onCompleted(
                request.mode,
                targetArea,
                targetPath,
                completedTransfers
            )
            completedTransfers = 0
        }
    }

    fun confirmTransfer() {
        if (!canConfirm) return
        if (conflictIndex != null) {
            conflictOpen = true
        } else {
            performTransfer(nextTransferIndex)
        }
    }

    if (conflictOpen) {
        val index = conflictIndex ?: 0
        FileConflictDialog(
            fileName = request.entries[index].name,
            showApplyToFollowing = request.entries.size > 1,
            replaceLabel = t(
                if (request.mode == FileTransferMode.COPY) {
                    "sandbox.files.conflict_copy_replace"
                } else {
                    "sandbox.files.conflict_replace"
                }
            ),
            keepBothLabel = t(
                if (request.mode == FileTransferMode.COPY) {
                    "sandbox.files.conflict_copy_keep_both"
                } else {
                    "sandbox.files.conflict_keep_both"
                }
            ),
            onDismiss = { conflictOpen = false },
            onConfirm = { action, applyToFollowing ->
                conflictOpen = false
                if (applyToFollowing) conflictPolicy = action
                performTransfer(index, action)
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.semantics {
                        contentDescription = t("common.cancel")
                    }
                ) {
                    TransferCloseIcon()
                }
                Text(
                    text = if (request.batchMode) {
                        String.format(
                            Locale.getDefault(),
                            t(
                                if (request.mode == FileTransferMode.COPY) {
                                    "sandbox.files.copy_items_to"
                                } else {
                                    "sandbox.files.move_items_to"
                                }
                            ),
                            request.entries.size
                        )
                    } else {
                        t(
                            if (request.mode == FileTransferMode.COPY) {
                                "sandbox.files.copy_to"
                            } else {
                                "sandbox.files.move_to"
                            }
                        )
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = { newFolderOpen = true },
                    enabled = !busy && targetReady(),
                    modifier = Modifier.semantics {
                        contentDescription = t("sandbox.files.new_folder")
                    }
                ) {
                    FolderPlusIcon()
                }
                IconButton(
                    onClick = ::confirmTransfer,
                    enabled = canConfirm,
                    modifier = Modifier.semantics {
                        contentDescription = t("common.confirm")
                    }
                ) {
                    TransferConfirmIcon(enabled = canConfirm)
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileEntryIcon(entry = request.entry, apkIcon = app.icon)
                Spacer(Modifier.width(12.dp))
                PcpFileRowContent(name = request.entry.name, lastModified = request.entry.lastModified, size = if (request.entry.isDirectory) null else request.entry.size, modifier = Modifier.weight(1f))
            }

            PcpCategoryTabs(
                labels = SandboxFileArea.entries.map { t(it.titleKey) },
                selectedIndex = targetArea.ordinal,
                onSelect = { index ->
                    val nextArea = SandboxFileArea.entries[index]
                    if (nextArea != targetArea) changeTarget(nextArea, "")
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = displayPath(targetArea, targetPath),
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis
                )
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    if (targetPath.isNotBlank()) {
                        item(key = "transfer-parent-directory") {
                            SandboxParentRow(
                                enabled = true,
                                onClick = { changeTarget(targetArea, parentPath(targetPath)) }
                            )
                        }
                    }
                    if (targetEntries.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = t("sandbox.files.empty"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(targetEntries, key = { it.relativePath }) { entry ->
                            FileTransferBrowserRow(
                                entry = entry,
                                apkIcon = app.icon,
                                bookmarked = entry.relativePath in targetBookmarks,
                                onOpen = {
                                    if (entry.isDirectory) {
                                        changeTarget(
                                            targetArea,
                                            childPath(targetPath, entry.name)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (newFolderOpen) {
        CreateTransferFolderDialog(
            name = newFolderName,
            onNameChange = { newFolderName = it },
            onCancel = {
                newFolderOpen = false
                newFolderName = ""
            },
            onConfirm = ::createFolder
        )
    }
}

@Composable
private fun FileTransferBrowserRow(
    entry: SandboxFileEntry,
    apkIcon: Bitmap?,
    bookmarked: Boolean,
    onOpen: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .clickable(enabled = entry.isDirectory, onClick = onOpen)
                .padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileEntryIcon(entry = entry, apkIcon = apkIcon)
            Spacer(Modifier.width(12.dp))
            PcpFileRowContent(name = entry.name, lastModified = entry.lastModified, size = if (entry.isDirectory) null else entry.size, modifier = Modifier.weight(1f))
        }
        if (bookmarked) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(PcpColors.Bookmark.copy(alpha = 0.24f))
            )
        }
    }
}

@Composable
private fun CreateTransferFolderDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = t("sandbox.files.new_folder"),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                PcpTextField(
                    value = name,
                    onValueChange = onNameChange,
                    hint = t("sandbox.files.name_placeholder"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onCancel) {
                        Text(t("common.cancel"), color = PcpColors.Core1)
                    }
                    TextButton(
                        onClick = onConfirm,
                        enabled = name.isNotBlank()
                    ) {
                        Text(t("common.confirm"), color = PcpColors.Core1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferCloseIcon() {
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val stroke = 2.dp.toPx()
        drawLine(
            color,
            Offset(size.width * 0.28f, size.height * 0.28f),
            Offset(size.width * 0.72f, size.height * 0.72f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            Offset(size.width * 0.72f, size.height * 0.28f),
            Offset(size.width * 0.28f, size.height * 0.72f),
            stroke,
            StrokeCap.Round
        )
    }
}

@Composable
private fun FolderPlusIcon() {
    val color = MaterialTheme.colorScheme.onSurface
    val background = MaterialTheme.colorScheme.surface
    Canvas(Modifier.size(24.dp)) {
        val stroke = 1.8.dp.toPx()
        val folder = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.28f)
            lineTo(size.width * 0.42f, size.height * 0.28f)
            lineTo(size.width * 0.52f, size.height * 0.4f)
            lineTo(size.width * 0.84f, size.height * 0.4f)
            lineTo(size.width * 0.84f, size.height * 0.78f)
            lineTo(size.width * 0.12f, size.height * 0.78f)
            close()
        }
        drawPath(folder, color, style = Stroke(stroke))
        drawCircle(
            color = color,
            radius = size.width * 0.18f,
            center = Offset(size.width * 0.76f, size.height * 0.74f)
        )
        drawLine(
            background,
            Offset(size.width * 0.67f, size.height * 0.74f),
            Offset(size.width * 0.85f, size.height * 0.74f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            background,
            Offset(size.width * 0.76f, size.height * 0.65f),
            Offset(size.width * 0.76f, size.height * 0.83f),
            stroke,
            StrokeCap.Round
        )
    }
}

@Composable
private fun TransferConfirmIcon(enabled: Boolean) {
    val color = MaterialTheme.colorScheme.primary.copy(
        alpha = if (enabled) 1f else 0.35f
    )
    Canvas(Modifier.size(24.dp)) {
        val stroke = 2.2.dp.toPx()
        drawLine(
            color,
            Offset(size.width * 0.2f, size.height * 0.52f),
            Offset(size.width * 0.42f, size.height * 0.74f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            Offset(size.width * 0.42f, size.height * 0.74f),
            Offset(size.width * 0.82f, size.height * 0.28f),
            stroke,
            StrokeCap.Round
        )
    }
}

@Composable
private fun FileConflictDialog(
    fileName: String,
    showApplyToFollowing: Boolean = true,
    replaceLabel: String = t("sandbox.files.conflict_replace"),
    keepBothLabel: String = t("sandbox.files.conflict_keep_both"),
    onDismiss: () -> Unit,
    onConfirm: (SandboxImportConflictAction, Boolean) -> Unit
) {
    var selected by remember(fileName) {
        mutableStateOf(SandboxImportConflictAction.REPLACE)
    }
    var applyToFollowing by remember(fileName) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = t("sandbox.files.conflict_title"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()
                Text(
                    text = fileName,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ConflictChoice(
                    text = replaceLabel,
                    selected = selected == SandboxImportConflictAction.REPLACE,
                    onClick = { selected = SandboxImportConflictAction.REPLACE }
                )
                ConflictChoice(
                    text = t("sandbox.files.conflict_skip"),
                    selected = selected == SandboxImportConflictAction.SKIP,
                    onClick = { selected = SandboxImportConflictAction.SKIP }
                )
                ConflictChoice(
                    text = keepBothLabel,
                    selected = selected == SandboxImportConflictAction.KEEP_BOTH,
                    onClick = { selected = SandboxImportConflictAction.KEEP_BOTH }
                )
                if (showApplyToFollowing) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyToFollowing = !applyToFollowing }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = applyToFollowing,
                            onCheckedChange = { applyToFollowing = it }
                        )
                        Text(
                            text = t("sandbox.files.conflict_apply_to_following"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(t("common.cancel"), color = PcpColors.Core1)
                    }
                    TextButton(onClick = { onConfirm(selected, applyToFollowing) }) {
                        Text(t("common.confirm"), color = PcpColors.Core1)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteEntryDialog(
    entries: List<SandboxFileEntry>,
    batchMode: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = if (batchMode) {
        String.format(
            Locale.getDefault(),
            t("sandbox.files.delete_many_title"),
            entries.size
        )
    } else {
        t("sandbox.files.delete_title")
    }
    val displayName = entries.first().name
    val remainingLabel = if (entries.size > 1) {
        String.format(
            Locale.getDefault(),
            t("sandbox.files.and_other_items"),
            entries.size - 1
        )
    } else null
    PcpBatchDeleteDialog(
        title = title,
        displayName = displayName,
        remainingLabel = remainingLabel,
        warning = t("sandbox.files.delete_warning"),
        confirmLabel = t("sandbox.files.delete"),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
private fun ConflictChoice(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun AddFileDialog(
    onNew: () -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = t("sandbox.files.add_title"),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()
                TextButton(
                    onClick = onNew,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    Text(t("sandbox.files.new"))
                }
                TextButton(
                    onClick = onImport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    Text(t("sandbox.files.import_here"))
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = t("common.cancel"),
                            color = PcpColors.Core1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateEntryDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onFile: () -> Unit,
    onDirectory: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = t("sandbox.files.new_title"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    PcpTextField(
                        value = name,
                        onValueChange = onNameChange,
                        hint = t("sandbox.files.name"),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onFile) {
                            Text(t("sandbox.files.file"))
                        }
                        TextButton(onClick = onDirectory) {
                            Text(t("sandbox.files.folder"))
                        }
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = t("common.cancel"),
                            color = PcpColors.Core1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileToolBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    canGoUp: Boolean,
    enabled: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onAdd: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = PcpColors.Primary4,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileToolButton(
                icon = FileToolIcon.BACK,
                description = t("sandbox.files.undo_directory"),
                enabled = enabled && canGoBack,
                onClick = onBack
            )
            FileToolButton(
                icon = FileToolIcon.FORWARD,
                description = t("sandbox.files.redo_directory"),
                enabled = enabled && canGoForward,
                onClick = onForward
            )
            FileToolButton(
                icon = FileToolIcon.ADD,
                description = t("sandbox.files.add"),
                enabled = enabled,
                onClick = onAdd
            )
            FileToolButton(
                icon = FileToolIcon.UP,
                description = t("sandbox.files.parent"),
                enabled = enabled && canGoUp,
                onClick = onUp
            )
        }
    }
}

@Composable
private fun RowScope.FileToolButton(
    icon: FileToolIcon,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics { contentDescription = description }
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = 2.dp.toPx()
            val start = 0.28f
            val end = 0.72f
            val mid = 0.5f
            when (icon) {
                FileToolIcon.BACK, FileToolIcon.FORWARD -> {
                    val direction = if (icon == FileToolIcon.BACK) 1f else -1f
                    val tipX = if (icon == FileToolIcon.BACK) start else end
                    val tailX = if (icon == FileToolIcon.BACK) end else start
                    drawLine(
                        color = color,
                        start = Offset(size.width * tipX, size.height * mid),
                        end = Offset(size.width * tailX, size.height * mid),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(size.width * tipX, size.height * mid),
                        end = Offset(
                            size.width * (tipX + 0.2f * direction),
                            size.height * 0.3f
                        ),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(size.width * tipX, size.height * mid),
                        end = Offset(
                            size.width * (tipX + 0.2f * direction),
                            size.height * 0.7f
                        ),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                FileToolIcon.ADD -> {
                    drawLine(
                        color = color,
                        start = Offset(size.width * 0.25f, size.height * mid),
                        end = Offset(size.width * 0.75f, size.height * mid),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(size.width * mid, size.height * 0.25f),
                        end = Offset(size.width * mid, size.height * 0.75f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                FileToolIcon.UP -> {
                    drawLine(
                        color = color,
                        start = Offset(size.width * mid, size.height * 0.72f),
                        end = Offset(size.width * mid, size.height * 0.28f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(size.width * mid, size.height * 0.28f),
                        end = Offset(size.width * 0.3f, size.height * 0.48f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = Offset(size.width * mid, size.height * 0.28f),
                        end = Offset(size.width * 0.7f, size.height * 0.48f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun SandboxParentRow(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PcpFileIcon(kind = PcpFileKind.FOLDER)
        Spacer(Modifier.width(12.dp))
        Text(
            text = "..",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun FileEntryIcon(entry: SandboxFileEntry, apkIcon: Bitmap?) {
    val kind = entry.kind()
    if (kind == PcpFileKind.APK && apkIcon != null) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            Image(
                bitmap = apkIcon.asImageBitmap(),
                contentDescription = entry.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        return
    }
    PcpFileIcon(kind)
}

private data class PendingSandboxImport(
    val source: Uri,
    val area: SandboxFileArea,
    val directoryPath: String,
    val displayName: String
)

private enum class FileTransferMode {
    COPY,
    MOVE
}

private data class FileTransferRequest(
    val entries: List<SandboxFileEntry>,
    val batchMode: Boolean,
    val sourceArea: SandboxFileArea,
    val sourcePath: String,
    val mode: FileTransferMode
) {
    val entry: SandboxFileEntry
        get() = entries.first()
}

private data class FileListRequest(
    val packageName: String,
    val area: SandboxFileArea,
    val path: String
)

private fun SandboxFileEntry.kind(): PcpFileKind =
    pcpFileKind(name = name, isDirectory = isDirectory, isEditableText = isEditableText)

private enum class FileToolIcon {
    BACK,
    FORWARD,
    ADD,
    UP
}

private fun parentPath(path: String): String =
    if ('/' !in path) "" else path.substringBeforeLast('/')

private fun childPath(parent: String, child: String): String =
    if (parent.isBlank()) child else "$parent/$child"

private fun displayPath(area: SandboxFileArea, relativePath: String): String {
    val base = when (area) {
        SandboxFileArea.APK -> "/data/app/"
        SandboxFileArea.DATA -> "/data/user/0/"
        SandboxFileArea.EXTERNAL -> "/storage/emulated/0/"
    }
    return if (relativePath.isBlank()) {
        base
    } else {
        base + relativePath.trimEnd('/') + "/"
    }
}
