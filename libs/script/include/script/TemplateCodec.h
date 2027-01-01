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

#include <atomic>
#include <cstdint>
#include <string>
#include <utility>
#include <vector>

#include "script/TemplateMatcher.h"

namespace pcp::script {

/**
 * @brief 视觉流程对外暴露的结构化状态码（与 Kotlin 侧 VisionStatusCode 保持一致）。
 */
enum class VisionStatusCode : int {
    OK = 0,
    SEARCH_INCOMPLETE = 1,
    INVALID_TEMPLATE = 2,
    DECODE_FAILED = 3,
    INVALID_ROI = 4,
    TEMPLATE_TOO_LARGE = 5,
    INVALID_FRAME = 6,
    CAPTURE_FAILED = 7,
    RATE_LIMITED = 8,
    SERVICE_UNAVAILABLE = 9,
    SECURE_WINDOW = 10,
    TIMEOUT = 11,
    CANCELLED = 12,
    NATIVE_ERROR = 13
};

/**
 * @brief 模板编码结果报告。
 */
struct TemplateEncodeReport {
    std::string text;
    double similarity = 0.0;
    bool achieved = false;
    int level = -1;
    int thumbWidth = 0;
    int thumbHeight = 0;
};

/**
 * @brief 单个候选尺寸的搜索诊断结果。
 */
struct ScaleSearchOutcome {
    int width = 0;
    int height = 0;
    double bestScore = -2.0;  ///< 实际最高分；未搜索该尺寸时为 -2
    bool complete = false;
    std::vector<PixelMatch> matches;
};

/**
 * @brief 批量多尺度搜索结果。
 */
struct MultiScaleSearchResult {
    VisionStatusCode status = VisionStatusCode::OK;
    std::vector<ScaleSearchOutcome> scales;
};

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
 * @brief 编码模板并返回重建质量报告。
 *
 * 始终返回可用文本；achieved 表示是否达到 minScore 质量目标。
 * 低质量结果由调用方明确提示，不再静默输出。
 */
TemplateEncodeReport encodeTemplateImageReport(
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
 * @brief 一次解析模板文本并读取宽、高和录制内容区高度。
 * @param text 编码文本。
 * @param width 输出宽度。
 * @param height 输出高度。
 * @param referenceHeight 输出录制高度（未知为 0）。
 * @return 头部合法返回 true。
 */
bool templateInfo(
    const std::string& text,
    int* width,
    int* height,
    int* referenceHeight
);

/**
 * @brief 按模板匹配的口径计算原图与解码图的评分。
 * @param original 原图。
 * @param decoded 解码图，尺寸需与原图一致。
 * @param color 为 true 时比较颜色，否则只比较灰度。
 * @return 0 到 1 的评分。
 */
double templateSimilarity(const RgbaImage& original, const RgbaImage& decoded, bool color = false);

/**
 * @brief 一次解码模板、一次预处理 ROI，执行多候选尺寸搜索。
 * @param templateText 模板编码文本。
 * @param roi 已裁剪的搜索区域像素。
 * @param candidateSizes 候选模板目标尺寸 (宽, 高) 列表。
 * @param color 是否比较颜色。
 * @param threshold 命中最低评分。
 * @param findAll 是否执行多目标搜索。
 * @param maxResults findAll 时单尺度最多返回的匹配数。
 * @param budgetMillis 剩余毫秒预算；<=0 表示不启用截止时间。
 * @param cancelFlag 可选的会话取消标志。
 * @param allScales 为 true 时穷举全部候选并保留跨尺度结果；默认 false 为分阶段顺序搜索，
 *        首个完整搜索且命中的尺度出现后即停止，其余备用尺度仅占位（bestScore=-2, complete=false）。
 * @return 结构化结果；所有尺寸都会在 scales 中占位，未搜索的尺寸 bestScore 为 -2。
 */
MultiScaleSearchResult searchMultiScale(
    const std::string& templateText,
    const RgbaImage& roi,
    const std::vector<std::pair<int, int>>& candidateSizes,
    bool color,
    double threshold,
    bool findAll,
    size_t maxResults,
    int64_t budgetMillis,
    const std::atomic<bool>* cancelFlag = nullptr,
    bool allScales = false
);

}  // namespace pcp::script
