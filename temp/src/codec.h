/**
 * PCP ToolKit — temp 调试工具
 *
 * @file codec.h
 * @brief 图片模板文本编解码。
 *
 * 思路与 temp/test.cpp 一致：转灰度 → 枚举候选尺寸（最长边 4..64）与灰度级数（4/8/16）
 * → MED 预测 + 自适应算术编码 → 81 进制文本；解码后按原始尺寸双线性放大，
 * 再用与 PCP TemplateMatcher 相同的归一化相关评分挑出"仍能匹配"的最短文本。
 *
 * 与 PCP 的关系：评分公式、灰度公式、透明阈值、采样步长都照抄
 * libs/script/src/TemplateMatcher.cpp，保证这里量出的分数与脚本里的命中分数同口径。
 */
#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <stdexcept>
#include <string>
#include <vector>

#include "image_io.h"

namespace pcpimg {

namespace detail {

using Bytes = std::vector<std::uint8_t>;

/** 81 个安全 ASCII 字符。 */
inline const std::string kAlpha =
    "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz!$%&*+-./:<=>?@^_|~";

/** 可选的灰度级数。 */
inline const int kLevels[3] = {4, 8, 16};

/** 不透明判定阈值，与 TemplateMatcher 一致。 */
constexpr int kAlphaThreshold = 32;

/**
 * @brief 灰度换算，与 TemplateMatcher::gray 一致。
 * @param p 0xAARRGGBB 像素。
 * @return 灰度值。
 */
inline int gray(std::uint32_t p) {
    return (int((p >> 16) & 255) * 299 + int((p >> 8) & 255) * 587 + int(p & 255) * 114) / 1000;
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
inline std::string toText(const Bytes& b) {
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
inline Bytes fromText(const std::string& s) {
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

inline void putVar(Bytes& o, int v) {
    while (v >= 128) {
        o.push_back(std::uint8_t((v & 127) | 128));
        v >>= 7;
    }
    o.push_back(std::uint8_t(v));
}

inline int getVar(const Bytes& b, size_t& p) {
    int v = 0, sh = 0;
    while (p < b.size() && (b[p] & 128)) {
        v |= (b[p++] & 127) << sh;
        sh += 7;
    }
    if (p >= b.size()) throw std::invalid_argument("truncated template text");
    return v | (b[p++] << sh);
}

/** 灰度图，附带原始尺寸与不透明掩码。 */
struct Gray {
    int w = 0, h = 0;
    std::vector<int> g;
    std::vector<std::uint8_t> opaque;
    bool anyTransparent = false;
};

/**
 * @brief 把 RGBA 图像转成灰度图。
 * @param img 图像。
 * @return 灰度图。
 */
inline Gray toGray(const Rgba& img) {
    Gray r;
    r.w = img.w;
    r.h = img.h;
    r.g.resize(size_t(r.w) * r.h);
    r.opaque.resize(r.g.size());
    for (size_t i = 0; i < r.g.size(); i++) {
        std::uint32_t p = img.px[i];
        r.opaque[i] = ((p >> 24) & 255u) >= kAlphaThreshold;
        r.g[i] = gray(p);
        if (!r.opaque[i]) r.anyTransparent = true;
    }
    return r;
}

/**
 * @brief 把文本解码成原始尺寸的灰度图。
 * @param txt 模板文本。
 * @return 灰度图。
 */
inline Gray decodeGray(const std::string& txt) {
    Bytes b = fromText(txt);
    size_t p = 0;
    int w = getVar(b, p), h = getVar(b, p);
    if (p + 4 > b.size() || w <= 0 || h <= 0) throw std::invalid_argument("invalid template text");
    std::uint16_t pk = std::uint16_t(b[p] | (b[p + 1] << 8));
    p += 2;
    int sw = (pk & 63) + 1, sh = ((pk >> 6) & 63) + 1, L = kLevels[(pk >> 12) & 3];
    bool hasMask = (pk >> 14) & 1;
    int lo = b[p++], hi = b[p++];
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
    std::vector<Model> M(4, Model(L));
    auto q = walk(sw, sh, L, mask,
                  [&](int, int pred, int ctx) { return (pred + d.dec(M[ctx])) % L; });

    std::vector<double> sg(q.size());
    for (size_t i = 0; i < q.size(); i++) sg[i] = lo + q[i] * (hi - lo) / double(L - 1);

    Gray out;
    out.w = w;
    out.h = h;
    out.g.resize(size_t(w) * h);
    out.opaque.resize(out.g.size());
    for (int y = 0; y < h; y++) {
        double v = std::clamp((y + 0.5) * sh / h - 0.5, 0.0, sh - 1.0);
        int y0 = int(v), y1 = std::min(y0 + 1, sh - 1);
        double fy = v - y0;
        for (int x = 0; x < w; x++) {
            double u = std::clamp((x + 0.5) * sw / w - 0.5, 0.0, sw - 1.0);
            int x0 = int(u), x1 = std::min(x0 + 1, sw - 1);
            double fx = u - x0;
            double t = (sg[y0 * sw + x0] * (1 - fx) + sg[y0 * sw + x1] * fx) * (1 - fy) +
                       (sg[y1 * sw + x0] * (1 - fx) + sg[y1 * sw + x1] * fx) * fy;
            size_t i = size_t(y) * w + x;
            out.g[i] = std::clamp(int(std::lround(t)), 0, 255);
            out.opaque[i] = mask[std::min(sh - 1, y * sh / h) * sw + std::min(sw - 1, x * sw / w)];
        }
    }
    return out;
}

}  // namespace detail

/**
 * @brief 按 PCP TemplateMatcher 的口径计算两幅灰度图的归一化相关评分。
 *
 * 采样方式与 TemplateMatcher::prepare 相同：只取 a 的不透明像素，按步长抽到约 2048 个点，
 * 评分公式与 scoreAt 相同。
 *
 * @param a 模板（原图）。
 * @param b 待比较图（解码结果）。
 * @return 0 到 1 的评分。
 */
inline double similarity(const detail::Gray& a, const detail::Gray& b) {
    const size_t limit = 2048;
    size_t opaque = 0;
    for (auto v : a.opaque) if (v) ++opaque;
    if (opaque == 0) return 0.0;
    const int step = std::max(1, int(std::ceil(std::sqrt(double(opaque) / double(limit)))));

    double n = 0, sa = 0, sb = 0, saa = 0, sbb = 0, sab = 0;
    for (int y = 0; y < a.h; y += step) {
        for (int x = 0; x < a.w; x += step) {
            const size_t i = size_t(y) * a.w + x;
            if (!a.opaque[i]) continue;
            const double ax = a.g[i], bx = b.g[i];
            n++;
            sa += ax;
            sb += bx;
            saa += ax * ax;
            sbb += bx * bx;
            sab += ax * bx;
        }
    }
    const double den = std::sqrt((n * saa - sa * sa) * (n * sbb - sb * sb));
    if (den < 1e-9) return std::fabs(sa - sb) < n * 8 ? 1.0 : 0.0;  // 纯色模板
    return (n * sab - sa * sb) / den;
}

/**
 * @brief 把灰度图还原成 RGBA（灰度 + alpha 掩码）。
 * @param g 灰度图。
 * @return 图像。
 */
inline Rgba toRgba(const detail::Gray& g) {
    Rgba img;
    img.w = g.w;
    img.h = g.h;
    img.px.resize(g.g.size());
    for (size_t i = 0; i < g.g.size(); i++) {
        std::uint32_t v = std::uint32_t(g.g[i]);
        img.px[i] = g.opaque[i] ? (0xFFu << 24) | (v << 16) | (v << 8) | v : 0u;
    }
    return img;
}

/**
 * @brief 一个候选的编码结果。
 */
struct Candidate {
    std::string text;   ///< 文本
    int side = 0;       ///< 最长边尺寸
    int levels = 0;     ///< 灰度级数
    double score = 0.0; ///< 与原图的评分
    size_t bytes = 0;   ///< 文本长度
};

/**
 * @brief 用指定尺寸与灰度级数编码一次。
 * @param g 灰度图。
 * @param side 缩略图最长边。
 * @param lvl 灰度级数下标（0/1/2）。
 * @return 候选结果。
 */
inline Candidate encodeAt(const detail::Gray& g, int side, int lvl) {
    using namespace detail;
    const int w = g.w, h = g.h, L = kLevels[lvl];
    double sc = std::min(1.0, double(side) / std::max(w, h));
    int sw = std::clamp(int(std::lround(w * sc)), 1, 64);
    int sh = std::clamp(int(std::lround(h * sc)), 1, 64);
    std::vector<double> sg(size_t(sw) * sh, 0.0);
    std::vector<std::uint8_t> mask(sg.size(), 0);
    for (int sy = 0; sy < sh; sy++)
        for (int sx = 0; sx < sw; sx++) {
            int y0 = sy * h / sh, y1 = std::max(y0 + 1, (sy + 1) * h / sh);
            int x0 = sx * w / sw, x1 = std::max(x0 + 1, (sx + 1) * w / sw);
            double sum = 0;
            int cnt = 0, total = 0;
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) {
                    ++total;
                    size_t i = size_t(y) * w + x;
                    if (g.opaque[i]) {
                        sum += g.g[i];
                        ++cnt;
                    }
                }
            size_t k = size_t(sy) * sw + sx;
            if (cnt > 0 && cnt * 2 >= total) {
                mask[k] = 1;
                sg[k] = sum / cnt;
            }
        }
    if (!g.anyTransparent) std::fill(mask.begin(), mask.end(), 1);
    int lo = 255, hi = 0;
    for (size_t i = 0; i < sg.size(); i++)
        if (mask[i]) {
            lo = std::min(lo, int(sg[i]));
            hi = std::max(hi, int(std::lround(sg[i])));
        }
    if (lo > hi) throw std::invalid_argument("template has no opaque pixels");

    std::vector<int> q0(sg.size(), 0);
    for (size_t i = 0; i < sg.size(); i++)
        if (mask[i])
            q0[i] = hi == lo ? 0
                             : std::clamp(int(std::lround((sg[i] - lo) * (L - 1.0) / (hi - lo))),
                                          0, L - 1);

    Bytes out;
    putVar(out, w);
    putVar(out, h);
    std::uint16_t pk = std::uint16_t((sw - 1) | ((sh - 1) << 6) | (lvl << 12) |
                                     ((g.anyTransparent ? 1 : 0) << 14));
    out.push_back(std::uint8_t(pk & 255));
    out.push_back(std::uint8_t(pk >> 8));
    out.push_back(std::uint8_t(lo));
    out.push_back(std::uint8_t(hi));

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
    std::vector<Model> M(4, Model(L));
    walk(sw, sh, L, mask, [&](int i, int pred, int ctx) {
        e.enc(M[ctx], ((q0[i] - pred) % L + L) % L);
        return q0[i];
    });
    Bytes body = e.finish();
    out.insert(out.end(), body.begin(), body.end());

    Candidate c;
    c.text = toText(out);
    c.side = std::max(sw, sh);
    c.levels = L;
    c.bytes = c.text.size();
    c.score = similarity(g, decodeGray(c.text));
    return c;
}

/**
 * @brief 压缩模板：在满足评分阈值的候选里选文本最短的一个。
 * @param img 原图。
 * @param minScore 评分阈值。
 * @param trace 可选：记录每个候选的统计。
 * @return 选中的候选。
 */
inline Candidate encodeTemplate(const Rgba& img,
                                double minScore = 0.82,
                                std::vector<Candidate>* trace = nullptr) {
    if (img.w <= 0 || img.h <= 0 || img.px.size() < size_t(img.w) * img.h) {
        throw std::invalid_argument("invalid template image");
    }
    const detail::Gray g = detail::toGray(img);
    const int maxSide = std::min(64, std::max(g.w, g.h));

    Candidate best;
    Candidate fallback;
    for (int side = 4; side <= std::max(4, maxSide); side += 2)
        for (int lvl = 0; lvl < 3; lvl++) {
            Candidate c = encodeAt(g, side, lvl);
            if (trace) trace->push_back(c);
            if (c.score >= minScore && (best.text.empty() || c.bytes < best.bytes)) best = c;
            if (c.score > fallback.score) fallback = c;
        }
    if (!best.text.empty()) return best;
    return fallback;  // 没有候选达标时给出评分最高的
}

/**
 * @brief 解码模板文本并还原为原始尺寸图像。
 * @param text 模板文本。
 * @return 图像（灰度 + alpha 掩码）。
 */
inline Rgba decodeTemplate(const std::string& text) {
    return toRgba(detail::decodeGray(text));
}

}  // namespace pcpimg
