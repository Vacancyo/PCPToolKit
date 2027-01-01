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
 * @file RTONPage.kt
 * @brief RTON 转换与热更新 JSON 转换界面。
 *
 * 该代码文件实现输入来源、输出目录、进度和结果统计等转换交互界面，RTON 与热更新 JSON 共用。
 */
package com.pcptoolkit.app.feature.rton

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpFileIcon
import com.pcptoolkit.app.ui.PcpFileKind
import com.pcptoolkit.app.ui.pcpFileKind

private val SUCCESS_COLOR = Color(0xFF177245)
private val ACCENT_COLOR = com.pcptoolkit.app.ui.PcpColors.CORE_1

/** 单个文件行的高度与其间的间隙。 */
private val FILE_ROW_HEIGHT = 62.dp
private val FILE_ROW_GAP = 6.dp

/**
 * @brief 判断扩展名是否属于按文本展示的文件。
 * @param name 文件名。
 * @return 文本类文件返回 true。
 */
private fun isTextLike(name: String): Boolean {
    val extension = name.substringAfterLast('.', "").lowercase()
    return extension == "json" || extension == "txt" || extension == "rton" ||
        extension == "md" || extension == "xml"
}

/**
 * @brief 把转换阶段映射为翻译键。
 * @param stage 转换阶段。
 * @return 对应的翻译键。
 */
private fun stageKey(stage: Stage): String = when (stage) {
    Stage.IDLE -> "rton.waiting"
    Stage.COPYING -> "app.copying"
    Stage.CONVERTING -> "app.running"
    Stage.EXPORTING -> "app.exporting"
    Stage.DONE -> "app.done"
    Stage.CANCELLED -> "app.cancelled"
}

/**
 * @brief 显示转换主页面。
 * @param vm 转换状态管理对象。
 */
@Composable
internal fun RTONPage(vm: ConvertViewModel) {
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.useFiles()
            vm.addFiles(listOf(uri))
        }
    }
    val pickInputDirectory =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) vm.selectInputDirectory(uri)
        }
    val pickOutputDirectory =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) vm.outTree = uri
        }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SourceSelector(vm)
                when (vm.inputSource) {
                    InputSource.FILES -> FileInput(vm) {
                        pickFile.launch(arrayOf("*/*"))
                    }
                    InputSource.DIRECTORY -> DirectoryInput(vm) {
                        pickInputDirectory.launch(null)
                    }
                }
                OutputFolderRow(
                    label = t("app.folder_label"),
                    value = vm.folderLabel().ifEmpty { t("app.folder_none") },
                    enabled = !vm.running,
                    onClick = { pickOutputDirectory.launch(null) }
                )
            }
        }

        item {
            if (vm.running) {
                OutlinedButton(
                    onClick = { vm.cancel() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(t("app.cancel"), fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = { vm.start() },
                    enabled = !vm.scanning && vm.hasInput() && vm.outTree != null,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(t("app.start"), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            StageSummary(
                stage = vm.stage,
                done = vm.done,
                total = vm.total,
                failed = vm.failed,
                message = vm.firstFailureMessage,
                running = vm.running
            )
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

/**
 * @brief 显示输入来源选择控件。
 * @param vm 转换状态管理对象。
 */
@Composable
private fun SourceSelector(vm: ConvertViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SourceTab(
            text = t("rton.source_files"),
            selected = vm.inputSource == InputSource.FILES,
            enabled = !vm.running,
            modifier = Modifier.weight(1f),
            onClick = vm::useFiles
        )
        SourceTab(
            text = t("rton.source_directory"),
            selected = vm.inputSource == InputSource.DIRECTORY,
            enabled = !vm.running,
            modifier = Modifier.weight(1f),
            onClick = vm::useDirectory
        )
    }
}

/**
 * @brief 显示单个输入来源标签。
 * @param text 标签文本。
 * @param selected 是否选中。
 * @param enabled 是否可点击。
 * @param modifier 布局修饰符。
 * @param onClick 点击回调。
 */
@Composable
private fun SourceTab(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (selected) ACCENT_COLOR.copy(alpha = 0.14f) else Color.Transparent
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        color = if (selected) ACCENT_COLOR
        else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        textAlign = TextAlign.Center
    )
}

/**
 * @brief 显示输入块。空状态与已填入状态共用同一个框，两者都参与测量，只有当前状态可见可点。
 *
 * 未显示的一侧用透明度隐藏但保留在布局里，所以块的高度取两侧的较大值，添加前后不会跳动。
 * 两个状态按当前状态决定先后顺序，活动的一侧始终在顶层，不会被隐藏层的滚动区拦截点击。
 *
 * @param empty 是否处于空状态。
 * @param enabled 控件是否可用。
 * @param emptyTitle 空状态标题。
 * @param emptyDesc 空状态说明。
 * @param emptyAction 空状态按钮文本。
 * @param onPick 空状态按钮回调。
 * @param centerContent 主体内容是否垂直居中（目录模式使用）。
 * @param filled 已填入状态的主体内容。
 * @param footer 已填入状态的底部操作行。
 */
@Composable
private fun InputBlock(
    empty: Boolean,
    enabled: Boolean,
    emptyTitle: String,
    emptyDesc: String,
    emptyAction: String,
    onPick: () -> Unit,
    centerContent: Boolean = false,
    filled: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clip(shape)
    ) {
        if (empty) {
            InputBlockFilled(
                active = false,
                modifier = Modifier.matchParentSize(),
                centerContent = centerContent,
                filled = filled,
                footer = footer
            )
            InputBlockEmpty(
                active = true,
                enabled = enabled,
                title = emptyTitle,
                description = emptyDesc,
                action = emptyAction,
                onPick = onPick
            )
        } else {
            InputBlockEmpty(
                active = false,
                enabled = enabled,
                title = emptyTitle,
                description = emptyDesc,
                action = emptyAction,
                onPick = onPick
            )
            InputBlockFilled(
                active = true,
                modifier = Modifier.matchParentSize(),
                centerContent = centerContent,
                filled = filled,
                footer = footer
            )
        }
    }
}

/**
 * @brief 显示输入块的空状态内容，未激活时只作尺寸占位。
 * @param active 是否为当前显示的一侧。
 * @param enabled 按钮是否可点。
 * @param title 标题。
 * @param description 说明。
 * @param action 按钮文本。
 * @param onPick 按钮回调。
 */
@Composable
private fun InputBlockEmpty(
    active: Boolean,
    enabled: Boolean,
    title: String,
    description: String,
    action: String,
    onPick: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .alpha(if (active) 1f else 0f)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ACCENT_COLOR.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    color = ACCENT_COLOR,
                    fontSize = 25.sp
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                modifier = Modifier.padding(top = 3.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = onPick,
                enabled = enabled && active,
                modifier = Modifier.padding(top = 14.dp),
                shape = RoundedCornerShape(13.dp)
            ) {
                Text(action)
            }
        }
    }
}

/**
 * @brief 显示输入块的已填入内容，未激活时只作尺寸占位。
 * @param active 是否为当前显示的一侧。
 * @param modifier 布局修饰符。
 * @param centerContent 主体内容是否垂直居中。
 * @param filled 主体内容。
 * @param footer 底部操作行。
 */
@Composable
private fun InputBlockFilled(
    active: Boolean,
    modifier: Modifier,
    centerContent: Boolean,
    filled: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier
            .alpha(if (active) 1f else 0f)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (centerContent) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .offset(y = (-6).dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(Modifier.fillMaxWidth(), content = filled)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState(), enabled = active),
                    verticalArrangement = Arrangement.spacedBy(FILE_ROW_GAP),
                    content = filled
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth(), content = footer)
        }
    }
}

/**
 * @brief 显示文件输入选择区域。
 * @param vm 转换状态管理对象。
 * @param onPick 选择文件回调。
 */
@Composable
private fun FileInput(vm: ConvertViewModel, onPick: () -> Unit) {
    InputBlock(
        empty = vm.files.isEmpty(),
        enabled = !vm.running,
        emptyTitle = t("rton.no_files"),
        emptyDesc = t("rton.file_tip"),
        emptyAction = t("rton.add_file"),
        onPick = onPick,
        filled = {
            vm.files.forEach { file ->
                FileRow(file) { vm.removeFile(file) }
            }
        },
        footer = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPick,
                    enabled = !vm.running && vm.files.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(t("rton.add_file"))
                }
                TextButton(
                    onClick = vm::clearFiles,
                    enabled = !vm.running && vm.files.isNotEmpty(),
                    modifier = Modifier.weight(0.45f)
                ) {
                    Text(t("app.clear"))
                }
            }
        }
    )
}

/**
 * @brief 显示一个待转换文件。
 * @param file 文件信息。
 * @param onRemove 移除回调。
 */
@Composable
private fun FileRow(file: PickedFile, onRemove: () -> Unit) {
    Surface(
        modifier = Modifier.height(FILE_ROW_HEIGHT),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, top = 9.dp, bottom = 9.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PcpFileIcon(
                kind = pcpFileKind(file.name, isDirectory = false, isEditableText = isTextLike(file.name))
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = file.name,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            TextButton(
                onClick = onRemove,
                modifier = Modifier.semantics {
                    contentDescription = t("rton.remove_file") + ": " + file.name
                }
            ) {
                Text("×", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/**
 * @brief 显示目录输入选择区域。
 * @param vm 转换状态管理对象。
 * @param onPick 选择目录回调。
 */
@Composable
private fun DirectoryInput(vm: ConvertViewModel, onPick: () -> Unit) {
    InputBlock(
        empty = vm.inputTree == null,
        enabled = !vm.running,
        emptyTitle = t("rton.pick_input_dir"),
        emptyDesc = t("rton.dir_tip"),
        emptyAction = t("rton.pick_input_dir"),
        onPick = onPick,
        centerContent = true,
        filled = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PcpFileIcon(kind = PcpFileKind.FOLDER)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = vm.inputLabel(),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = vm::clearInputDirectory,
                    enabled = !vm.running,
                    modifier = Modifier.semantics {
                        contentDescription = t("rton.clear_dir")
                    }
                ) {
                    Text("×", style = MaterialTheme.typography.titleLarge)
                }
            }
        },
        footer = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    vm.scanning -> {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = t("rton.scanning"),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    vm.scanFailed -> {
                        Text(
                            text = t("rton.scan_failed"),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    vm.directoryFiles.isEmpty() -> {
                        Text(
                            text = t("rton.no_convertible"),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    else -> {
                        CountBadge(
                            "${t("rton.files_found")} ${vm.directoryFiles.size}",
                            SUCCESS_COLOR
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
                TextButton(
                    onClick = onPick,
                    enabled = !vm.running && vm.inputTree != null
                ) {
                    Text(t("rton.change_dir"))
                }
            }
        }
    )
}

/**
 * @brief 显示输出目录选择行。
 * @param label 目录摘要。
 * @param value 当前目录。
 * @param enabled 是否可点击。
 * @param onClick 选择目录回调。
 */
@Composable
private fun OutputFolderRow(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(enabled = enabled, onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(15.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = value,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                text = t("rton.change"),
                color = ACCENT_COLOR,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * @brief 显示转换阶段、进度和数量统计。
 * @param stage 当前阶段。
 * @param done 已处理数量。
 * @param total 总数量。
 * @param failed 失败个数。
 * @param message 第一条失败原因。
 * @param running 是否正在转换。
 */
@Composable
private fun StageSummary(
    stage: Stage,
    done: Int,
    total: Int,
    failed: Int,
    message: String?,
    running: Boolean
) {
    val shape = RoundedCornerShape(16.dp)
    val hasFailure = stage == Stage.DONE && failed > 0
    val label = when {
        hasFailure && !message.isNullOrBlank() -> message
        hasFailure -> t("rton.failed")
        else -> t(stageKey(stage))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    color = if (hasFailure) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (total > 0) CountBadge("$done/$total")
            }
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { done.toFloat() / total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                )
            } else if (running) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                )
            } else {
                LinearProgressIndicator(
                    progress = { 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                )
            }
        }
    }
}

/**
 * @brief 显示数量标签。
 * @param text 标签文本。
 * @param color 标签颜色。
 */
@Composable
private fun CountBadge(
    text: String,
    color: Color = ACCENT_COLOR
) {
    Text(
        text = text,
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.1f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold
    )
}
