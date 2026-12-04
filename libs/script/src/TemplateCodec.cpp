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
 * @file TemplateCodec.cpp
 * @brief 图片模板文本的编解码实现。
 */
#include "script/TemplateCodec.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <optional>
#include <stdexcept>
#include <vector>
#include <cstdio>
#include <cstdlib>
#include <functional>

namespace pcp::script {

namespace {

using Bytes = std::vector<std::uint8_t>;

/** 81 个安全 ASCII 字符，前四个同时用作格式版本。 */
const std::string kAlpha =
    "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz!$%&*+-./:<=>?@^_|~";

/** 可选的灰度级数。 */
const int kLevels[3] = {4, 8, 16};

/** 不透明判定阈值，与 TemplateMatcher 一致。 */
constexpr int kAlphaThreshold = 32;

/** 通道数量上限。 */
constexpr int kMaxChannels = 3;

/** 进制转换的分块基数：81^5 < 2^32。 */
constexpr std::uint64_t kDigitBase = 3486784401ull;

/** 录制高度的量化桶，索引 1..N 写入文本；不在表内用 255 加字面量。 */
const int kHeightBuckets[] = {600, 720, 800, 1080, 1200, 1440, 1600, 1920, 2160, 2400, 2560, 3200};

/**
 * @brief 灰度换算，与 TemplateMatcher::gray 一致。
 * @param p 0xAARRGGBB 像素。
 * @return 灰度值。
 */
int gray(std::uint32_t p) {
    return (int((p >> 16) & 255) * 299 + int((p >> 8) & 255) * 587 + int(p & 255) * 114) / 1000;
}

/**
 * @brief 取像素某个通道的值。
 * @param p 像素。
 * @param channel 0 为灰度（彩色时依次为红、绿、蓝）。
 * @param color 是否为彩色模式。
 * @return 通道值。
 */
int channelValue(std::uint32_t p, int channel, bool color) {
    if (!color) return gray(p);
    switch (channel) {
        case 0: return static_cast<int>((p >> 16) & 255u);
        case 1: return static_cast<int>((p >> 8) & 255u);
        default: return static_cast<int>(p & 255u);
    }
}

/** 自适应频率模型。 */
struct Model {
    std::vector<std::uint32_t> f;
    std::uint32_t tot;

    explicit Model(int n = 16) : f(n, 1), tot(n) {}

    void upd(int s) {
        f[s] += 24;
        tot += 24;
        if (tot > (1u << 14)) {
            tot = 0;
            for (auto& x : f) {
                x = (x + 1) / 2;
                tot += x;
            }
        }
    }
};

constexpr std::uint32_t H = 0x80000000u, Q1 = 0x40000000u, Q3 = 0xC0000000u;

/** 算术编码器。 */
struct Enc {
    std::uint32_t low = 0, high = 0xFFFFFFFFu;
    int pend = 0;
    std::vector<bool> bits;

    void put(int b) {
        bits.push_back(b);
        while (pend > 0) {
            bits.push_back(!b);
            --pend;
        }
    }

    void enc(Model& m, int s) {
        std::uint32_t lo = 0;
        for (int i = 0; i < s; i++) lo += m.f[i];
        std::uint32_t hi = lo + m.f[s];
        std::uint64_t r = std::uint64_t(high) - low + 1;
        high = low + std::uint32_t(r * hi / m.tot) - 1;
        low = low + std::uint32_t(r * lo / m.tot);
        for (;;) {
            if (high < H) put(0);
            else if (low >= H) {
                put(1);
                low -= H;
                high -= H;
            } else if (low >= Q1 && high < Q3) {
                ++pend;
                low -= Q1;
                high -= Q1;
            } else break;
            low <<= 1;
            high = (high << 1) | 1;
        }
        m.upd(s);
    }

    Bytes finish() {
        ++pend;
        put(low < Q1 ? 0 : 1);
        Bytes out((bits.size() + 7) / 8, 0);
        for (size_t i = 0; i < bits.size(); i++)
            if (bits[i]) out[i >> 3] |= 0x80 >> (i & 7);
        while (!out.empty() && out.back() == 0) out.pop_back();  // 解码端补 0
        return out;
    }
};

/** 算术解码器。 */
struct Dec {
    const std::uint8_t* d;
    size_t n, bp = 0;
    std::uint32_t low = 0, high = 0xFFFFFFFFu, code = 0;

    Dec(const std::uint8_t* p, size_t len) : d(p), n(len) {
        for (int i = 0; i < 32; i++) code = (code << 1) | bit();
    }

    int bit() {
        size_t by = bp >> 3;
        int b = by < n ? (d[by] >> (7 - (bp & 7))) & 1 : 0;
        ++bp;
        return b;
    }

    int dec(Model& m) {
        std::uint64_t r = std::uint64_t(high) - low + 1;
        std::uint64_t v = ((std::uint64_t(code) - low + 1) * m.tot - 1) / r;
        std::uint32_t cum = 0;
        int s = 0;
        while (cum + m.f[s] <= v) cum += m.f[s++];
        std::uint32_t lo = cum, hi = cum + m.f[s];
        high = low + std::uint32_t(r * hi / m.tot) - 1;
        low = low + std::uint32_t(r * lo / m.tot);
        for (;;) {
            if (high < H) {}
            else if (low >= H) {
                low -= H;
                high -= H;
                code -= H;
            } else if (low >= Q1 && high < Q3) {
                low -= Q1;
                high -= Q1;
                code -= Q1;
            } else break;
            low <<= 1;
            high = (high << 1) | 1;
            code = (code << 1) | bit();
        }
        m.upd(s);
        return s;
    }
};

/**
 * @brief 预测遍历（编码/解码共用），掩码外的像素直接跳过。
 */
template <class F>
std::vector<int> walk(int sw, int sh, int L, const std::vector<std::uint8_t>& mask, F f) {
    std::vector<int> q(size_t(sw) * sh), rs(size_t(sw) * sh, 0);
    auto cen = [&](int r) { return std::min(r, L - r); };
    for (int y = 0; y < sh; y++)
        for (int x = 0; x < sw; x++) {
            int i = y * sw + x;
            int a = x ? q[i - 1] : (y ? q[i - sw] : 0);
            int b = y ? q[i - sw] : a;
            int c = (x && y) ? q[i - sw - 1] : b;
            int pred = c >= std::max(a, b) ? std::min(a, b)
                     : c <= std::min(a, b) ? std::max(a, b)
                     : a + b - c;
            if (!mask[i]) {
                q[i] = pred;
                continue;
            }
            int s = (x ? cen(rs[i - 1]) : 0) + (y ? cen(rs[i - sw]) : 0);
            int ctx = s == 0 ? 0 : s <= 2 ? 1 : s <= 5 ? 2 : 3;
            q[i] = f(i, pred, ctx);
            rs[i] = ((q[i] - pred) % L + L) % L;
        }
    return q;
}

/**
 * @brief 按 81^5 分块把字节串转成 81 进制文本。
 */
std::string toText(const Bytes& bytes) {
    std::string out;
    std::vector<std::uint32_t> limbs;  // 小端 32 位
    for (std::uint8_t b : bytes) {
        std::uint64_t carry = b;
        for (auto& limb : limbs) {
            const std::uint64_t value = std::uint64_t(limb) * 256u + carry;
            limb = static_cast<std::uint32_t>(value & 0xFFFFFFFFu);
            carry = value >> 32;
        }
        if (carry) limbs.push_back(static_cast<std::uint32_t>(carry));
    }
    while (!limbs.empty()) {
        std::uint64_t rem = 0;
        for (size_t i = limbs.size(); i-- > 0;) {
            const std::uint64_t value = (rem << 32) | limbs[i];
            limbs[i] = static_cast<std::uint32_t>(value / kDigitBase);
            rem = value % kDigitBase;
        }
        while (!limbs.empty() && limbs.back() == 0) limbs.pop_back();
        for (int i = 0; i < 5; i++) {
            out += kAlpha[rem % 81];
            rem /= 81;
            if (limbs.empty() && rem == 0) break;
        }
    }
    std::reverse(out.begin(), out.end());
    return out;
}

/**
 * @brief 把 81 进制文本还原成字节串。
 */
Bytes fromText(const std::string& text) {
    std::vector<std::uint32_t> limbs;  // 小端，基数 81^5
    size_t index = 0;
    while (index < text.size()) {
        std::uint64_t chunk = 0;
        int count = 0;
        for (; count < 5 && index < text.size(); ++count, ++index) {
            const size_t pos = kAlpha.find(text[index]);
            if (pos == std::string::npos) throw std::invalid_argument("invalid template text");
            chunk = chunk * 81 + pos;
        }
        // 处理不足 5 位的最后一组：补乘权重
        std::uint64_t weight = 1;
        for (int i = 0; i < count; i++) weight *= 81;
        std::uint64_t value = chunk;
        for (auto& limb : limbs) {
            const std::uint64_t current = std::uint64_t(limb) * weight + value;
            limb = static_cast<std::uint32_t>(current & 0xFFFFFFFFu);
            value = current >> 32;
        }
        if (value) limbs.push_back(static_cast<std::uint32_t>(value));
    }
    Bytes out;
    while (!limbs.empty()) {
        std::uint32_t rem = 0;
        for (size_t i = limbs.size(); i-- > 0;) {
            const std::uint64_t value = (std::uint64_t(rem) << 32) | limbs[i];
            limbs[i] = static_cast<std::uint32_t>(value / 256u);
            rem = static_cast<std::uint32_t>(value % 256u);
        }
        while (!limbs.empty() && limbs.back() == 0) limbs.pop_back();
        out.push_back(static_cast<std::uint8_t>(rem));
    }
    std::reverse(out.begin(), out.end());
    return out;
}

void putVar(Bytes& o, int v) {
    while (v >= 128) {
        o.push_back(std::uint8_t((v & 127) | 128));
        v >>= 7;
    }
    o.push_back(std::uint8_t(v));
}

int getVar(const Bytes& b, size_t& p) {
    int v = 0, sh = 0;
    while (p < b.size() && (b[p] & 128)) {
        v |= (b[p++] & 127) << sh;
        sh += 7;
    }
    if (p >= b.size()) throw std::invalid_argument("truncated template text");
    return v | (b[p++] << sh);
}

/**
 * @brief 把录制高度压成 1 字节桶。
 */
void putReferenceHeight(Bytes& o, int height) {
    for (size_t i = 0; i < std::size(kHeightBuckets); i++) {
        if (kHeightBuckets[i] == height) {
            o.push_back(static_cast<std::uint8_t>(i + 1));
            return;
        }
    }
    if (height <= 0) {
        o.push_back(0);
        return;
    }
    o.push_back(255);
    putVar(o, height);
}

/**
 * @brief 读取录制高度。
 */
int readReferenceHeight(const Bytes& b, size_t& p) {
    if (p >= b.size()) throw std::invalid_argument("truncated template text");
    const int code = b[p++];
    if (code == 0) return 0;
    if (code == 255) return getVar(b, p);
    if (code > static_cast<int>(std::size(kHeightBuckets))) return 0;
    return kHeightBuckets[code - 1];
}

/** 分层图像：彩色时 3 个通道，灰度时 1 个。 */
struct Layers {
    int w = 0, h = 0;
    int channels = 1;
    std::array<std::vector<int>, kMaxChannels> v;
    std::vector<std::uint8_t> opaque;
    bool anyTransparent = false;
};

/**
 * @brief 把图像拆成 1 或 3 个通道。
 */
Layers toLayers(const RgbaImage& img, bool color) {
    Layers r;
    r.w = img.width;
    r.h = img.height;
    r.channels = color ? 3 : 1;
    const size_t count = size_t(r.w) * r.h;
    for (int c = 0; c < r.channels; c++) r.v[c].resize(count);
    r.opaque.resize(count);
    for (size_t i = 0; i < count; i++) {
        const std::uint32_t p = img.pixels[i];
        r.opaque[i] = ((p >> 24) & 255u) >= kAlphaThreshold;
        if (!r.opaque[i]) r.anyTransparent = true;
        for (int c = 0; c < r.channels; c++) r.v[c][i] = channelValue(p, c, color);
    }
    return r;
}

/** 缩略图：一次下采样，三种灰度级共用。 */
struct Thumb {
    int w = 0, h = 0;
    std::array<std::vector<double>, kMaxChannels> v;
    std::vector<std::uint8_t> mask;
};

/**
 * @brief 按最长边生成缩略图。
 */
Thumb makeThumb(const Layers& g, int side) {
    Thumb t;
    const double scale = std::min(1.0, double(side) / std::max(g.w, g.h));
    t.w = std::clamp(int(std::lround(g.w * scale)), 1, 64);
    t.h = std::clamp(int(std::lround(g.h * scale)), 1, 64);
    const size_t size = size_t(t.w) * t.h;
    for (int c = 0; c < g.channels; c++) t.v[c].assign(size, 0.0);
    t.mask.assign(size, 0);
    for (int sy = 0; sy < t.h; sy++)
        for (int sx = 0; sx < t.w; sx++) {
            const int y0 = sy * g.h / t.h;
            const int y1 = std::max(y0 + 1, (sy + 1) * g.h / t.h);
            const int x0 = sx * g.w / t.w;
            const int x1 = std::max(x0 + 1, (sx + 1) * g.w / t.w);
            std::array<double, kMaxChannels> sums{};
            int count = 0, total = 0;
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) {
                    ++total;
                    const size_t i = size_t(y) * g.w + x;
                    if (!g.opaque[i]) continue;
                    ++count;
                    for (int c = 0; c < g.channels; c++) sums[c] += g.v[c][i];
                }
            const size_t k = size_t(sy) * t.w + sx;
            if (count > 0 && count * 2 >= total) {
                t.mask[k] = 1;
                for (int c = 0; c < g.channels; c++) t.v[c][k] = sums[c] / count;
            }
        }
    if (!g.anyTransparent) std::fill(t.mask.begin(), t.mask.end(), 1);
    return t;
}

/**
 * @brief 把掩码按行程编码写入。
 */
void encodeMask(Enc& e, const std::vector<std::uint8_t>& mask) {
    Model valueModel(2);
    Model runModel(16);
    Model runExtra(64);
    size_t i = 0;
    while (i < mask.size()) {
        const std::uint8_t value = mask[i];
        size_t run = 1;
        while (i + run < mask.size() && mask[i + run] == value) ++run;
        if (std::getenv("PCP_MASK_DEBUG")) {
            std::fprintf(stderr, "[enc] run value=%d len=%zu\n", int(value), run);
        }
        e.enc(valueModel, value);
        const int shortRun = static_cast<int>(std::min<size_t>(run, 15));
        e.enc(runModel, shortRun);
        if (shortRun == 15) {
            size_t extra = run - 15;
            int chunk = 0;
            do {
                chunk = static_cast<int>(std::min<size_t>(extra, 63));
                e.enc(runExtra, chunk);
                extra -= static_cast<size_t>(chunk);
            } while (chunk == 63);
        }
        i += run;
    }
}

/**
 * @brief 读取行程编码的掩码。
 */
std::vector<std::uint8_t> decodeMask(Dec& d, size_t size) {
    const bool debug = std::getenv("PCP_MASK_DEBUG") != nullptr;
    Model valueModel(2);
    Model runModel(16);
    Model runExtra(64);
    std::vector<std::uint8_t> mask;
    mask.reserve(size);
    while (mask.size() < size) {
        const std::uint8_t value = static_cast<std::uint8_t>(d.dec(valueModel));
        size_t run = static_cast<size_t>(d.dec(runModel));
        if (run == 15) {
            for (;;) {
                const int chunk = d.dec(runExtra);
                run += static_cast<size_t>(chunk);
                if (chunk < 63) break;
            }
        }
        if (run == 0) run = 1;
        if (debug) std::fprintf(stderr, "[dec] run value=%d len=%zu size=%zu\n", int(value), run, mask.size());
        for (size_t i = 0; i < run && mask.size() < size; i++) mask.push_back(value);
    }
    return mask;
}

/**
 * @brief 把缩略图编码成带版本字符的文本。
 */
Thumb encodeThumb(
    const Thumb& t,
    int imageWidth,
    int imageHeight,
    int lvl,
    bool color,
    int referenceHeight,
    std::string* textOut) {
    const int L = kLevels[lvl];
    const int channels = color ? 3 : 1;
    const bool hasMask = std::find(t.mask.begin(), t.mask.end(), 0) != t.mask.end();

    std::array<int, kMaxChannels> lo{}, hi{};
    std::array<std::vector<int>, kMaxChannels> quantized;
    for (int c = 0; c < channels; c++) {
        int min = 255, max = 0;
        for (size_t i = 0; i < t.mask.size(); i++) {
            if (!t.mask[i]) continue;
            min = std::min(min, int(t.v[c][i]));
            max = std::max(max, int(std::lround(t.v[c][i])));
        }
        lo[c] = min;
        hi[c] = max;
        quantized[c].assign(t.mask.size(), 0);
        for (size_t i = 0; i < t.mask.size(); i++) {
            if (!t.mask[i]) continue;
            quantized[c][i] = max == min
                ? 0
                : std::clamp(int(std::lround((t.v[c][i] - min) * (L - 1.0) / (max - min))),
                             0, L - 1);
        }
    }

    Bytes payload;
    putVar(payload, imageWidth);
    putVar(payload, imageHeight);
    putReferenceHeight(payload, referenceHeight);
    payload.push_back(static_cast<std::uint8_t>((t.w - 1) | ((lvl & 3) << 6)));
    payload.push_back(static_cast<std::uint8_t>(t.h - 1));
    for (int c = 0; c < channels; c++) {
        payload.push_back(static_cast<std::uint8_t>(lo[c]));
        payload.push_back(static_cast<std::uint8_t>(hi[c]));
    }

    Enc e;
    if (hasMask) encodeMask(e, t.mask);
    for (int c = 0; c < channels; c++) {
        std::vector<Model> models(4, Model(L));
        walk(t.w, t.h, L, t.mask, [&](int i, int pred, int ctx) {
            e.enc(models[ctx], ((quantized[c][i] - pred) % L + L) % L);
            return quantized[c][i];
        });
    }
    const Bytes body = e.finish();
    payload.insert(payload.end(), body.begin(), body.end());

    // 版本字符：0 灰度无掩码 / 1 灰度带掩码 / 2 彩色无掩码 / 3 彩色带掩码
    const int version = (color ? 2 : 0) + (hasMask ? 1 : 0);
    *textOut = std::string(1, kAlpha[static_cast<size_t>(version)]) + toText(payload);

    // 返回量化再反量化后的缩略图，用于粗筛评分
    Thumb rebuilt;
    rebuilt.w = t.w;
    rebuilt.h = t.h;
    rebuilt.mask = t.mask;
    for (int c = 0; c < channels; c++) {
        rebuilt.v[c].resize(t.mask.size());
        for (size_t i = 0; i < t.mask.size(); i++) {
            rebuilt.v[c][i] = lo[c] + quantized[c][i] * (hi[c] - lo[c]) / double(L - 1);
        }
    }
    return rebuilt;
}

/**
 * @brief 模板文本头部。
 */
struct Header {
    int w = 0;
    int h = 0;
    int referenceHeight = 0;
    bool color = false;
    bool hasMask = false;
    int lvl = 0;
    int thumbWidth = 0;
    int thumbHeight = 0;
    size_t payloadOffset = 0;
};

/**
 * @brief 解析模板文本的版本字符与头部。
 */
std::optional<Header> readHeader(const std::string& text) {
    if (text.size() < 2) return std::nullopt;
    const size_t version = kAlpha.find(text[0]);
    if (version == std::string::npos || version > 3) return std::nullopt;
    try {
        const Bytes payload = fromText(text.substr(1));
        size_t p = 0;
        Header header;
        header.color = (version & 2) != 0;
        header.hasMask = (version & 1) != 0;
        header.w = getVar(payload, p);
        header.h = getVar(payload, p);
        header.referenceHeight = readReferenceHeight(payload, p);
        if (p + 2 > payload.size()) return std::nullopt;
        const int first = payload[p++];
        const int second = payload[p++];
        header.lvl = (first >> 6) & 3;
        header.thumbWidth = (first & 63) + 1;
        header.thumbHeight = second + 1;
        if (header.w <= 0 || header.h <= 0 || header.lvl > 2) return std::nullopt;
        header.payloadOffset = p;
        return header;
    } catch (...) {
        return std::nullopt;
    }
}

/**
 * @brief 把文本解码成原始（或指定）尺寸的分层图像。
 */
Layers decodeLayers(const std::string& text, int targetWidth, int targetHeight) {
    const auto header = readHeader(text);
    if (!header) throw std::invalid_argument("invalid template text");
    const Bytes payload = fromText(text.substr(1));
    const int channels = header->color ? 3 : 1;
    const int sw = header->thumbWidth;
    const int sh = header->thumbHeight;
    const int L = kLevels[header->lvl];
    size_t p = header->payloadOffset;

    std::array<int, kMaxChannels> lo{}, hi{};
    if (p + static_cast<size_t>(2 * channels) > payload.size()) {
        throw std::invalid_argument("invalid template text");
    }
    for (int c = 0; c < channels; c++) {
        lo[c] = payload[p++];
        hi[c] = payload[p++];
    }

    Dec d(payload.data() + p, payload.size() - p);
    std::vector<std::uint8_t> mask;
    if (header->hasMask) {
        mask = decodeMask(d, size_t(sw) * sh);
    } else {
        mask.assign(size_t(sw) * sh, 1);
    }

    std::array<std::vector<double>, kMaxChannels> thumb;
    for (int c = 0; c < channels; c++) {
        std::vector<Model> models(4, Model(L));
        auto q = walk(sw, sh, L, mask,
                      [&](int, int pred, int ctx) { return (pred + d.dec(models[ctx])) % L; });
        thumb[c].resize(q.size());
        for (size_t i = 0; i < q.size(); i++) {
            thumb[c][i] = lo[c] + q[i] * (hi[c] - lo[c]) / double(L - 1);
        }
    }

    Layers out;
    out.w = targetWidth > 0 ? targetWidth : header->w;
    out.h = targetHeight > 0 ? targetHeight : header->h;
    out.channels = channels;
    const size_t count = size_t(out.w) * out.h;
    for (int c = 0; c < channels; c++) out.v[c].resize(count);
    out.opaque.resize(count);
    for (int y = 0; y < out.h; y++) {
        const double fyValue = std::clamp((y + 0.5) * sh / out.h - 0.5, 0.0, sh - 1.0);
        const int y0 = int(fyValue);
        const int y1 = std::min(y0 + 1, sh - 1);
        const double fy = fyValue - y0;
        for (int x = 0; x < out.w; x++) {
            const double fxValue = std::clamp((x + 0.5) * sw / out.w - 0.5, 0.0, sw - 1.0);
            const int x0 = int(fxValue);
            const int x1 = std::min(x0 + 1, sw - 1);
            const double fx = fxValue - x0;
            const size_t i = size_t(y) * out.w + x;
            for (int c = 0; c < channels; c++) {
                const double t = (thumb[c][y0 * sw + x0] * (1 - fx) +
                                  thumb[c][y0 * sw + x1] * fx) * (1 - fy) +
                                 (thumb[c][y1 * sw + x0] * (1 - fx) +
                                  thumb[c][y1 * sw + x1] * fx) * fy;
                out.v[c][i] = std::clamp(int(std::lround(t)), 0, 255);
            }
            out.opaque[i] =
                mask[std::min(sh - 1, y * sh / out.h) * sw + std::min(sw - 1, x * sw / out.w)];
        }
    }
    return out;
}

/**
 * @brief 分层图像还原成 RGBA。
 */
RgbaImage toRgba(const Layers& g) {
    std::vector<std::uint32_t> pixels(g.v[0].size());
    for (size_t i = 0; i < pixels.size(); i++) {
        const int r = g.v[0][i];
        const int gr = g.channels > 1 ? g.v[1][i] : r;
        const int b = g.channels > 2 ? g.v[2][i] : r;
        pixels[i] = g.opaque[i]
            ? (0xFFu << 24) | (std::uint32_t(r) << 16) | (std::uint32_t(gr) << 8) | std::uint32_t(b)
            : 0u;
    }
    return RgbaImage(g.w, g.h, std::move(pixels));
}

/**
 * @brief 采样点集合，避免每次打分都重新遍历原图。
 */
struct Sampler {
    std::vector<size_t> offsets;
};

/**
 * @brief 按 TemplateMatcher 的规则在模板上构造采样点。
 * @param tmpl 模板图（解码结果），只在它的不透明像素上采样，与 prepare 一致。
 */
Sampler makeSampler(const Layers& tmpl) {
    Sampler sampler;
    size_t opaque = 0;
    for (auto v : tmpl.opaque) if (v) ++opaque;
    if (opaque == 0) return sampler;
    const int step = std::max(1, int(std::ceil(std::sqrt(double(opaque) / 2048.0))));
    sampler.offsets.reserve(std::min<size_t>(opaque, 4096));
    for (int y = 0; y < tmpl.h; y += step)
        for (int x = 0; x < tmpl.w; x += step) {
            const size_t i = size_t(y) * tmpl.w + x;
            if (tmpl.opaque[i]) sampler.offsets.push_back(i);
        }
    return sampler;
}

/**
 * @brief 与 TemplateMatcher::scoreAt 同口径的评分：在模板不透明处采样。
 * @param screen 屏幕图（原图）。
 * @param tmpl 模板图（解码结果）。
 */
double similarityAgainstTemplate(const Layers& screen, const Layers& tmpl) {
    if (screen.w != tmpl.w || screen.h != tmpl.h) return 0.0;
    const Sampler sampler = makeSampler(tmpl);
    if (sampler.offsets.empty()) return 0.0;
    const double count = static_cast<double>(sampler.offsets.size());

    std::array<double, 3> sx{}, sy{}, sxx{}, syy{}, sxy{};
    for (size_t i : sampler.offsets) {
        for (int c = 0; c < tmpl.channels; c++) {
            const size_t index = static_cast<size_t>(c);
            const double value = screen.v[c][i];
            const double target = tmpl.v[c][i];
            sx[index] += value;
            sxx[index] += value * value;
            sy[index] += target;
            syy[index] += target * target;
            sxy[index] += value * target;
        }
    }
    double numerator = 0, varianceX = 0, varianceY = 0;
    for (int c = 0; c < tmpl.channels; c++) {
        const size_t index = static_cast<size_t>(c);
        numerator += count * sxy[index] - sx[index] * sy[index];
        varianceX += count * sxx[index] - sx[index] * sx[index];
        varianceY += count * syy[index] - sy[index] * sy[index];
    }
    const double den = std::sqrt(std::max(0.0, varianceX) * std::max(0.0, varianceY));
    if (den < 1e-9) return std::fabs(sx[0] - sy[0]) < count * 8 ? 1.0 : 0.0;
    return numerator / den;
}

/**
 * @brief 用缩略图与降采样原图的粗略评分筛选候选。
 */
double thumbSimilarity(const Thumb& a, const Thumb& b) {
    double n = 0, sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
    for (size_t i = 0; i < a.mask.size(); i++) {
        if (!a.mask[i]) continue;
        for (size_t c = 0; c < a.v.size(); c++) {
            if (a.v[c].empty()) continue;
            const double ax = a.v[c][i];
            const double bx = b.v[c][i];
            n++;
            sx += ax;
            sy += bx;
            sxx += ax * ax;
            syy += bx * bx;
            sxy += ax * bx;
        }
    }
    const double den = std::sqrt((n * sxx - sx * sx) * (n * syy - sy * sy));
    if (den < 1e-9) return std::fabs(sx - sy) < n * 8 ? 1.0 : 0.0;
    return (n * sxy - sx * sy) / den;
}

}  // namespace

double templateSimilarity(const RgbaImage& original, const RgbaImage& decoded, bool color) {
    return similarityAgainstTemplate(toLayers(original, color), toLayers(decoded, color));
}

std::string encodeTemplateImage(
    const RgbaImage& image, double minScore, bool color, int referenceHeight) {
    if (image.width <= 0 || image.height <= 0 ||
        image.pixels.size() < static_cast<size_t>(image.width) * image.height) {
        throw std::invalid_argument("invalid template image");
    }
    const Layers original = toLayers(image, color);
    const int maxSide = std::min(64, std::max(original.w, original.h));

    std::string bestText;
    std::string fallbackText;
    double fallbackScore = -2.0;

    std::vector<Thumb> thumbs;
    for (int side = 4; side <= std::max(4, maxSide); side += 2) {
        thumbs.push_back(makeThumb(original, side));
    }

    for (int lvl = 0; lvl < 3; lvl++) {
        for (size_t index = 0; index < thumbs.size(); index++) {
            const Thumb& thumb = thumbs[index];
            std::string text;
            const Thumb rebuilt = encodeThumb(
                thumb, original.w, original.h, lvl, color, referenceHeight, &text);
            // 尺寸越大文本只会更长；已经比现有最优长就跳过后续档
            if (!bestText.empty() && text.size() > bestText.size()) break;

            const double coarse = thumbSimilarity(thumb, rebuilt);
            if (coarse < minScore - 0.02) continue;

            const Layers decoded = decodeLayers(text, 0, 0);
            const double score = similarityAgainstTemplate(original, decoded);
            if (std::getenv("PCP_CODEC_DEBUG")) {
                std::fprintf(stderr, "lvl=%d side=%d len=%zu coarse=%.4f score=%.4f best=%zu hash=%zu\n",
                             lvl, 4 + 2 * int(index), text.size(), coarse, score, bestText.size(),
                             std::hash<std::string>{}(text));
                std::fprintf(stderr, "  alt=%.4f sampler=%zu ach=%d bch=%d aw=%d ah=%d bw=%d bh=%d\n",
                             templateSimilarity(image, toRgba(decoded), color),
                             size_t(0), original.channels, decoded.channels,
                             original.w, original.h, decoded.w, decoded.h);
            }
            if (score > fallbackScore) {
                fallbackScore = score;
                fallbackText = text;
            }
            if (score >= minScore && (bestText.empty() || text.size() < bestText.size())) {
                bestText = text;
            }
        }
    }
    return bestText.empty() ? fallbackText : bestText;
}

RgbaImage decodeTemplateImage(const std::string& text, int targetWidth, int targetHeight) {
    return toRgba(decodeLayers(text, targetWidth, targetHeight));
}

int templateReferenceHeight(const std::string& text) {
    const auto header = readHeader(text);
    return header ? header->referenceHeight : 0;
}

bool templateSize(const std::string& text, int* width, int* height) {
    const auto header = readHeader(text);
    if (!header) return false;
    if (width) *width = header->w;
    if (height) *height = header->h;
    return true;
}

}  // namespace pcp::script
