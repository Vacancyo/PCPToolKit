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
 * @file PcpFileIcons.kt
 * @brief 文件与文件夹图标。
 *
 * 文件管理界面和 RTON 转换界面共用这一套图标，保证同样的颜色和画法。
 */
package com.pcptoolkit.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pcptoolkit.app.core.file.formatFileSize
import com.pcptoolkit.app.core.file.formatModifiedTime

/**
 * @brief 文件条目的图标种类。
 */
enum class PcpFileKind {
    FOLDER,
    APK,
    TEXT,
    GENERIC
}

/**
 * @brief 按名称和类型判断图标种类。
 * @param name 文件名。
 * @param isDirectory 是否为目录。
 * @param isEditableText 是否为可编辑文本文件。
 * @return 图标种类。
 */
fun pcpFileKind(
    name: String,
    isDirectory: Boolean,
    isEditableText: Boolean
): PcpFileKind = when {
    isDirectory -> PcpFileKind.FOLDER
    name.substringAfterLast('.', "").equals("apk", ignoreCase = true) -> PcpFileKind.APK
    isEditableText -> PcpFileKind.TEXT
    else -> PcpFileKind.GENERIC
}

/**
 * @brief 显示文件或目录图标。
 * @param kind 图标种类。
 * @param modifier 布局修饰符。
 */
@Composable
fun PcpFileIcon(kind: PcpFileKind, modifier: Modifier = Modifier) {
    val background = when (kind) {
        PcpFileKind.FOLDER -> Color(0xFFFFE2A8)
        PcpFileKind.TEXT -> Color(0xFFDCEBFF)
        PcpFileKind.APK -> MaterialTheme.colorScheme.primaryContainer
        PcpFileKind.GENERIC -> Color(0xFFE8EAED)
    }
    val foreground = when (kind) {
        PcpFileKind.FOLDER -> Color(0xFF8A5A00)
        PcpFileKind.TEXT -> Color(0xFF2563EB)
        PcpFileKind.APK -> MaterialTheme.colorScheme.onPrimaryContainer
        PcpFileKind.GENERIC -> Color(0xFF626872)
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .background(background, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        when (kind) {
            PcpFileKind.FOLDER -> FolderGlyph(foreground)
            PcpFileKind.TEXT -> FileGlyph(foreground, showTextLines = true)
            PcpFileKind.GENERIC -> FileGlyph(foreground, showTextLines = false)
            PcpFileKind.APK -> Text(
                text = "APK",
                color = foreground,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * @brief 绘制复制图标，与文件管理长按菜单里的复制图标一致。
 * @param color 图标颜色。
 */
@Composable
fun PcpCopyIcon(color: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.16f, size.height * 0.2f),
            size = Size(size.width * 0.48f, size.height * 0.66f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(stroke)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.36f, size.height * 0.08f),
            size = Size(size.width * 0.48f, size.height * 0.66f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(stroke)
        )
    }
}

/**
 * @brief 绘制叉号图标。
 * @param color 图标颜色。
 */
@Composable
fun PcpCrossIcon(color: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        drawLine(
            color,
            Offset(size.width * 0.24f, size.height * 0.24f),
            Offset(size.width * 0.76f, size.height * 0.76f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            Offset(size.width * 0.76f, size.height * 0.24f),
            Offset(size.width * 0.24f, size.height * 0.76f),
            stroke,
            StrokeCap.Round
        )
    }
}

/**
 * @brief 文件列表项的名称、修改时间与可选大小排布，脚本与沙箱文件列表共用。
 * @param name 文件名。
 * @param lastModified 修改时间戳（毫秒）。
 * @param size 文件大小；目录传 null 时不显示大小。
 */
@Composable
fun PcpFileRowContent(
    name: String,
    lastModified: Long,
    size: Long?,
    modifier: Modifier = Modifier
) {
    val modifiedTime = remember(lastModified) { formatModifiedTime(lastModified) }
    Column(modifier = modifier) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = modifiedTime,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (size != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatFileSize(size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * @brief 绘制文件夹图标。
 * @param color 图标颜色。
 */
@Composable
private fun FolderGlyph(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.3f)
            lineTo(size.width * 0.4f, size.height * 0.3f)
            lineTo(size.width * 0.5f, size.height * 0.42f)
            lineTo(size.width * 0.88f, size.height * 0.42f)
            lineTo(size.width * 0.88f, size.height * 0.82f)
            lineTo(size.width * 0.12f, size.height * 0.82f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

/**
 * @brief 绘制文件图标。
 * @param color 图标颜色。
 * @param showTextLines 是否绘制文本行。
 */
@Composable
private fun FileGlyph(color: Color, showTextLines: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.22f, size.height * 0.1f),
            size = Size(size.width * 0.56f, size.height * 0.8f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(stroke)
        )
        if (showTextLines) {
            repeat(3) { index ->
                val y = size.height * (0.36f + index * 0.16f)
                drawLine(
                    color = color,
                    start = Offset(size.width * 0.34f, y),
                    end = Offset(size.width * 0.66f, y),
                    strokeWidth = stroke * 0.75f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
