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
 * @file VisionTypes.kt
 * @brief 视觉流程结构化状态码与内部结果类型。
 */
package com.pcptoolkit.app.feature.script

/**
 * @brief 视觉流程结构化状态码，数值与原生 VisionStatusCode 保持一致。
 */
object VisionStatusCode {
    const val FOUND = 0
    const val BELOW_THRESHOLD = 1
    const val INVALID_TEMPLATE = 2
    const val DECODE_FAILED = 3
    const val INVALID_ROI = 4
    const val TEMPLATE_TOO_LARGE = 5
    const val INVALID_FRAME = 6
    const val CAPTURE_FAILED = 7
    const val RATE_LIMITED = 8
    const val SERVICE_UNAVAILABLE = 9
    const val SECURE_WINDOW = 10
    const val TIMEOUT = 11
    const val CANCELLED = 12
    const val NATIVE_ERROR = 13
    const val SEARCH_INCOMPLETE = 14

    fun name(code: Int): String = when (code) {
        FOUND -> "FOUND"
        BELOW_THRESHOLD -> "BELOW_THRESHOLD"
        INVALID_TEMPLATE -> "INVALID_TEMPLATE"
        DECODE_FAILED -> "DECODE_FAILED"
        INVALID_ROI -> "INVALID_ROI"
        TEMPLATE_TOO_LARGE -> "TEMPLATE_TOO_LARGE"
        INVALID_FRAME -> "INVALID_FRAME"
        CAPTURE_FAILED -> "CAPTURE_FAILED"
        RATE_LIMITED -> "RATE_LIMITED"
        SERVICE_UNAVAILABLE -> "SERVICE_UNAVAILABLE"
        SECURE_WINDOW -> "SECURE_WINDOW"
        TIMEOUT -> "TIMEOUT"
        CANCELLED -> "CANCELLED"
        NATIVE_ERROR -> "NATIVE_ERROR"
        SEARCH_INCOMPLETE -> "SEARCH_INCOMPLETE"
        else -> "UNKNOWN($code)"
    }

    fun isPermanentFailure(code: Int): Boolean = when (code) {
        INVALID_TEMPLATE, DECODE_FAILED, INVALID_ROI, TEMPLATE_TOO_LARGE,
        SERVICE_UNAVAILABLE, SECURE_WINDOW, NATIVE_ERROR -> true
        else -> false
    }
}

/**
 * @brief 单个候选尺度的原生搜索结果。
 */
data class ScaleSearchOutcome(
    val width: Int,
    val height: Int,
    val bestScore: Double,
    val complete: Boolean,
    val matches: DoubleArray  // 每项 [left, top, width, height, score]，ROI 局部坐标
)

/**
 * @brief 原生多尺度批量搜索的解析结果。
 */
data class MultiScaleOutcome(
    val status: Int,
    val scales: List<ScaleSearchOutcome>
)

/**
 * @brief 视觉调试快照（仅在调试模式启用时写入有限日志）。
 */
data class VisionDiagnostic(
    val requestId: Long,
    val frameId: Long,
    val timestampMillis: Long,
    val status: Int,
    val message: String = "",
    val fields: Map<String, Any?> = emptyMap()
)

/**
 * @brief 解析 ScriptVision.searchMulti 返回的扁平结构化数组。
 */
fun parseMultiScaleResult(raw: DoubleArray?): MultiScaleOutcome? {
    if (raw == null || raw.size < 2) return null
    if (raw.any { !it.isFinite() }) return null
    val status = raw[0].toInt()
    val scaleCountDouble = raw[1]
    if (scaleCountDouble < 0.0 || scaleCountDouble > 10_000.0) return null
    val scaleCount = scaleCountDouble.toInt()
    if (scaleCountDouble != scaleCount.toDouble()) return null
    if (raw.size < 2 + scaleCount * 5) return null
    var index = 2
    val scales = ArrayList<ScaleSearchOutcome>(scaleCount)
    repeat(scaleCount) {
        if (index + 5 > raw.size) return null
        val width = raw[index].toInt()
        val height = raw[index + 1].toInt()
        val bestScore = raw[index + 2]
        val complete = raw[index + 3] != 0.0
        val matchCountDouble = raw[index + 4]
        if (matchCountDouble < 0.0 || matchCountDouble > 100_000.0) return null
        val matchCount = matchCountDouble.toInt()
        if (matchCountDouble != matchCount.toDouble()) return null
        index += 5
        val values = matchCount.toLong() * 5L
        if (values > Int.MAX_VALUE || index.toLong() + values > raw.size.toLong()) return null
        val matches = raw.copyOfRange(index, index + matchCount * 5)
        scales.add(
            ScaleSearchOutcome(
                width = width,
                height = height,
                bestScore = bestScore,
                complete = complete,
                matches = matches
            )
        )
        index += matchCount * 5
    }
    return MultiScaleOutcome(status, scales)
}
