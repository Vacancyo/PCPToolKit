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
 * @file ScriptVision.kt
 * @brief 脚本视觉匹配接口。
 *
 * 该代码文件声明 Kotlin 与原生模板匹配器之间的图像查找接口。
 */
package com.pcptoolkit.app.feature.script

/**
 * @brief 提供原生模板匹配入口。
 */
object ScriptVision {
    init {
        System.loadLibrary("pcpjni")
    }

    private val templateInfoCache = TemplateInfoCache()

    /**
     * @brief 读取原生模板头部元信息 [宽，高，录制内容区高度]。
     */
    private external fun templateInfoRaw(text: String): IntArray?

    /**
     * @brief 一次解析并缓存模板元信息；非法模板返回 null，未知参考高度保留为 0。
     */
    fun templateInfo(text: String): TemplateInfo? {
        if (text.isEmpty()) return null
        templateInfoCache.get(text)?.let { return it }
        val raw = runCatching { templateInfoRaw(text) }.getOrNull()
        val info = parseTemplateInfo(raw) ?: return null
        templateInfoCache.put(text, info)
        return info
    }

    /**
     * @brief 清空当前会话的模板元信息缓存。
     */
    fun clearTemplateInfoCache() {
        templateInfoCache.clear()
    }

    /**
     * @brief 编码模板并返回质量信息。
     * @return [文本, 相似度字符串, 是否达标("1"/"0"), 文本长度]；失败返回 null。
     */
    external fun encodeTemplateInfo(
        pixels: IntArray,
        width: Int,
        height: Int,
        color: Boolean,
        referenceHeight: Int
    ): Array<String>?

    /**
     * @brief 按目标尺寸解码模板文本。
     * @param text 模板文本。
     * @param width 目标宽度。
     * @param height 目标高度。
     * @return [宽，高，像素...]，失败时返回 null。
     */
    external fun decodeTemplateScaled(text: String, width: Int, height: Int): IntArray?

    /**
     * @brief 创建原生搜索会话，用于跨线程取消正在执行的搜索。
     * @return 会话句柄，0 或负数表示失败。
     */
    external fun createSession(): Long

    /**
     * @brief 请求取消指定会话。
     */
    external fun cancelSession(session: Long)

    /**
     * @brief 释放指定会话。
     */
    external fun releaseSession(session: Long)

    /**
     * @brief 一次调用完成解码模板、预处理 ROI 和多尺度搜索。
     * @param templateText 模板文本。
     * @param color 是否比较颜色。
     * @param screenPixels 已裁剪 ROI 的 ARGB 像素数组。
     * @param screenWidth ROI 宽度。
     * @param screenHeight ROI 高度。
     * @param candidateSizes 扁平候选尺寸 [w0,h0,w1,h1,...]。
     * @param threshold 命中最低评分。
     * @param findAll 是否执行多目标搜索。
     * @param maxResults 单尺度最大返回数量。
     * @param budgetMillis 剩余毫秒预算；0 表示不限时。
     * @param session 会话句柄；0 表示不启用取消。
     * @return 扁平结构化数组，详见 VisionJni.cpp；失败返回 null。
     */
    external fun searchMulti(
        templateText: String,
        color: Boolean,
        screenPixels: IntArray,
        screenWidth: Int,
        screenHeight: Int,
        candidateSizes: IntArray,
        threshold: Double,
        findAll: Boolean,
        maxResults: Int,
        budgetMillis: Long,
        session: Long
    ): DoubleArray?

}
