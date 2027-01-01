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
 * @file VisionGeometry.kt
 * @brief 内容区、ROI、坐标归一化、候选尺度与跨尺度合并。
 *
 * 本文件为纯 Kotlin 实现（不依赖 Android 类型），便于 JVM 单元测试。
 * 四种坐标：PCS 内容区归一化、内容区局部像素、截图像素、显示触控像素。
 */
package com.pcptoolkit.app.feature.script

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * @brief 取出可用于编码的参考高度；未知返回 0，不从执行编码的设备推断。
 */
fun referenceHeight(manualHeight: Int?): Int =
    manualHeight?.takeIf { it > 0 } ?: 0

/**
 * @brief 左闭右开的像素矩形。
 */
data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isValid: Boolean get() = width > 0 && height > 0
    val area: Long get() = width.toLong() * height.toLong()

    fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom
}

/**
 * @brief 一帧的几何信息：截图尺寸、显示尺寸、内容区与配置代号。
 */
data class FrameGeometry(
    val screenshotWidth: Int,
    val screenshotHeight: Int,
    val displayWidth: Int,
    val displayHeight: Int,
    val content: IntRect,
    val rotation: Int,
    val generation: Long,
    val contentSource: String
) {
    /**
     * @brief 内容区归一化坐标 -> 显示触控像素（限制在有效像素内）。
     */
    fun contentToDisplay(x: Double, y: Double): Pair<Float, Float> {
        require(screenshotWidth > 0 && screenshotHeight > 0)
        require(displayWidth > 0 && displayHeight > 0)
        require(content.isValid)
        val nx = x.coerceIn(0.0, 1.0)
        val ny = y.coerceIn(0.0, 1.0)
        val sx = content.left + nx * content.width
        val sy = content.top + ny * content.height
        val dx = sx * displayWidth.toDouble() / screenshotWidth.toDouble()
        val dy = sy * displayHeight.toDouble() / screenshotHeight.toDouble()
        val maxX = (displayWidth - 1).coerceAtLeast(0).toDouble()
        val maxY = (displayHeight - 1).coerceAtLeast(0).toDouble()
        return dx.coerceIn(0.0, maxX).toFloat() to dy.coerceIn(0.0, maxY).toFloat()
    }
}

/**
 * @brief 默认内容区规则：保持旧行为（宽高比 >= 4:3 时全屏，否则居中 4:3）。
 */
fun defaultContentRectOf(width: Int, height: Int): IntRect {
    require(width > 0 && height > 0)
    val targetAspect = 4.0 / 3.0
    if (width.toDouble() / height >= targetAspect) {
        return IntRect(0, 0, width, height)
    }
    val contentHeight = (width / targetAspect).roundToInt().coerceIn(1, height)
    val top = (height - contentHeight) / 2
    return IntRect(0, top, width, top + contentHeight)
}

/**
 * @brief 按用户校准的归一化内容区 [left, top, right, bottom] 计算内容矩形。
 *
 * 校准非法（非有限、越界或宽高非正）时回退默认规则。
 */
fun calibratedContentRectOf(
    width: Int,
    height: Int,
    calibration: DoubleArray?
): IntRect {
    require(width > 0 && height > 0)
    if (calibration == null || calibration.size != 4) return defaultContentRectOf(width, height)
    val values = calibration
    if (values.any { !it.isFinite() || it < 0.0 || it > 1.0 }) {
        return defaultContentRectOf(width, height)
    }
    if (values[0] >= values[2] || values[1] >= values[3]) {
        return defaultContentRectOf(width, height)
    }
    return roiOf(IntRect(0, 0, width, height), values[0], values[1], values[2], values[3])
}

/**
 * @brief 把内容区归一化 ROI 转换为像素矩形（左闭右开）。
 */
fun roiOf(content: IntRect, l: Double, t: Double, r: Double, b: Double): IntRect {
    require(content.isValid) { "content rect must be valid" }
    require(listOf(l, t, r, b).all { it.isFinite() && it in 0.0..1.0 }) { "ROI must be normalized" }
    require(l < r && t < b) { "ROI must have positive size" }
    val left = (content.left + floor(l * content.width).toInt())
        .coerceIn(content.left, content.right)
    val top = (content.top + floor(t * content.height).toInt())
        .coerceIn(content.top, content.bottom)
    val right = (content.left + ceil(r * content.width).toInt())
        .coerceIn(content.left, content.right)
    val bottom = (content.top + ceil(b * content.height).toInt())
        .coerceIn(content.top, content.bottom)
    return IntRect(left, top, right, bottom)
}

/**
 * @brief 把 ROI 局部匹配结果转换为内容区归一化坐标。
 *
 * @param raw 每项五个数值 [left, top, width, height, score]，坐标为 ROI 局部像素。
 * @param roi 搜索区域（截图像素坐标）。
 * @param content 内容区（截图像素坐标）。
 */
fun normalizeMatch(raw: DoubleArray, roi: IntRect, content: IntRect): DoubleArray {
    require(raw.size % 5 == 0) { "match array must be multiples of 5" }
    require(content.isValid) { "content rect must be valid" }
    require(roi.isValid) { "ROI must be valid" }
    val out = raw.copyOf()
    for (i in out.indices step 5) {
        require((i until i + 5).all { raw[it].isFinite() }) { "match values must be finite" }
        val left = raw[i]
        val top = raw[i + 1]
        val width = raw[i + 2]
        val height = raw[i + 3]
        require(width >= 0.0 && height >= 0.0) { "match size must be non-negative" }
        require(left >= -1e-6 && top >= -1e-6) { "match outside ROI" }
        require(left + width <= roi.width + 1e-6 && top + height <= roi.height + 1e-6) {
            "match box extends outside ROI"
        }
        out[i] = (roi.left + left - content.left) / content.width.toDouble()
        out[i + 1] = (roi.top + top - content.top) / content.height.toDouble()
        out[i + 2] = width / content.width.toDouble()
        out[i + 3] = height / content.height.toDouble()
        // score 保持不变。
    }
    return out
}

private val SCALE_DELTAS = doubleArrayOf(0.05, 0.10, 0.20, 0.30)

/**
 * @brief 生成候选模板尺寸（缓存优先，但缓存不是唯一候选）。
 */
fun candidateSizes(
    w: Int,
    h: Int,
    roiW: Int,
    roiH: Int,
    base: Double,
    cached: Double?
): List<Pair<Int, Int>> {
    require(w > 0 && h > 0 && roiW > 0 && roiH > 0)
    val sizes = LinkedHashSet<Pair<Int, Int>>(24)
    fun addScale(scale: Double) {
        if (!scale.isFinite() || scale <= 0.05 || scale >= 8.0) return
        val sw = round(w * scale)
        val sh = round(h * scale)
        if (sw.isFinite() && sh.isFinite() && sw >= 1.0 && sh >= 1.0 &&
            sw <= roiW.toDouble() && sh <= roiH.toDouble()
        ) {
            sizes.add(sw.toInt() to sh.toInt())
        }
    }
    cached?.let { addScale(it) }
    addScale(base)
    addScale(1.0)
    for (d in SCALE_DELTAS) {
        addScale(base * (1 - d))
        addScale(base * (1 + d))
        addScale(1 - d)
        addScale(1 + d)
    }
    return sizes.toList()
}

/**
 * @brief 单目标多尺度选择：返回最高分的归一化结果，否则 null。
 */
fun pickBestScaleMatch(
    scales: List<ScaleSearchOutcome>,
    roi: IntRect,
    content: IntRect,
    threshold: Double
): DoubleArray? {
    var bestMatches: DoubleArray? = null
    var bestOffset = 0
    var bestScore = -Double.MAX_VALUE
    for (scale in scales) {
        var offset = 0
        while (offset + 5 <= scale.matches.size) {
            val score = scale.matches[offset + 4]
            if (score.isFinite() && score >= threshold && score > bestScore) {
                bestScore = score
                bestMatches = scale.matches
                bestOffset = offset
            }
            offset += 5
        }
    }
    val matches = bestMatches ?: return null
    return normalizeMatch(matches.copyOfRange(bestOffset, bestOffset + 5), roi, content)
}

/**
 * @brief 跨尺度 matchAll 合并：按分数排序、重叠/中心距离 NMS、截断到上限。
 * @return 内容区归一化坐标的扁平五元组数组。
 */
fun mergeCrossScaleMatches(
    scales: List<ScaleSearchOutcome>,
    roi: IntRect,
    content: IntRect,
    threshold: Double,
    maxResults: Int = 64
): DoubleArray {
    if (maxResults <= 0) return DoubleArray(0)
    data class Candidate(val local: DoubleArray, val rect: IntRect, val score: Double)

    val candidates = ArrayList<Candidate>()
    for (scale in scales) {
        var offset = 0
        while (offset + 5 <= scale.matches.size) {
            val score = scale.matches[offset + 4]
            val left = scale.matches[offset]
            val top = scale.matches[offset + 1]
            val width = scale.matches[offset + 2]
            val height = scale.matches[offset + 3]
            val finite = left.isFinite() && top.isFinite() && width.isFinite() &&
                height.isFinite() && score.isFinite()
            if (finite && score >= threshold && width > 0.0 && height > 0.0 &&
                left >= -1e-6 && top >= -1e-6 &&
                left + width <= roi.width + 1e-6 && top + height <= roi.height + 1e-6
            ) {
                val l = floor(left + 0.5 + roi.left).toInt()
                val t = floor(top + 0.5 + roi.top).toInt()
                val r = floor(left + width + roi.left + 0.5).toInt()
                val b = floor(top + height + roi.top + 0.5).toInt()
                val local = scale.matches.copyOfRange(offset, offset + 5)
                candidates.add(Candidate(local, IntRect(l, t, max(l + 1, r), max(t + 1, b)), score))
            }
            offset += 5
        }
    }
    candidates.sortByDescending { it.score }

    val kept = ArrayList<Candidate>()
    for (candidate in candidates) {
        var duplicate = false
        for (existing in kept) {
            if (isDuplicateMatch(existing.rect, candidate.rect)) {
                duplicate = true
                break
            }
        }
        if (!duplicate) {
            kept.add(candidate)
            if (kept.size >= maxResults) break
        }
    }
    if (kept.isEmpty()) return DoubleArray(0)
    val out = DoubleArray(kept.size * 5)
    var index = 0
    for (candidate in kept) {
        val normalized = normalizeMatch(candidate.local, roi, content)
        normalized.copyInto(out, index)
        index += 5
    }
    return out
}

/**
 * @brief 判断两个截图像素框是否表示同一目标（跨尺度 NMS）。
 */
private fun isDuplicateMatch(a: IntRect, b: IntRect): Boolean {
    val overlapLeft = max(a.left, b.left)
    val overlapTop = max(a.top, b.top)
    val overlapRight = min(a.right, b.right)
    val overlapBottom = min(a.bottom, b.bottom)
    val overlapW = max(0, overlapRight - overlapLeft).toLong()
    val overlapH = max(0, overlapBottom - overlapTop).toLong()
    val overlap = overlapW * overlapH
    val minArea = min(a.area, b.area).coerceAtLeast(1L)
    if (overlap.toDouble() / minArea.toDouble() >= 0.5) return true
    val minW = min(a.width, b.width)
    val minH = min(a.height, b.height)
    if (minW <= 0 || minH <= 0) return true
    val dx = abs(a.left + a.width / 2.0 - (b.left + b.width / 2.0))
    val dy = abs(a.top + a.height / 2.0 - (b.top + b.height / 2.0))
    return dx < 0.25 * minW && dy < 0.25 * minH
}

/**
 * @brief 计算参考高度对应的基准尺度；来源未知时返回 1.0 作为初始提示。
 */
fun baseScaleFor(contentHeight: Int, referenceHeight: Int): Double {
    if (contentHeight <= 0 || referenceHeight <= 0) return 1.0
    return contentHeight.toDouble() / referenceHeight.toDouble()
}
