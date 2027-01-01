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
 * @file TemplateMatcher.h
 * @brief 图像模板匹配接口。
 *
 * 该代码文件声明 RGBA 图像、模板采样、匹配结果以及支持缩放和区域限制的模板匹配器。
 */
#pragma once

#include <array>
#include <cstdint>
#include <optional>
#include <vector>

#include "script/VisionControl.h"

namespace pcp::script {

/**
 * @brief RGBA 像素图像，每个像素按 0xAARRGGBB 存储。
 */
struct RgbaImage {

    /**
     * @brief 构造 RGBA 图像。
     * @param width 图像宽度。
     * @param height 图像高度。
     * @param pixels 像素数据。
     */
    RgbaImage(int width, int height, std::vector<std::uint32_t> pixels)
        : width(width), height(height), pixels(std::move(pixels)) {}

    /**
     * @brief 读取指定位置的像素。
     * @param x 横坐标。
     * @param y 纵坐标。
     * @return 该位置的 RGBA 像素。
     */
    std::uint32_t at(int x, int y) const {
        return pixels[static_cast<size_t>(y) * static_cast<size_t>(width) + static_cast<size_t>(x)];
    }

    int width;
    int height;
    std::vector<std::uint32_t> pixels;
};

/**
 * @brief 以像素为单位表示的矩形区域。
 */
struct PixelRect {
    int left;
    int top;
    int width;
    int height;
};

/**
 * @brief 模板匹配命中结果，包含位置、尺寸和评分。
 */
struct PixelMatch {
    int left;
    int top;
    int width;
    int height;
    double score;
};

/**
 * @brief 单次搜索的完整结果与诊断信息。
 */
struct SearchResult {
    std::vector<PixelMatch> matches;
    double bestScore = -1.0;  ///< 实际评估到的最高分；未搜索任何位置时为 -1
    bool complete = true;     ///< 是否完成整个候选搜索
    bool timedOut = false;
    bool cancelled = false;
};

/**
 * @brief 执行带采样和区域限制的模板匹配。
 */
class TemplateMatcher {
private:

    /**
     * @brief 模板中的一个采样点。
     */
    struct Sample {
        int x;
        int y;
        double gray;
        double red;
        double green;
        double blue;
    };

public:

    /**
     * @brief 预处理后的模板图像。
     */
    class Template {
    public:

        /**
         * @brief 获取模板宽度。
         * @return 模板宽度。
         */
        int width() const { return frameWidth; }

        /**
         * @brief 获取模板高度。
         * @return 模板高度。
         */
        int height() const { return frameHeight; }

        /**
         * @brief 获取通道数量（1 为灰度，3 为彩色）。
         */
        int channels() const { return channelCount; }

        /**
         * @brief 获取采样点数量。
         */
        size_t sampleCount() const { return sampleList.size(); }

    private:
        friend class TemplateMatcher;

        Template(
            int width,
            int height,
            std::vector<Sample> samples,
            int channels,
            std::array<double, 3> sums,
            std::array<double, 3> sumSquares
        )
            : frameWidth(width),
              frameHeight(height),
              sampleList(std::move(samples)),
              channelCount(channels),
              sampleSums(sums),
              sampleSumSquares(sumSquares) {}

        int frameWidth;
        int frameHeight;
        std::vector<Sample> sampleList;
        int channelCount = 1;
        std::array<double, 3> sampleSums{};
        std::array<double, 3> sampleSumSquares{};
    };

    /**
     * @brief 预处理后的搜索区域像素平面，可被多个模板尺度共享。
     */
    struct PreparedRegion {
        int left = 0;
        int top = 0;
        int width = 0;
        int height = 0;
        std::vector<std::uint8_t> gray;   ///< 灰度模式下的灰度平面
        std::vector<std::uint8_t> color;  ///< 彩色模式下按 R/G/B 平面展开的数据
    };

    /**
     * @brief 构造模板匹配器。
     * @param maxSamples 模板最多保留的采样点数量。
     * @param maxCandidates 粗搜索最多评估的候选位置数量。
     */
    explicit TemplateMatcher(
        size_t maxSamples = 2048,
        size_t maxCandidates = 60'000
    )
        : sampleLimit(maxSamples), maxCandidates(maxCandidates) {}

    /**
     * @brief 校验模板图像并按灰度或彩色生成采样数据。
     * @param image 模板图像。
     * @param color 是否保留颜色。
     * @return 可供匹配使用的预处理模板。
     */
    Template prepare(const RgbaImage& image, bool color) const;

    /**
     * @brief 预处理搜索区域，生成共享像素平面。
     * @param screen 待搜索图像。
     * @param region 可选的像素区域限制。
     * @param color 是否生成彩色平面。
     * @param control 可选的预算/取消控制。
     * @return 预处理区域，参数非法或中途停止时返回空。
     */
    std::optional<PreparedRegion> prepareRegion(
        const RgbaImage& screen,
        const PixelRect* region,
        bool color,
        SearchControl* control = nullptr
    ) const;

    /**
     * @brief 在已预处理的区域中查找单目标最高分结果。
     * @param region 预处理后的搜索区域。
     * @param image 预处理后的模板。
     * @param threshold 命中所需的最低评分。
     * @param control 可选的预算/取消控制。
     * @return 搜索成功时 matches 最多包含一项，bestScore 为实际最高分。
     */
    SearchResult findBest(
        const PreparedRegion& region,
        const Template& image,
        double threshold = 0.82,
        SearchControl* control = nullptr
    ) const;

    /**
     * @brief 在已预处理的区域中查找全部达到阈值的非重叠匹配。
     */
    SearchResult findAllIn(
        const PreparedRegion& region,
        const Template& image,
        double threshold = 0.82,
        size_t maxResults = 64,
        SearchControl* control = nullptr
    ) const;

    /**
     * @brief 在屏幕图像中查找模板。
     * @param screen 待搜索的屏幕图像。
     * @param image 预处理后的模板图像。
     * @param region 可选的像素区域限制。
     * @param threshold 命中所需的最低评分。
     * @return 命中时返回匹配结果，否则返回空。
     */
    std::optional<PixelMatch> find(
        const RgbaImage& screen,
        const Template& image,
        const PixelRect* region = nullptr,
        double threshold = 0.82,
        bool color = false
    ) const;

    /**
     * @brief 查找区域内所有达到阈值的非重叠匹配。
     * @param screen 待搜索的屏幕图像。
     * @param image 预处理后的模板图像。
     * @param region 可选的像素区域限制。
     * @param threshold 命中所需的最低评分。
     * @param maxResults 最多返回的匹配数量。
     * @return 按评分从高到低排列的匹配结果。
     */
    std::vector<PixelMatch> findAll(
        const RgbaImage& screen,
        const Template& image,
        const PixelRect* region = nullptr,
        double threshold = 0.82,
        size_t maxResults = 64,
        bool color = false
    ) const;

private:

    /**
     * @brief 单次模板搜索共用的候选网格。
     */
    struct SearchData {
        const PreparedRegion* region = nullptr;
        int positionsX = 0;
        int positionsY = 0;
        int coarseStep = 1;
    };

    /**
     * @brief 为给定模板构造候选网格。
     */
    SearchData makeSearchData(
        const PreparedRegion& region,
        const Template& image
    ) const;

    /**
     * @brief 在粗候选位置附近进行局部细化。
     */
    PixelMatch refineMatch(
        const SearchData& search,
        const Template& image,
        int candidateX,
        int candidateY,
        double initialScore,
        SearchControl* control,
        bool* stopped
    ) const;

    /**
     * @brief 计算模板在指定屏幕位置的稳健评分。
     * @param search 搜索网格。
     * @param image 预处理后的模板图像。
     * @param left 候选位置在区域内的横坐标。
     * @param top 候选位置在区域内的纵坐标。
     * @return 匹配评分。
     */
    double scoreAt(
        const SearchData& search,
        const Template& image,
        int left,
        int top
    ) const;

    /**
     * @brief 把 RGBA 像素转换为灰度值。
     * @param pixel RGBA 像素。
     * @return 灰度值。
     */
    static int gray(std::uint32_t pixel);

    size_t sampleLimit;
    size_t maxCandidates;
};

}  // namespace pcp::script
