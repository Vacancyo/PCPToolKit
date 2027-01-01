/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpDialogs.kt
 * @brief 跨页面复用的 PCP 弹窗外壳、重命名/属性/操作菜单与进度弹窗。
 */
package com.pcptoolkit.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pcptoolkit.app.t

/** 通用 PCP 弹窗外壳，保持 520/560/480dp 宽度由调用方显式指定。 */
@Composable
internal fun PcpDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 520.dp,
    properties: DialogProperties = DialogProperties(),
    singleLineTitle: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = properties) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.PRIMARY_1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (singleLineTitle) 1 else Int.MAX_VALUE,
                    overflow = if (singleLineTitle) TextOverflow.Ellipsis else TextOverflow.Clip
                )
                HorizontalDivider()
                content()
                if (actions != null) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.End,
                        content = actions
                    )
                }
            }
        }
    }
}

/** 重命名对话框，只由调用方传入标题、提示与名称回调。 */
@Composable
internal fun PcpRenameDialog(
    title: String,
    name: String,
    hint: String,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    PcpDialog(
        title = title,
        onDismiss = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) {
                Text(t("common.cancel"), color = PcpColors.CORE_1)
            }
            TextButton(onClick = onConfirm, enabled = name.isNotBlank()) {
                Text(
                    text = t("common.confirm"),
                    color = if (name.isNotBlank()) PcpColors.CORE_1
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                )
            }
        }
    ) {
        PcpTextField(
            value = name,
            onValueChange = onNameChange,
            hint = hint,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        )
    }
}

/** 属性展示项，由页面组装，不依赖具体业务 Entry。 */
internal data class PcpPropertyItem(
    val label: String,
    val value: String,
    val monospace: Boolean = false
)

/** 只读属性列表行：统一左右比例、字体和截断规则。 */
@Composable
internal fun PcpPropertyRow(item: PcpPropertyItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = item.label,
            modifier = Modifier.weight(0.42f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = item.value,
            modifier = Modifier.weight(0.58f),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = if (item.monospace) FontFamily.Monospace else FontFamily.Default
            ),
            textAlign = TextAlign.End,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 属性对话框；宽度保持 560dp，内容项由调用方按原顺序提供。 */
@Composable
internal fun PcpPropertiesDialog(
    title: String,
    items: List<PcpPropertyItem>,
    closeLabel: String,
    onDismiss: () -> Unit
) {
    PcpDialog(
        title = title,
        onDismiss = onDismiss,
        maxWidth = 560.dp,
        actions = {
            TextButton(onClick = onDismiss) {
                Text(text = closeLabel, color = PcpColors.CORE_1)
            }
        }
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            items.forEach { PcpPropertyRow(it) }
        }
    }
}

internal enum class PcpActionIcon {
    COPY,
    DELETE,
    PROPERTIES,
    EXPORT,
    MOVE,
    RENAME,
    SHARE
}

/** 操作菜单项。column 保留两列的显式顺序（0 左列，1 右列）。 */
internal data class PcpDialogAction(
    val label: String,
    val icon: PcpActionIcon,
    val column: Int,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/** 操作菜单；按 action 列表顺序渲染到两列并保持原有行高。 */
@Composable
internal fun PcpActionDialog(
    title: String,
    actions: List<PcpDialogAction>,
    onDismiss: () -> Unit
) {
    val maxRows = maxOf(
        actions.count { it.column == 0 },
        actions.count { it.column == 1 }
    )
    PcpDialog(
        title = title,
        onDismiss = onDismiss,
        maxWidth = 480.dp,
        singleLineTitle = true
    ) {
        Row(modifier = Modifier.height(56.dp * maxRows)) {
            listOf(0, 1).forEach { column ->
                Column(modifier = Modifier.weight(1f)) {
                    actions.filter { it.column == column }.forEach { action ->
                        PcpActionItem(action)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PcpActionItem(action: PcpDialogAction) {
    val color = when {
        !action.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        action.destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = action.enabled, onClick = action.onClick)
            .padding(horizontal = 16.dp)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PcpActionGlyph(icon = action.icon, color = color)
        Spacer(Modifier.width(12.dp))
        Text(
            text = action.label,
            color = color,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 统一的操作菜单图标集合（文件与脚本共用）。 */
@Composable
internal fun PcpActionGlyph(icon: PcpActionIcon, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        when (icon) {
            PcpActionIcon.COPY -> {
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
            PcpActionIcon.DELETE -> {
                drawLine(
                    color,
                    Offset(size.width * 0.18f, size.height * 0.28f),
                    Offset(size.width * 0.82f, size.height * 0.28f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.38f, size.height * 0.18f),
                    Offset(size.width * 0.62f, size.height * 0.18f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.38f, size.height * 0.18f),
                    Offset(size.width * 0.38f, size.height * 0.28f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.62f, size.height * 0.18f),
                    Offset(size.width * 0.62f, size.height * 0.28f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                val body = Path().apply {
                    moveTo(size.width * 0.27f, size.height * 0.34f)
                    lineTo(size.width * 0.33f, size.height * 0.86f)
                    lineTo(size.width * 0.67f, size.height * 0.86f)
                    lineTo(size.width * 0.73f, size.height * 0.34f)
                }
                drawPath(body, color, style = Stroke(stroke, cap = StrokeCap.Round))
                drawLine(
                    color,
                    Offset(size.width * 0.43f, size.height * 0.43f),
                    Offset(size.width * 0.45f, size.height * 0.75f),
                    strokeWidth = stroke * 0.7f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.57f, size.height * 0.43f),
                    Offset(size.width * 0.55f, size.height * 0.75f),
                    strokeWidth = stroke * 0.7f,
                    cap = StrokeCap.Round
                )
            }
            PcpActionIcon.PROPERTIES -> {
                drawCircle(
                    color = color,
                    radius = size.minDimension * 0.36f,
                    center = center,
                    style = Stroke(stroke)
                )
                drawCircle(
                    color = color,
                    radius = stroke * 0.65f,
                    center = Offset(size.width * 0.5f, size.height * 0.35f)
                )
                drawLine(
                    color,
                    Offset(size.width * 0.5f, size.height * 0.48f),
                    Offset(size.width * 0.5f, size.height * 0.7f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
            PcpActionIcon.EXPORT -> {
                drawLine(
                    color,
                    Offset(size.width * 0.5f, size.height * 0.7f),
                    Offset(size.width * 0.5f, size.height * 0.18f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.32f, size.height * 0.36f),
                    Offset(size.width * 0.5f, size.height * 0.18f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.68f, size.height * 0.36f),
                    Offset(size.width * 0.5f, size.height * 0.18f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.2f, size.height * 0.56f),
                    Offset(size.width * 0.2f, size.height * 0.84f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.2f, size.height * 0.84f),
                    Offset(size.width * 0.8f, size.height * 0.84f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.8f, size.height * 0.56f),
                    Offset(size.width * 0.8f, size.height * 0.84f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
            PcpActionIcon.MOVE -> {
                drawLine(
                    color,
                    Offset(size.width * 0.16f, size.height * 0.2f),
                    Offset(size.width * 0.16f, size.height * 0.8f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.26f, size.height * 0.5f),
                    Offset(size.width * 0.8f, size.height * 0.5f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.62f, size.height * 0.32f),
                    Offset(size.width * 0.8f, size.height * 0.5f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.62f, size.height * 0.68f),
                    Offset(size.width * 0.8f, size.height * 0.5f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
            PcpActionIcon.RENAME -> {
                val pencil = Path().apply {
                    moveTo(size.width * 0.18f, size.height * 0.8f)
                    lineTo(size.width * 0.25f, size.height * 0.56f)
                    lineTo(size.width * 0.64f, size.height * 0.17f)
                    lineTo(size.width * 0.83f, size.height * 0.36f)
                    lineTo(size.width * 0.44f, size.height * 0.75f)
                    close()
                }
                drawPath(pencil, color, style = Stroke(stroke, cap = StrokeCap.Round))
                drawLine(
                    color,
                    Offset(size.width * 0.25f, size.height * 0.56f),
                    Offset(size.width * 0.44f, size.height * 0.75f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
            PcpActionIcon.SHARE -> {
                drawCircle(
                    color = color,
                    radius = size.minDimension * 0.12f,
                    center = Offset(size.width * 0.24f, size.height * 0.5f),
                    style = Stroke(stroke)
                )
                drawCircle(
                    color = color,
                    radius = size.minDimension * 0.12f,
                    center = Offset(size.width * 0.75f, size.height * 0.25f),
                    style = Stroke(stroke)
                )
                drawCircle(
                    color = color,
                    radius = size.minDimension * 0.12f,
                    center = Offset(size.width * 0.75f, size.height * 0.75f),
                    style = Stroke(stroke)
                )
                drawLine(
                    color,
                    Offset(size.width * 0.35f, size.height * 0.43f),
                    Offset(size.width * 0.64f, size.height * 0.31f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color,
                    Offset(size.width * 0.35f, size.height * 0.57f),
                    Offset(size.width * 0.64f, size.height * 0.69f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/** 阻塞进度对话框；默认不可点击外部关闭，保留原进度条与文案布局。 */
@Composable
internal fun PcpProgressDialog(message: String, onDismissRequest: () -> Unit = {}) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PcpColors.PRIMARY_1,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                Text(text = message, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
