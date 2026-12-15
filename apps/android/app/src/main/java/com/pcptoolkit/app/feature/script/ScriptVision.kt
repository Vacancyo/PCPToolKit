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

    /**
     * @brief 返回 [left，top，width，height，score]，无法搜索时返回 null。
     * 所有像素均为 ARGB_8888 整数，区域使用像素坐标。
     * @param templatePixels 模板像素数组。
     * @param templateWidth 模板宽度。
     * @param templateHeight 模板高度。
     * @param screenPixels 屏幕像素数组。
     * @param screenWidth 屏幕宽度。
     * @param screenHeight 屏幕高度。
     * @param left 搜索区域左侧坐标。
     * @param top 搜索区域顶部坐标。
     * @param width 搜索区域宽度。
     * @param height 搜索区域高度。
     * @param threshold 命中最低评分。
     * @param color 是否比较颜色。
     * @return 匹配成功返回结果数组，否则返回空。
     */
    /**
     * @brief 把像素数组编码成模板文本。
     * @param pixels ARGB 像素数组。
     * @param width 图像宽度。
     * @param height 图像高度。
     * @param color 是否保留颜色。
     * @param referenceHeight 录制时内容区高度。
     * @return 编码文本，失败时返回 null。
     */
    external fun encodeTemplate(
        pixels: IntArray,
        width: Int,
        height: Int,
        color: Boolean,
        referenceHeight: Int
    ): String?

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
     * @brief 读取模板文本记录的录制内容区高度。
     * @param text 模板文本。
     * @return 录制高度，未知时返回 0。
     */
    external fun templateReferenceHeight(text: String): Int

    /**
     * @brief 按目标尺寸解码模板文本。
     * @param text 模板文本。
     * @param width 目标宽度。
     * @param height 目标高度。
     * @return [宽，高，像素...]，失败时返回 null。
     */
    external fun decodeTemplateScaled(text: String, width: Int, height: Int): IntArray?

    /**
     * @brief 读取模板文本记录的原始尺寸。
     * @param text 模板文本。
     * @return [宽，高]，文本非法时返回 null。
     */
    external fun templateSize(text: String): IntArray?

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

    external fun find(
        templatePixels: IntArray,
        templateWidth: Int,
        templateHeight: Int,
        screenPixels: IntArray,
        screenWidth: Int,
        screenHeight: Int,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        threshold: Double,
        color: Boolean
    ): DoubleArray?

    /**
     * @brief 查找区域内所有非重叠匹配。
     * @return 每项五个数值组成的扁平数组，否则返回空。
     */
    external fun findAll(
        templatePixels: IntArray,
        templateWidth: Int,
        templateHeight: Int,
        screenPixels: IntArray,
        screenWidth: Int,
        screenHeight: Int,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        threshold: Double,
        color: Boolean
    ): DoubleArray?
}
