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
 * @file VisionDebugArtifacts.kt
 * @brief 调试模式下的原始截图、ROI、解码模板和最佳候选区域落盘（仅保留最近一份）。
 */
package com.pcptoolkit.app.feature.script

import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

/**
 * @brief 视觉调试图片落盘工具。
 */
object VisionDebugArtifacts {
    const val DIR_NAME = "PCPVisionDebug"

    /**
     * @brief 写出最近一次请求的调试图片；失败静默，不影响脚本。
     */
    fun save(
        baseDir: File,
        framePixels: IntArray?,
        frameWidth: Int,
        frameHeight: Int,
        roi: IntRect?,
        roiPixels: IntArray?,
        templateText: String,
        candidate: IntRect?
    ) {
        runCatching {
            val directory = File(baseDir, DIR_NAME).apply { mkdirs() }
            if (framePixels != null && frameWidth > 0 && frameHeight > 0) {
                val count = frameWidth.toLong() * frameHeight.toLong()
                if (count in 1..Int.MAX_VALUE && framePixels.size >= count.toInt()) {
                    writeBitmap(
                        File(directory, "raw_screenshot.png"),
                        framePixels.copyOf(count.toInt()),
                        frameWidth,
                        frameHeight
                    )
                }
            }
            if (roiPixels != null && roi != null && roi.isValid) {
                val count = roi.width.toLong() * roi.height.toLong()
                if (count in 1..Int.MAX_VALUE && roiPixels.size >= count.toInt()) {
                    writeBitmap(
                        File(directory, "roi.png"),
                        roiPixels.copyOf(count.toInt()),
                        roi.width,
                        roi.height
                    )
                }
            }
            if (templateText.isNotEmpty()) {
                runCatching {
                    val decoded = ScriptVision.decodeTemplateScaled(templateText, 0, 0)
                    if (decoded != null && decoded.size >= 3) {
                        val width = decoded[0]
                        val height = decoded[1]
                        val count = width.toLong() * height.toLong()
                        if (width > 0 && height > 0 && count in 1..Int.MAX_VALUE &&
                            decoded.size >= 2 + count.toInt()
                        ) {
                            writeBitmap(
                                File(directory, "template.png"),
                                decoded.copyOfRange(2, 2 + count.toInt()),
                                width,
                                height
                            )
                        }
                    }
                }
            }
            if (candidate != null && candidate.isValid && framePixels != null &&
                frameWidth > 0 && frameHeight > 0
            ) {
                val left = candidate.left.coerceIn(0, frameWidth - 1)
                val top = candidate.top.coerceIn(0, frameHeight - 1)
                val right = candidate.right.coerceIn(left + 1, frameWidth)
                val bottom = candidate.bottom.coerceIn(top + 1, frameHeight)
                val width = right - left
                val height = bottom - top
                val crop = IntArray(width * height)
                for (row in 0 until height) {
                    System.arraycopy(
                        framePixels,
                        (top + row) * frameWidth + left,
                        crop,
                        row * width,
                        width
                    )
                }
                writeBitmap(File(directory, "best_candidate.png"), crop, width, height)
            }
        }
    }

    private fun writeBitmap(file: File, pixels: IntArray, width: Int, height: Int) {
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        try {
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        } finally {
            bitmap.recycle()
        }
    }
}
