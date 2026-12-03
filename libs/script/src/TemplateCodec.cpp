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
#include <stdexcept>
#include <vector>

namespace pcp::script {

namespace {

using Bytes = std::vector<std::uint8_t>;

/** 81 个安全 ASCII 字符。 */
const std::string kAlpha =
    "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz!$%&*+-./:<=>?@^_|~";

/** 可选的灰度级数。 */
const int kLevels[3] = {4, 8, 16};

/** 不透明判定阈值，与 TemplateMatcher 一致。 */
constexpr int kAlphaThreshold = 32;

/** 通道数量上限。 */
constexpr int kMaxChannels = 3;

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
 * @param sw 缩略图宽。
 * @param sh 缩略图高。
 * @param L 灰度级数。
 * @param mask 不透明掩码。
 * @param f 每个有效位置的回调，返回该位置的量化值。
 * @return 量化值数组。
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
 * @brief 字节串转 81 进制文本（对整个字节串做精确进制转换）。
 * @param b 字节串。
 * @return 文本。
 */
std::string toText(const Bytes& b) {
    const int R = int(kAlpha.size());
    std::string out;
    std::vector<int> v(b.begin(), b.end());
    while (!v.empty()) {
        int rem = 0;
        std::vector<int> nv;
        for (int x : v) {
            int cur = rem * 256 + x;
            int d = cur / R;
            rem = cur % R;
            if (!nv.empty() || d) nv.push_back(d);
        }
        out += kAlpha[rem];
        v.swap(nv);
    }
    std::reverse(out.begin(), out.end());
    return out;
}

/**
 * @brief 81 进制文本转字节串。
 * @param s 文本。
 * @return 字节串。
 */
Bytes fromText(const std::string& s) {
    const int R = int(kAlpha.size());
    std::vector<int> num;
    for (char ch : s) {
        size_t pos = kAlpha.find(ch);
        if (pos == std::string::npos) throw std::invalid_argument("invalid template text");
        int carry = int(pos);
        for (auto& limb : num) {
            int cur = limb * R + carry;
            limb = cur & 255;
            carry = cur >> 8;
        }
        while (carry) {
            num.push_back(carry & 255);
            carry >>= 8;
        }
    }
    return Bytes(num.rbegin(), num.rend());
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
 * @param img 图像。
 * @param color 是否保留颜色。
 * @return 分层图像。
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

/**
 * @brief 把文本解码成原始尺寸的分层图像。
 * @param txt 模板文本。
 * @return 分层图像。
 */
Layers decodeLayers(const std::string& txt) {
    Bytes b = fromText(txt);
    size_t p = 0;
    int w = getVar(b, p), h = getVar(b, p);
    if (p + 2 > b.size() || w <= 0 || h <= 0) throw std::invalid_argument("invalid template text");
    std::uint16_t pk = std::uint16_t(b[p] | (b[p + 1] << 8));
    p += 2;
    int sw = (pk & 63) + 1, sh = ((pk >> 6) & 63) + 1, L = kLevels[(pk >> 12) & 3];
    bool hasMask = (pk >> 14) & 1;
    bool color = (pk >> 15) & 1;
    const int channels = color ? 3 : 1;
    if (p + 2 * channels > b.size()) throw std::invalid_argument("invalid template text");

    std::array<int, kMaxChannels> lo{}, hi{};
    for (int c = 0; c < channels; c++) {
        lo[c] = b[p++];
        hi[c] = b[p++];
    }

    Dec d(b.data() + p, b.size() - p);
    std::vector<std::uint8_t> mask(size_t(sw) * sh, 1);
    if (hasMask) {
        std::vector<Model> MM(4, Model(2));
        for (int y = 0; y < sh; y++)
            for (int x = 0; x < sw; x++) {
                int i = y * sw + x;
                int ctx = (x ? mask[i - 1] : 1) + 2 * (y ? mask[i - sw] : 1);
                mask[i] = std::uint8_t(d.dec(MM[ctx]));
            }
    }

    std::array<std::vector<double>, kMaxChannels> sg;
    for (int c = 0; c < channels; c++) {
        std::vector<Model> M(4, Model(L));
        auto q = walk(sw, sh, L, mask,
                      [&](int, int pred, int ctx) { return (pred + d.dec(M[ctx])) % L; });
        sg[c].resize(q.size());
        for (size_t i = 0; i < q.size(); i++) {
            sg[c][i] = lo[c] + q[i] * (hi[c] - lo[c]) / double(L - 1);
        }
    }

    Layers out;
    out.w = w;
    out.h = h;
    out.channels = channels;
    const size_t count = size_t(w) * h;
    for (int c = 0; c < channels; c++) out.v[c].resize(count);
    out.opaque.resize(count);
    for (int y = 0; y < h; y++) {
        double fyValue = std::clamp((y + 0.5) * sh / h - 0.5, 0.0, sh - 1.0);
        int y0 = int(fyValue), y1 = std::min(y0 + 1, sh - 1);
        double fy = fyValue - y0;
        for (int x = 0; x < w; x++) {
            double fxValue = std::clamp((x + 0.5) * sw / w - 0.5, 0.0, sw - 1.0);
            int x0 = int(fxValue), x1 = std::min(x0 + 1, sw - 1);
            double fx = fxValue - x0;
            const size_t i = size_t(y) * w + x;
            for (int c = 0; c < channels; c++) {
                double t = (sg[c][y0 * sw + x0] * (1 - fx) + sg[c][y0 * sw + x1] * fx) * (1 - fy) +
                           (sg[c][y1 * sw + x0] * (1 - fx) + sg[c][y1 * sw + x1] * fx) * fy;
                out.v[c][i] = std::clamp(int(std::lround(t)), 0, 255);
            }
            out.opaque[i] = mask[std::min(sh - 1, y * sh / h) * sw + std::min(sw - 1, x * sw / w)];
        }
    }
    return out;
}

/**
 * @brief 分层图像还原成 RGBA。
 * @param g 分层图像。
 * @return 图像。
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
 * @brief 按指定尺寸与灰度级数编码一次。
 * @param g 分层图像。
 * @param side 缩略图最长边。
 * @param lvl 灰度级数下标。
 * @return 文本。
 */
std::string encodeAt(const Layers& g, int side, int lvl) {
    const int w = g.w, h = g.h, L = kLevels[lvl];
    const int channels = g.channels;
    double sc = std::min(1.0, double(side) / std::max(w, h));
    int sw = std::clamp(int(std::lround(w * sc)), 1, 64);
    int sh = std::clamp(int(std::lround(h * sc)), 1, 64);
    const size_t size = size_t(sw) * sh;

    std::vector<std::uint8_t> mask(size, 0);
    std::vector<int> counts(size, 0);
    std::array<std::vector<double>, kMaxChannels> sg;
    for (int c = 0; c < channels; c++) sg[c].assign(size, 0.0);
    for (int sy = 0; sy < sh; sy++)
        for (int sx = 0; sx < sw; sx++) {
            int y0 = sy * h / sh, y1 = std::max(y0 + 1, (sy + 1) * h / sh);
            int x0 = sx * w / sw, x1 = std::max(x0 + 1, (sx + 1) * w / sw);
            std::array<double, kMaxChannels> sums{};
            int cnt = 0, total = 0;
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) {
                    ++total;
                    const size_t i = size_t(y) * w + x;
                    if (!g.opaque[i]) continue;
                    ++cnt;
                    for (int c = 0; c < channels; c++) sums[c] += g.v[c][i];
                }
            const size_t k = size_t(sy) * sw + sx;
            if (cnt > 0 && cnt * 2 >= total) {
                mask[k] = 1;
                counts[k] = cnt;
                for (int c = 0; c < channels; c++) sg[c][k] = sums[c] / cnt;
            }
        }
    if (!g.anyTransparent) std::fill(mask.begin(), mask.end(), 1);
    if (std::find(mask.begin(), mask.end(), 1) == mask.end()) {
        throw std::invalid_argument("template has no opaque pixels");
    }

    std::array<int, kMaxChannels> lo{}, hi{};
    std::array<std::vector<int>, kMaxChannels> q0;
    for (int c = 0; c < channels; c++) {
        int min = 255, max = 0;
        for (size_t i = 0; i < size; i++) {
            if (!mask[i]) continue;
            min = std::min(min, int(sg[c][i]));
            max = std::max(max, int(std::lround(sg[c][i])));
        }
        lo[c] = min;
        hi[c] = max;
        q0[c].assign(size, 0);
        for (size_t i = 0; i < size; i++) {
            if (!mask[i]) continue;
            q0[c][i] = max == min
                ? 0
                : std::clamp(int(std::lround((sg[c][i] - min) * (L - 1.0) / (max - min))), 0, L - 1);
        }
    }

    Bytes out;
    putVar(out, w);
    putVar(out, h);
    std::uint16_t pk = std::uint16_t((sw - 1) | ((sh - 1) << 6) | (lvl << 12) |
                                     ((g.anyTransparent ? 1 : 0) << 14) |
                                     ((channels == 3 ? 1 : 0) << 15));
    out.push_back(std::uint8_t(pk & 255));
    out.push_back(std::uint8_t(pk >> 8));
    for (int c = 0; c < channels; c++) {
        out.push_back(std::uint8_t(lo[c]));
        out.push_back(std::uint8_t(hi[c]));
    }

    Enc e;
    if (g.anyTransparent) {
        std::vector<Model> MM(4, Model(2));
        for (int y = 0; y < sh; y++)
            for (int x = 0; x < sw; x++) {
                int i = y * sw + x;
                int ctx = (x ? mask[i - 1] : 1) + 2 * (y ? mask[i - sw] : 1);
                e.enc(MM[ctx], mask[i]);
            }
    }
    for (int c = 0; c < channels; c++) {
        std::vector<Model> M(4, Model(L));
        walk(sw, sh, L, mask, [&](int i, int pred, int ctx) {
            e.enc(M[ctx], ((q0[c][i] - pred) % L + L) % L);
            return q0[c][i];
        });
    }
    Bytes body = e.finish();
    out.insert(out.end(), body.begin(), body.end());
    return toText(out);
}

}  // namespace

double templateSimilarity(const RgbaImage& original, const RgbaImage& decoded, bool color) {
    const Layers a = toLayers(original, color);
    const Layers b = toLayers(decoded, color);
    if (a.w != b.w || a.h != b.h) return 0.0;

    const size_t limit = 2048;
    size_t opaque = 0;
    for (auto v : a.opaque) if (v) ++opaque;
    if (opaque == 0) return 0.0;
    const int step = std::max(1, int(std::ceil(std::sqrt(double(opaque) / double(limit)))));

    double n = 0, sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
    for (int y = 0; y < a.h; y += step) {
        for (int x = 0; x < a.w; x += step) {
            const size_t i = size_t(y) * a.w + x;
            if (!a.opaque[i]) continue;
            for (int c = 0; c < a.channels; c++) {
                const double ax = a.v[c][i], bx = b.v[c][i];
                n++;
                sx += ax;
                sy += bx;
                sxx += ax * ax;
                syy += bx * bx;
                sxy += ax * bx;
            }
        }
    }
    const double den = std::sqrt((n * sxx - sx * sx) * (n * syy - sy * sy));
    if (den < 1e-9) return std::fabs(sx - sy) < n * 8 ? 1.0 : 0.0;
    return (n * sxy - sx * sy) / den;
}

std::string encodeTemplateImage(const RgbaImage& image, double minScore, bool color) {
    if (image.width <= 0 || image.height <= 0 ||
        image.pixels.size() < static_cast<size_t>(image.width) * image.height) {
        throw std::invalid_argument("invalid template image");
    }
    const Layers g = toLayers(image, color);
    const int maxSide = std::min(64, std::max(g.w, g.h));

    std::string best, fallback;
    double fallbackScore = -2.0;
    for (int side = 4; side <= std::max(4, maxSide); side += 2)
        for (int lvl = 0; lvl < 3; lvl++) {
            const std::string text = encodeAt(g, side, lvl);
            const double score = templateSimilarity(image, decodeTemplateImage(text), color);
            if (score >= minScore && (best.empty() || text.size() < best.size())) best = text;
            if (score > fallbackScore) {
                fallbackScore = score;
                fallback = text;
            }
        }
    return best.empty() ? fallback : best;
}

RgbaImage decodeTemplateImage(const std::string& text) { return toRgba(decodeLayers(text)); }

}  // namespace pcp::script
