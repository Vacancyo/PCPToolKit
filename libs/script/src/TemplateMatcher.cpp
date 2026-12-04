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
 * @file TemplateMatcher.cpp
 * @brief 图像模板匹配实现。
 *
 * 该代码文件实现模板透明像素采样、粗粒度搜索、局部细化以及灰度归一化匹配评分。
 */
#include "script/TemplateMatcher.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <stdexcept>

namespace pcp::script {
namespace {

constexpr int kAlphaThreshold = 32;

}  // namespace

TemplateMatcher::Template TemplateMatcher::prepare(const RgbaImage& image, bool color) const {
    if (image.width <= 0 || image.height <= 0 ||
        image.pixels.size() < static_cast<size_t>(image.width) * image.height) {
        throw std::invalid_argument("Invalid template image");
    }

    size_t opaque = 0;
    for (std::uint32_t pixel : image.pixels) {
        if (((pixel >> 24) & 0xFFu) >= kAlphaThreshold) ++opaque;
    }
    if (opaque == 0) throw std::invalid_argument("Template has no opaque pixels");

    const size_t limit = std::max<size_t>(1, maxSamples_);
    const int step = std::max(
        1,
        static_cast<int>(std::ceil(std::sqrt(static_cast<double>(opaque) / limit)))
    );
    const int channels = color ? 3 : 1;
    std::vector<Sample> samples;
    samples.reserve(std::min(opaque, limit));
    for (int y = 0; y < image.height; y += step) {
        for (int x = 0; x < image.width; x += step) {
            const std::uint32_t pixel = image.at(x, y);
            if (((pixel >> 24) & 0xFFu) < kAlphaThreshold) continue;
            Sample sample;
            sample.x = x;
            sample.y = y;
            sample.gray = static_cast<double>(gray(pixel));
            sample.red = static_cast<double>((pixel >> 16) & 0xFFu);
            sample.green = static_cast<double>((pixel >> 8) & 0xFFu);
            sample.blue = static_cast<double>(pixel & 0xFFu);
            samples.push_back(sample);
        }
    }

    std::array<double, 3> sums{};
    std::array<double, 3> sumSquares{};
    for (const Sample& sample : samples) {
        const double values[3] = {sample.red, sample.green, sample.blue};
        for (int c = 0; c < channels; c++) {
            const double value = color ? values[c] : sample.gray;
            sums[static_cast<size_t>(c)] += value;
            sumSquares[static_cast<size_t>(c)] += value * value;
        }
    }
    return Template(image.width, image.height, std::move(samples), channels, sums, sumSquares);
}

std::optional<TemplateMatcher::SearchData> TemplateMatcher::prepareSearch(
    const RgbaImage& screen,
    const Template& image,
    const PixelRect* region,
    bool color
) const {
    const PixelRect area = region ? *region : PixelRect{0, 0, screen.width, screen.height};
    const int left = std::clamp(area.left, 0, screen.width);
    const int top = std::clamp(area.top, 0, screen.height);
    const int right = std::clamp(area.left + area.width, 0, screen.width);
    const int bottom = std::clamp(area.top + area.height, 0, screen.height);
    const int availableWidth = right - left;
    const int availableHeight = bottom - top;
    if (image.width() > availableWidth || image.height() > availableHeight) {
        return std::nullopt;
    }

    std::vector<int> screenGray(
        static_cast<size_t>(availableWidth) * availableHeight
    );
    for (int y = 0; y < availableHeight; ++y) {
        const size_t sourceOffset =
            static_cast<size_t>(top + y) * screen.width + left;
        const size_t targetOffset = static_cast<size_t>(y) * availableWidth;
        for (int x = 0; x < availableWidth; ++x) {
            screenGray[targetOffset + x] = gray(screen.pixels[sourceOffset + x]);
        }
    }

    std::vector<int> colorPlanes;
    if (color) {
        colorPlanes.resize(screenGray.size() * 3);
        for (int y = 0; y < availableHeight; ++y) {
            const size_t sourceOffset = static_cast<size_t>(top + y) * screen.width + left;
            const size_t targetOffset = static_cast<size_t>(y) * availableWidth;
            for (int x = 0; x < availableWidth; ++x) {
                const std::uint32_t pixel = screen.pixels[sourceOffset + x];
                colorPlanes[targetOffset + x] = static_cast<int>((pixel >> 16) & 0xFFu);
                colorPlanes[screenGray.size() + targetOffset + x] =
                    static_cast<int>((pixel >> 8) & 0xFFu);
                colorPlanes[screenGray.size() * 2 + targetOffset + x] =
                    static_cast<int>(pixel & 0xFFu);
            }
        }
    }

    const int positionsX = availableWidth - image.width() + 1;
    const int positionsY = availableHeight - image.height() + 1;
    const double candidates = static_cast<double>(positionsX) * positionsY;
    const size_t candidateLimit = std::max<size_t>(1, maxCandidates_);
    const int coarseStep = std::max(
        1,
        static_cast<int>(std::ceil(std::sqrt(candidates / candidateLimit)))
    );
    return SearchData{
        left,
        top,
        availableWidth,
        availableHeight,
        positionsX,
        positionsY,
        coarseStep,
        std::move(screenGray),
        std::move(colorPlanes)
    };
}

PixelMatch TemplateMatcher::refineMatch(
    const SearchData& search,
    const Template& image,
    int candidateX,
    int candidateY,
    double initialScore
) const {
    int bestX = candidateX;
    int bestY = candidateY;
    double bestScore = initialScore;
    if (search.coarseStep > 1) {
        const int refineLeft = std::max(0, candidateX - search.coarseStep);
        const int refineTop = std::max(0, candidateY - search.coarseStep);
        const int refineRight = std::min(
            search.positionsX - 1,
            candidateX + search.coarseStep
        );
        const int refineBottom = std::min(
            search.positionsY - 1,
            candidateY + search.coarseStep
        );
        for (int y = refineTop; y <= refineBottom; ++y) {
            for (int x = refineLeft; x <= refineRight; ++x) {
                const double score = scoreAt(search, image, x, y);
                if (score > bestScore) {
                    bestScore = score;
                    bestX = x;
                    bestY = y;
                }
            }
        }
    }
    return PixelMatch{
        search.left + bestX,
        search.top + bestY,
        image.width(),
        image.height(),
        bestScore
    };
}

std::optional<PixelMatch> TemplateMatcher::find(
    const RgbaImage& screen,
    const Template& image,
    const PixelRect* region,
    double threshold,
    bool color
) const {
    const auto prepared = prepareSearch(screen, image, region, color);
    if (!prepared) return std::nullopt;
    const SearchData& search = *prepared;

    int bestX = 0;
    int bestY = 0;
    double bestScore = -1.0;
    for (int y = 0; y < search.positionsY; y += search.coarseStep) {
        for (int x = 0; x < search.positionsX; x += search.coarseStep) {
            const double score = scoreAt(search, image, x, y);
            if (score > bestScore) {
                bestScore = score;
                bestX = x;
                bestY = y;
            }
        }
    }

    PixelMatch match = refineMatch(search, image, bestX, bestY, bestScore);
    if (match.score < threshold) return std::nullopt;
    return match;
}

std::vector<PixelMatch> TemplateMatcher::findAll(
    const RgbaImage& screen,
    const Template& image,
    const PixelRect* region,
    double threshold,
    size_t maxResults,
    bool color
) const {
    if (maxResults == 0) return {};
    const auto prepared = prepareSearch(screen, image, region, color);
    if (!prepared) return {};
    const SearchData& search = *prepared;

    struct Candidate {
        int x;
        int y;
        double score;
    };
    std::vector<Candidate> candidates;
    const double coarseFloor = std::max(0.0, threshold - 0.08);
    for (int y = 0; y < search.positionsY; y += search.coarseStep) {
        for (int x = 0; x < search.positionsX; x += search.coarseStep) {
            const double score = scoreAt(search, image, x, y);
            if (score >= coarseFloor) candidates.push_back(Candidate{x, y, score});
        }
    }
    std::sort(
        candidates.begin(),
        candidates.end(),
        [](const Candidate& left, const Candidate& right) {
            return left.score > right.score;
        }
    );

    const size_t refineLimit = std::min(
        candidates.size(),
        std::max<size_t>(128, maxResults * 12)
    );
    const double templateArea = static_cast<double>(image.width()) * image.height();
    std::vector<PixelMatch> matches;
    for (size_t i = 0; i < refineLimit && matches.size() < maxResults; ++i) {
        const Candidate& candidate = candidates[i];
        PixelMatch match = refineMatch(
            search,
            image,
            candidate.x,
            candidate.y,
            candidate.score
        );
        if (match.score < threshold) continue;
        const bool duplicate = std::any_of(
            matches.begin(),
            matches.end(),
            [&](const PixelMatch& existing) {
                const int overlapWidth = std::max(
                    0,
                    std::min(match.left + match.width, existing.left + existing.width) -
                        std::max(match.left, existing.left)
                );
                const int overlapHeight = std::max(
                    0,
                    std::min(match.top + match.height, existing.top + existing.height) -
                        std::max(match.top, existing.top)
                );
                return overlapWidth * overlapHeight > templateArea * 0.4;
            }
        );
        if (!duplicate) matches.push_back(match);
    }
    std::sort(
        matches.begin(),
        matches.end(),
        [](const PixelMatch& left, const PixelMatch& right) {
            return left.score > right.score;
        }
    );
    return matches;
}

double TemplateMatcher::scoreAt(
    const SearchData& search,
    const Template& image,
    int left,
    int top
) const {
    const double count = static_cast<double>(image.samples_.size());
    std::array<double, 3> sx{};
    std::array<double, 3> sy{};
    std::array<double, 3> sxx{};
    std::array<double, 3> syy{};
    std::array<double, 3> sxy{};
    const bool color = image.channels_ > 1;
    const size_t planeSize = search.gray.size();
    for (const Sample& sample : image.samples_) {
        const size_t offset =
            static_cast<size_t>(top + sample.y) * search.width + left + sample.x;
        if (!color) {
            const double value = search.gray[offset];
            sx[0] += value;
            sxx[0] += value * value;
            sy[0] += sample.gray;
            syy[0] += sample.gray * sample.gray;
            sxy[0] += value * sample.gray;
            continue;
        }
        const int screenValues[3] = {
            search.color[offset],
            search.color[planeSize + offset],
            search.color[planeSize * 2 + offset]
        };
        const double templateValues[3] = {sample.red, sample.green, sample.blue};
        for (int c = 0; c < 3; c++) {
            const double value = screenValues[c];
            const double target = templateValues[c];
            const size_t index = static_cast<size_t>(c);
            sx[index] += value;
            sxx[index] += value * value;
            sy[index] += target;
            syy[index] += target * target;
            sxy[index] += value * target;
        }
    }

    double numerator = 0.0;
    double varianceX = 0.0;
    double varianceY = 0.0;
    const int channels = color ? 3 : 1;
    for (int c = 0; c < channels; c++) {
        const size_t index = static_cast<size_t>(c);
        numerator += count * sxy[index] - sx[index] * sy[index];
        varianceX += count * sxx[index] - sx[index] * sx[index];
        varianceY += count * syy[index] - sy[index] * sy[index];
    }
    const double den = std::sqrt(std::max(0.0, varianceX) * std::max(0.0, varianceY));
    if (den < 1e-9) {
        return std::fabs(sx[0] - sy[0]) < count * 8 ? 1.0 : 0.0;
    }
    return numerator / den;
}

int TemplateMatcher::gray(std::uint32_t pixel) {
    const int red = static_cast<int>((pixel >> 16) & 0xFFu);
    const int green = static_cast<int>((pixel >> 8) & 0xFFu);
    const int blue = static_cast<int>(pixel & 0xFFu);
    return (red * 299 + green * 587 + blue * 114) / 1000;
}

}  // namespace pcp::script
