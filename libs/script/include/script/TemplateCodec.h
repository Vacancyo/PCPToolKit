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
 * @file TemplateCodec.h
 * @brief 图片模板文本的编解码。
 *
 * 脚本里的图像对象不再依赖 PNG 资源，而是把模板压成一段 81 进制文本存在脚本里：
 * 灰度 → MED 预测 → 自适应算术编码 → 精确进制转换；解码后按原始尺寸放大即可作为模板图。
 */
#pragma once

#include <string>

#include "script/TemplateMatcher.h"

namespace pcp::script {

/**
 * @brief 把模板图片编码成文本。
 * @param image 模板图片。
 * @param minScore 与原图的最低匹配评分。
 * @param color 是否保留颜色（false 编码为灰度）。
 * @param referenceHeight 录制时内容区高度（像素），0 表示未知。
 * @return 编码后的文本。
 */
std::string encodeTemplateImage(
    const RgbaImage& image,
    double minScore = 0.82,
    bool color = false,
    int referenceHeight = 0
);

/**
 * @brief 把模板文本解码成原始尺寸的图片。
 * @param text 编码文本。
 * @param targetWidth 目标宽度，0 表示按录制尺寸还原。
 * @param targetHeight 目标高度，0 表示按录制尺寸还原。
 * @return 解码后的图片（灰度 + alpha 掩码）。
 * @throw std::invalid_argument 文本非法时抛出。
 */
RgbaImage decodeTemplateImage(const std::string& text, int targetWidth = 0, int targetHeight = 0);

/**
 * @brief 读取模板文本里记录的录制内容区高度。
 * @param text 编码文本。
 * @return 录制高度，旧格式或未知时返回 0。
 */
int templateReferenceHeight(const std::string& text);

/**
 * @brief 读取模板文本记录的原始像素尺寸。
 * @param text 编码文本。
 * @param width 输出宽度。
 * @param height 输出高度。
 * @return 读取成功返回 true。
 */
bool templateSize(const std::string& text, int* width, int* height);

/**
 * @brief 按模板匹配的口径计算原图与解码图的评分。
 * @param original 原图。
 * @param decoded 解码图，尺寸需与原图一致。
 * @param color 为 true 时比较颜色，否则只比较灰度。
 * @return 0 到 1 的评分。
 */
double templateSimilarity(const RgbaImage& original, const RgbaImage& decoded, bool color = false);

}  // namespace pcp::script
