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
 * 该代码文件实现模板透明像素彩色采样、空间分散的粗搜索、局部细化以及稳健归一化匹配评分。
 */
#include "script/TemplateMatcher.h"

#include "script/VisionScore.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <stdexcept>

namespace pcp::script {
namespace {

constexpr int ALPHA_THRESHOLD = 32;
constexpr size_t TOP_COARSE_CANDIDATES = 16;
constexpr size_t MAX_REFINE_CANDIDATES = 256;

/**
 * @brief 生成覆盖末行/末列的粗搜索坐标序列。
 */
std::vector<int> axisPositions(int n, int step) {
    std::vector<int> out;
    if (n <= 0 || step <= 0) return out;
    for (int p = 0; p < n;) {
        out.push_back(p);
        if (step >= n - p) break;
        p += step;
    }
    if (out.back() != n - 1) out.push_back(n - 1);
    return out;
}

struct CoarseCandidate {
    int x;
    int y;
    double score;
};

bool controlStopped(SearchControl* control) {
    return control && control->stopped();
}

/**
 * @brief 判断两框重叠面积是否超过模板面积的一定比例。
 */
bool overlapsEnough(const PixelMatch& a, const PixelMatch& b, double templateArea) {
    const int overlapWidth = std::max(
        0,
        std::min(a.left + a.width, b.left + b.width) - std::max(a.left, b.left)
    );
    const int overlapHeight = std::max(
        0,
        std::min(a.top + a.height, b.top + b.height) - std::max(a.top, b.top)
    );
    return static_cast<double>(overlapWidth) * overlapHeight > templateArea * 0.4;
}

}  // namespace

TemplateMatcher::Template TemplateMatcher::prepare(const RgbaImage& image, bool color) const {
    if (image.width <= 0 || image.height <= 0) {
        throw std::invalid_argument("Invalid template image");
    }
    const size_t pixelCount = static_cast<size_t>(image.width) * image.height;
    if (image.pixels.size() < pixelCount) {
        throw std::invalid_argument("Invalid template image");
    }

    const std::vector<size_t> indices = stratifiedSampleIndices(
        pixelCount,
        [&](size_t i) { return ((image.pixels[i] >> 24) & 0xFFu) >= ALPHA_THRESHOLD; },
        sampleLimit
    );
    if (indices.empty()) throw std::invalid_argument("Template has no opaque pixels");

    const int channels = color ? 3 : 1;
    std::vector<Sample> samples;
    samples.reserve(indices.size());
    for (size_t offset : indices) {
        const std::uint32_t pixel = image.pixels[offset];
        Sample sample;
        sample.x = static_cast<int>(offset % static_cast<size_t>(image.width));
        sample.y = static_cast<int>(offset / static_cast<size_t>(image.width));
        sample.gray = static_cast<double>(gray(pixel));
        sample.red = static_cast<double>((pixel >> 16) & 0xFFu);
        sample.green = static_cast<double>((pixel >> 8) & 0xFFu);
        sample.blue = static_cast<double>(pixel & 0xFFu);
        samples.push_back(sample);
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

std::optional<TemplateMatcher::PreparedRegion> TemplateMatcher::prepareRegion(
    const RgbaImage& screen,
    const PixelRect* region,
    bool color,
    SearchControl* control
) const {
    if (screen.width <= 0 || screen.height <= 0) return std::nullopt;
    if (screen.pixels.size() < static_cast<size_t>(screen.width) * screen.height) {
        return std::nullopt;
    }
    const PixelRect area = region ? *region : PixelRect{0, 0, screen.width, screen.height};
    const auto clampInt = [](std::int64_t value, int low, int high) -> int {
        if (value < low) return low;
        if (value > high) return high;
        return static_cast<int>(value);
    };
    const int left = clampInt(area.left, 0, screen.width);
    const int top = clampInt(area.top, 0, screen.height);
    const int right = clampInt(
        static_cast<std::int64_t>(area.left) + area.width,
        0,
        screen.width
    );
    const int bottom = clampInt(
        static_cast<std::int64_t>(area.top) + area.height,
        0,
        screen.height
    );
    const int availableWidth = right - left;
    const int availableHeight = bottom - top;
    if (availableWidth <= 0 || availableHeight <= 0) return std::nullopt;

    if (controlStopped(control)) return std::nullopt;

    PreparedRegion prepared;
    prepared.left = left;
    prepared.top = top;
    prepared.width = availableWidth;
    prepared.height = availableHeight;
    const size_t planeSize =
        static_cast<size_t>(availableWidth) * static_cast<size_t>(availableHeight);
    if (color) {
        prepared.color.resize(planeSize * 3);
        for (int y = 0; y < availableHeight; ++y) {
            if ((y & 63) == 0 && controlStopped(control)) return std::nullopt;
            const size_t sourceOffset =
                static_cast<size_t>(top + y) * static_cast<size_t>(screen.width) +
                static_cast<size_t>(left);
            const size_t targetOffset = static_cast<size_t>(y) * static_cast<size_t>(availableWidth);
            for (int x = 0; x < availableWidth; ++x) {
                const std::uint32_t pixel = screen.pixels[sourceOffset + static_cast<size_t>(x)];
                prepared.color[targetOffset + static_cast<size_t>(x)] =
                    static_cast<std::uint8_t>((pixel >> 16) & 0xFFu);
                prepared.color[planeSize + targetOffset + static_cast<size_t>(x)] =
                    static_cast<std::uint8_t>((pixel >> 8) & 0xFFu);
                prepared.color[planeSize * 2 + targetOffset + static_cast<size_t>(x)] =
                    static_cast<std::uint8_t>(pixel & 0xFFu);
            }
        }
    } else {
        prepared.gray.resize(planeSize);
        for (int y = 0; y < availableHeight; ++y) {
            if ((y & 63) == 0 && controlStopped(control)) return std::nullopt;
            const size_t sourceOffset =
                static_cast<size_t>(top + y) * static_cast<size_t>(screen.width) +
                static_cast<size_t>(left);
            const size_t targetOffset = static_cast<size_t>(y) * static_cast<size_t>(availableWidth);
            for (int x = 0; x < availableWidth; ++x) {
                prepared.gray[targetOffset + static_cast<size_t>(x)] =
                    static_cast<std::uint8_t>(
                        gray(screen.pixels[sourceOffset + static_cast<size_t>(x)])
                    );
            }
        }
    }
    return prepared;
}

TemplateMatcher::SearchData TemplateMatcher::makeSearchData(
    const PreparedRegion& region,
    const Template& image
) const {
    SearchData search;
    search.region = &region;
    search.positionsX = region.width - image.width() + 1;
    search.positionsY = region.height - image.height() + 1;
    if (search.positionsX <= 0 || search.positionsY <= 0) {
        search.positionsX = 0;
        search.positionsY = 0;
        return search;
    }
    const double candidates =
        static_cast<double>(search.positionsX) * static_cast<double>(search.positionsY);
    const size_t candidateLimit = std::max<size_t>(1, maxCandidates);
    search.coarseStep = std::max(
        1,
        static_cast<int>(std::ceil(std::sqrt(candidates / static_cast<double>(candidateLimit))))
    );
    return search;
}

PixelMatch TemplateMatcher::refineMatch(
    const SearchData& search,
    const Template& image,
    int candidateX,
    int candidateY,
    double initialScore,
    SearchControl* control,
    bool* stopped
) const {
    int bestX = candidateX;
    int bestY = candidateY;
    double bestScore = initialScore;
    if (stopped) *stopped = false;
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
        size_t evalCounter = 0;
        for (int y = refineTop; y <= refineBottom; ++y) {
            for (int x = refineLeft; x <= refineRight; ++x) {
                if ((evalCounter++ & 63u) == 0 && controlStopped(control)) {
                    if (stopped) *stopped = true;
                    break;
                }
                const double score = scoreAt(search, image, x, y);
                if (score > bestScore) {
                    bestScore = score;
                    bestX = x;
                    bestY = y;
                }
            }
            if (stopped && *stopped) break;
        }
    }
    return PixelMatch{
        search.region->left + bestX,
        search.region->top + bestY,
        image.width(),
        image.height(),
        bestScore
    };
}

SearchResult TemplateMatcher::findBest(
    const PreparedRegion& region,
    const Template& image,
    double threshold,
    SearchControl* control
) const {
    SearchResult result;
    if (image.sampleCount() == 0 || image.width() > region.width ||
        image.height() > region.height) {
        return result;
    }
    const bool usesColor = image.channels() > 1;
    if (usesColor) {
        if (region.color.size() < static_cast<size_t>(region.width) * region.height * 3) {
            return result;
        }
    } else if (region.gray.size() < static_cast<size_t>(region.width) * region.height) {
        return result;
    }

    const SearchData search = makeSearchData(region, image);
    if (search.positionsX <= 0 || search.positionsY <= 0) return result;

    if (search.coarseStep == 1) {
        size_t evalCounter = 0;
        bool stopped = false;
        PixelMatch best{region.left, region.top, image.width(), image.height(), -1.0};
        bool hasBest = false;
        for (int y = 0; y < search.positionsY; ++y) {
            for (int x = 0; x < search.positionsX; ++x) {
                if ((evalCounter++ & 255u) == 0 && controlStopped(control)) {
                    stopped = true;
                    break;
                }
                const double score = scoreAt(search, image, x, y);
                if (score > result.bestScore) result.bestScore = score;
                if (!hasBest || score > best.score) {
                    best = PixelMatch{
                        region.left + x,
                        region.top + y,
                        image.width(),
                        image.height(),
                        score
                    };
                    hasBest = true;
                }
            }
            if (stopped) break;
        }
        if (stopped) {
            result.complete = false;
            result.timedOut = control && control->timedOut();
            result.cancelled = control && control->cancelled();
            return result;
        }
        if (hasBest && best.score >= threshold) result.matches.push_back(best);
        return result;
    }

    const std::vector<int> xs = axisPositions(search.positionsX, search.coarseStep);
    const std::vector<int> ys = axisPositions(search.positionsY, search.coarseStep);
    std::vector<CoarseCandidate> candidates;
    candidates.reserve(xs.size() * ys.size());
    size_t evalCounter = 0;
    bool stopped = false;
    for (int y : ys) {
        for (int x : xs) {
            if ((evalCounter++ & 255u) == 0 && controlStopped(control)) {
                stopped = true;
                break;
            }
            const double score = scoreAt(search, image, x, y);
            if (score > result.bestScore) result.bestScore = score;
            candidates.push_back(CoarseCandidate{x, y, score});
        }
        if (stopped) break;
    }
    if (stopped) {
        result.complete = false;
        result.timedOut = control && control->timedOut();
        result.cancelled = control && control->cancelled();
    }

    PixelMatch best{region.left, region.top, image.width(), image.height(), -1.0};
    bool hasBest = false;
    if (!stopped && !candidates.empty()) {
        std::sort(
            candidates.begin(),
            candidates.end(),
            [](const CoarseCandidate& a, const CoarseCandidate& b) { return a.score > b.score; }
        );
        std::vector<CoarseCandidate> selected;
        selected.reserve(TOP_COARSE_CANDIDATES);
        for (const CoarseCandidate& candidate : candidates) {
            bool dispersed = true;
            for (const CoarseCandidate& picked : selected) {
                if (std::abs(candidate.x - picked.x) < search.coarseStep &&
                    std::abs(candidate.y - picked.y) < search.coarseStep) {
                    dispersed = false;
                    break;
                }
            }
            if (!dispersed) continue;
            selected.push_back(candidate);
            if (selected.size() >= TOP_COARSE_CANDIDATES) break;
        }
        for (const CoarseCandidate& candidate : selected) {
            bool refineStopped = false;
            const PixelMatch match = refineMatch(
                search,
                image,
                candidate.x,
                candidate.y,
                candidate.score,
                control,
                &refineStopped
            );
            if (match.score > result.bestScore) result.bestScore = match.score;
            if (!hasBest || match.score > best.score) {
                best = match;
                hasBest = true;
            }
            if (refineStopped) {
                stopped = true;
                result.complete = false;
                result.timedOut = control && control->timedOut();
                result.cancelled = control && control->cancelled();
                break;
            }
        }
    }

    if (hasBest && best.score >= threshold) {
        result.matches.push_back(best);
    }
    return result;
}

SearchResult TemplateMatcher::findAllIn(
    const PreparedRegion& region,
    const Template& image,
    double threshold,
    size_t maxResults,
    SearchControl* control
) const {
    SearchResult result;
    if (maxResults == 0) return result;
    if (image.sampleCount() == 0 || image.width() > region.width ||
        image.height() > region.height) {
        return result;
    }
    const bool usesColor = image.channels() > 1;
    if (usesColor) {
        if (region.color.size() < static_cast<size_t>(region.width) * region.height * 3) {
            return result;
        }
    } else if (region.gray.size() < static_cast<size_t>(region.width) * region.height) {
        return result;
    }

    const SearchData search = makeSearchData(region, image);
    if (search.positionsX <= 0 || search.positionsY <= 0) return result;

    std::vector<PixelMatch> refined;
    if (search.coarseStep == 1) {
        size_t evalCounter = 0;
        bool stopped = false;
        for (int y = 0; y < search.positionsY; ++y) {
            for (int x = 0; x < search.positionsX; ++x) {
                if ((evalCounter++ & 255u) == 0 && controlStopped(control)) {
                    stopped = true;
                    break;
                }
                const double score = scoreAt(search, image, x, y);
                if (score > result.bestScore) result.bestScore = score;
                if (score >= threshold) {
                    refined.push_back(PixelMatch{
                        region.left + x,
                        region.top + y,
                        image.width(),
                        image.height(),
                        score
                    });
                }
            }
            if (stopped) break;
        }
        if (stopped) {
            result.complete = false;
            result.timedOut = control && control->timedOut();
            result.cancelled = control && control->cancelled();
            result.matches.clear();
            return result;
        }
    } else {
    const std::vector<int> xs = axisPositions(search.positionsX, search.coarseStep);
    const std::vector<int> ys = axisPositions(search.positionsY, search.coarseStep);
    std::vector<CoarseCandidate> coarse;
    coarse.reserve(xs.size() * ys.size());
    size_t evalCounter = 0;
    bool stopped = false;
    for (int y : ys) {
        for (int x : xs) {
            if ((evalCounter++ & 255u) == 0 && controlStopped(control)) {
                stopped = true;
                break;
            }
            const double score = scoreAt(search, image, x, y);
            if (score > result.bestScore) result.bestScore = score;
            coarse.push_back(CoarseCandidate{x, y, score});
        }
        if (stopped) break;
    }
    if (stopped) {
        result.complete = false;
        result.timedOut = control && control->timedOut();
        result.cancelled = control && control->cancelled();
        result.matches.clear();
        return result;
    }

    std::sort(
        coarse.begin(),
        coarse.end(),
        [](const CoarseCandidate& a, const CoarseCandidate& b) { return a.score > b.score; }
    );

        const size_t poolLimit = std::max<size_t>(
            MAX_REFINE_CANDIDATES,
            std::min<size_t>(1024, maxResults * 16)
        );
        std::vector<CoarseCandidate> selected;
        selected.reserve(std::min(coarse.size(), poolLimit));
        for (const CoarseCandidate& candidate : coarse) {
            bool dispersed = true;
            for (const CoarseCandidate& picked : selected) {
                if (std::abs(candidate.x - picked.x) < search.coarseStep &&
                    std::abs(candidate.y - picked.y) < search.coarseStep) {
                    dispersed = false;
                    break;
                }
            }
            if (!dispersed) continue;
            selected.push_back(candidate);
            if (selected.size() >= poolLimit) break;
        }
        for (const CoarseCandidate& candidate : selected) {
            bool refineStopped = false;
            const PixelMatch match = refineMatch(
                search,
                image,
                candidate.x,
                candidate.y,
                candidate.score,
                control,
                &refineStopped
            );
            if (match.score > result.bestScore) result.bestScore = match.score;
            if (match.score >= threshold) refined.push_back(match);
            if (refineStopped) {
                result.complete = false;
                result.timedOut = control && control->timedOut();
                result.cancelled = control && control->cancelled();
                break;
            }
        }
    }

    std::sort(
        refined.begin(),
        refined.end(),
        [](const PixelMatch& a, const PixelMatch& b) { return a.score > b.score; }
    );
    const double templateArea = static_cast<double>(image.width()) * image.height();
    for (const PixelMatch& match : refined) {
        bool duplicate = false;
        for (const PixelMatch& existing : result.matches) {
            if (overlapsEnough(match, existing, templateArea)) {
                duplicate = true;
                break;
            }
        }
        if (!duplicate) {
            result.matches.push_back(match);
            if (result.matches.size() >= maxResults) break;
        }
    }
    return result;
}

std::optional<PixelMatch> TemplateMatcher::find(
    const RgbaImage& screen,
    const Template& image,
    const PixelRect* region,
    double threshold,
    bool color
) const {
    // 模板准备时的通道数决定像素平面；忽略与之矛盾的 color 参数以保持旧调用兼容。
    const bool useColor = image.channels() > 1;
    (void)color;
    const auto prepared = prepareRegion(screen, region, useColor, nullptr);
    if (!prepared) return std::nullopt;
    const SearchResult result = findBest(*prepared, image, threshold, nullptr);
    if (!result.complete || result.matches.empty()) return std::nullopt;
    return result.matches.front();
}

std::vector<PixelMatch> TemplateMatcher::findAll(
    const RgbaImage& screen,
    const Template& image,
    const PixelRect* region,
    double threshold,
    size_t maxResults,
    bool color
) const {
    const bool useColor = image.channels() > 1;
    (void)color;
    const auto prepared = prepareRegion(screen, region, useColor, nullptr);
    if (!prepared) return {};
    return findAllIn(*prepared, image, threshold, maxResults, nullptr).matches;
}

double TemplateMatcher::scoreAt(
    const SearchData& search,
    const Template& image,
    int left,
    int top
) const {
    const double count = static_cast<double>(image.sampleList.size());
    std::array<double, 3> sx{};
    const std::array<double, 3>& sy = image.sampleSums;
    std::array<double, 3> sxx{};
    const std::array<double, 3>& syy = image.sampleSumSquares;
    std::array<double, 3> sxy{};
    const bool color = image.channelCount > 1;
    const PreparedRegion& region = *search.region;
    const size_t planeSize =
        static_cast<size_t>(region.width) * static_cast<size_t>(region.height);
    constexpr int SCREEN_CHANNELS = 3;
    double screenValues[SCREEN_CHANNELS] = {0.0, 0.0, 0.0};
    double templateValues[SCREEN_CHANNELS] = {0.0, 0.0, 0.0};
    for (const Sample& sample : image.sampleList) {
        const size_t offset =
            static_cast<size_t>(top + sample.y) * static_cast<size_t>(region.width) +
            static_cast<size_t>(left + sample.x);
        if (!color) {
            const double value = static_cast<double>(region.gray[offset]);
            sx[0] += value;
            sxx[0] += value * value;
            sxy[0] += value * sample.gray;
            continue;
        }
        screenValues[0] = region.color[offset];
        screenValues[1] = region.color[planeSize + offset];
        screenValues[2] = region.color[planeSize * 2 + offset];
        templateValues[0] = sample.red;
        templateValues[1] = sample.green;
        templateValues[2] = sample.blue;
        for (int c = 0; c < 3; c++) {
            const double value = screenValues[c];
            const double target = templateValues[c];
            const size_t index = static_cast<size_t>(c);
            sx[index] += value;
            sxx[index] += value * value;
            sxy[index] += value * target;
        }
    }
    return robustScore(count, image.channelCount, sx, sy, sxx, syy, sxy);
}

int TemplateMatcher::gray(std::uint32_t pixel) {
    const int red = static_cast<int>((pixel >> 16) & 0xFFu);
    const int green = static_cast<int>((pixel >> 8) & 0xFFu);
    const int blue = static_cast<int>(pixel & 0xFFu);
    return (red * 299 + green * 587 + blue * 114) / 1000;
}

}  // namespace pcp::script
