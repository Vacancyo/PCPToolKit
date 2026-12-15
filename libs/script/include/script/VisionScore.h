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
 * @file VisionScore.h
 * @brief 模板匹配与编码质量共用的评分及采样策略。
 *
 * 正常纹理使用零均值归一化互相关；低方差时比较全部通道的逐点误差，
 * 一侧平坦而另一侧有纹理时直接拒绝，避免纯色模板得出满分。
 */
#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace pcp::script {

/**
 * @brief 由累加统计量计算稳健相似度。
 * @param n 每个通道的采样点数。
 * @param channels 通道数量（1 或 3）。
 * @param sx 屏幕各通道之和。
 * @param sy 模板各通道之和。
 * @param sxx 屏幕各通道平方和。
 * @param syy 模板各通道平方和。
 * @param sxy 屏幕与模板各通道乘积和。
 * @return [-1, 1] 范围内的评分；统计无效时返回 -1。
 */
inline double robustScore(
    double n,
    int channels,
    const std::array<double, 3>& sx,
    const std::array<double, 3>& sy,
    const std::array<double, 3>& sxx,
    const std::array<double, 3>& syy,
    const std::array<double, 3>& sxy
) {
    if (n <= 0.0 || channels < 1 || channels > 3) return -1.0;
    double vx = 0.0;
    double vy = 0.0;
    double cov = 0.0;
    double err = 0.0;
    for (int c = 0; c < channels; ++c) {
        const size_t i = static_cast<size_t>(c);
        vx += std::max(0.0, sxx[i] - sx[i] * sx[i] / n);
        vy += std::max(0.0, syy[i] - sy[i] * sy[i] / n);
        cov += sxy[i] - sx[i] * sy[i] / n;
        err += std::max(0.0, sxx[i] + syy[i] - 2.0 * sxy[i]);
    }
    const double k = n * channels;
    constexpr double kFlatVariance = 4.0;  // 约 2 灰阶标准差，实验初值
    const bool flatX = vx / k < kFlatVariance;
    const bool flatY = vy / k < kFlatVariance;
    if (flatX != flatY) return 0.0;
    if (flatX && flatY) {
        const double rmse = std::sqrt(err / k);
        // 约 8 灰阶误差对应 0.82 的线性映射，实验初值。
        return std::clamp(1.0 - rmse / 45.0, 0.0, 1.0);
    }
    const double denominator = std::sqrt(vx * vy);
    const double score = denominator > 1e-12 ? cov / denominator : -1.0;
    return std::isfinite(score) ? std::clamp(score, -1.0, 1.0) : -1.0;
}

/**
 * @brief 在有效像素上按序号均匀分层采样。
 *
 * 两遍扫描：先统计满足条件的不透明像素数 N，再选择 k 个分层中点。
 * 采样点始终落在大图实际 width*height 范围内，不会因为固定原点网格而漏掉全部细线或边缘。
 * @param pixelCount 像素总数。
 * @param isOpaque 判断像素下标的回调。
 * @param maxSamples 最大采样点数。
 * @return 按像素序号升序排列的采样下标。
 */
template <class IsOpaque>
std::vector<size_t> stratifiedSampleIndices(
    size_t pixelCount,
    IsOpaque isOpaque,
    size_t maxSamples
) {
    const size_t limit = std::max<size_t>(1, maxSamples);
    std::uint64_t opaqueCount = 0;
    for (size_t i = 0; i < pixelCount; ++i) {
        if (isOpaque(i)) ++opaqueCount;
    }
    if (opaqueCount == 0) return {};
    const std::uint64_t k = std::min<std::uint64_t>(
        opaqueCount,
        static_cast<std::uint64_t>(limit)
    );
    std::vector<size_t> indices;
    indices.reserve(static_cast<size_t>(k));
    std::uint64_t j = 0;
    std::uint64_t rank = 0;
    for (size_t i = 0; i < pixelCount && j < k; ++i) {
        if (!isOpaque(i)) continue;
        const std::uint64_t target = ((2 * j + 1) * opaqueCount) / (2 * k);
        if (rank == target) {
            indices.push_back(i);
            ++j;
        }
        ++rank;
    }
    return indices;
}

}  // namespace pcp::script
