/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpIcons.kt
 * @brief 顶栏、侧边栏与弹窗共用的 PCP 线条/填充图标。
 */
package com.pcptoolkit.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

@Composable
internal fun PcpAnnouncementIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val glyphSize = size.minDimension * (22f / 24f)
        val unit = glyphSize / 21f
        val originX = (size.width - glyphSize) / 2f
        val originY = (size.height - glyphSize) / 2f

        fun point(x: Float, y: Float) = Offset(originX + x * unit, originY + y * unit)
        fun sizeOf(width: Float, height: Float) = Size(width * unit, height * unit)

        // 左侧后盖与握柄。
        drawRoundRect(
            color = color,
            topLeft = point(0f, 5f),
            size = sizeOf(7f, 10f),
            cornerRadius = CornerRadius(2f * unit)
        )
        drawRoundRect(
            color = color,
            topLeft = point(4f, 14f),
            size = sizeOf(3f, 7f),
            cornerRadius = CornerRadius(1.5f * unit)
        )

        // 右侧扩音锥体。
        val horn = Path().apply {
            moveTo(point(9f, 4.4f).x, point(9f, 4.4f).y)
            val topLeft = point(11.2f, 2.15f)
            cubicTo(
                point(9f, 3.4f).x, point(9f, 3.4f).y,
                point(9.8f, 2.7f).x, point(9.8f, 2.7f).y,
                topLeft.x, topLeft.y
            )
            val topRight = point(16.6f, 0.8f)
            lineTo(topRight.x, topRight.y)
            val rightTop = point(20f, 1.8f)
            cubicTo(
                point(18f, 0.4f).x, point(18f, 0.4f).y,
                point(20f, 0.8f).x, point(20f, 0.8f).y,
                rightTop.x, rightTop.y
            )
            val rightBottom = point(20f, 18.4f)
            lineTo(rightBottom.x, rightBottom.y)
            val bottomRight = point(17.5f, 19.5f)
            cubicTo(
                point(20f, 19.3f).x, point(20f, 19.3f).y,
                point(18.8f, 19.75f).x, point(18.8f, 19.75f).y,
                bottomRight.x, bottomRight.y
            )
            val bottomLeft = point(9f, 15.5f)
            cubicTo(
                point(14.2f, 18.7f).x, point(14.2f, 18.7f).y,
                point(11.5f, 17.1f).x, point(11.5f, 17.1f).y,
                bottomLeft.x, bottomLeft.y
            )
            close()
        }
        drawPath(horn, color)
        drawCircle(color = color, radius = 1.2f * unit, center = point(20f, 10f))
    }
}

@Composable
internal fun PcpMoreIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val radius = 2.2.dp.toPx()
        val x = size.width / 2f
        listOf(0.14f, 0.5f, 0.86f).forEach { y ->
            drawCircle(color = color, radius = radius, center = Offset(x, size.height * y))
        }
    }
}

@Composable
internal fun PcpHamburgerIcon(color: Color) {
    Column(
        Modifier
            .width(22.dp)
            .drawBehind {
                val stroke = 2.dp.toPx()
                listOf(0.16f, 0.5f, 0.84f).forEach { y ->
                    drawLine(
                        color = color,
                        start = Offset(0f, size.height * y),
                        end = Offset(size.width, size.height * y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
            .height(22.dp)
    ) {}
}

@Composable
internal fun PcpBackIcon(color: Color, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    Canvas(modifier.size(iconSize)) {
        val stroke = 2.dp.toPx()
        drawLine(
            color,
            Offset(size.width * 0.72f, size.height * 0.5f),
            Offset(size.width * 0.28f, size.height * 0.5f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            Offset(size.width * 0.28f, size.height * 0.5f),
            Offset(size.width * 0.48f, size.height * 0.3f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            Offset(size.width * 0.28f, size.height * 0.5f),
            Offset(size.width * 0.48f, size.height * 0.7f),
            stroke,
            StrokeCap.Round
        )
    }
}

@Composable
internal fun PcpAboutIcon() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        val stroke = 1.8.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color, radius = 9.dp.toPx(), center = center, style = Stroke(stroke))
        drawCircle(color, radius = 1.3.dp.toPx(), center = Offset(center.x, center.y - 4.2.dp.toPx()))
        drawLine(
            color = color,
            start = Offset(center.x, center.y - 1.2.dp.toPx()),
            end = Offset(center.x, center.y + 4.4.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
internal fun PcpQuitIcon() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        val stroke = 1.8.dp.toPx()
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(size.width * 0.18f, size.height * 0.22f),
            size = Size(size.width * 0.64f, size.height * 0.64f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.5f, size.height * 0.16f),
            end = Offset(size.width * 0.5f, size.height * 0.48f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** 六瓣圆角齿轮；中心镂空使用所在表面色，当前仅用于 Primary1 表面。 */
@Composable
internal fun PcpGearIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val length = size.minDimension * 0.80f
        val thickness = size.minDimension * 0.40f
        listOf(30f, 90f, 150f).forEach { degrees ->
            rotate(degrees = degrees, pivot = center) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(center.x - length / 2f, center.y - thickness / 2f),
                    size = Size(length, thickness),
                    cornerRadius = CornerRadius(thickness / 2f)
                )
            }
        }
        drawCircle(
            color = PcpColors.PRIMARY_1,
            radius = size.minDimension * 0.13f,
            center = center
        )
    }
}
