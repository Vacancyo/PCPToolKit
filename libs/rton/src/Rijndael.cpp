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
 * @file Rijndael.cpp
 * @brief 可变分组 Rijndael 密码实现。
 *
 * 该代码文件实现 Rijndael S 盒初始化、密钥扩展、行移位、列混合以及分组加密和解密。
 */
#include "rton/Rijndael.h"

#include <cstring>
#include <stdexcept>

#include "common/I18n.h"

namespace pcp::rton {

std::uint8_t Rijndael::sBox[256];
std::uint8_t Rijndael::inverseSBox[256];
bool Rijndael::tablesReady = false;

std::uint8_t Rijndael::xtime(std::uint8_t x) { return static_cast<std::uint8_t>((x << 1) ^ ((x & 0x80) ? 0x1B : 0)); }

std::uint8_t Rijndael::mul(std::uint8_t a, std::uint8_t b) {
    std::uint8_t p = 0;
    while (b) { if (b & 1) p ^= a; a = xtime(a); b >>= 1; }
    return p;
}

void Rijndael::initTables() {
    if (tablesReady) return;
    for (int i = 0; i < 256; i++) {
        std::uint8_t x = 0;  // x = i 在 GF（2^8） 中的乘法逆元。0 的逆元定义为 0
        if (i) { for (int c = 1; c < 256; c++) if (mul(static_cast<std::uint8_t>(i), static_cast<std::uint8_t>(c)) == 1) { x = static_cast<std::uint8_t>(c); break; } }
        std::uint8_t s = x;  // 仿射变换
        for (int k = 1; k <= 4; k++) s ^= static_cast<std::uint8_t>((x << k) | (x >> (8 - k)));
        s ^= 0x63;
        sBox[i] = s; inverseSBox[s] = static_cast<std::uint8_t>(i);
    }
    tablesReady = true;
}

Rijndael::Rijndael(const std::uint8_t* key, int keyLen, int blockLen) : blockWords(blockLen / 4), keyWords(keyLen / 4) {
    if (blockLen % 4 || blockWords < 4 || blockWords > 8 || keyLen % 4 || keyWords < 4 || keyWords > 8) throw std::runtime_error(pcp::i18n::translate("rijndael.bad_params"));
    initTables();
    roundCount = (keyWords > blockWords ? keyWords : blockWords) + 6;
    int total = blockWords * (roundCount + 1);
    expandedKey.assign(static_cast<size_t>(total) * 4, 0);
    std::memcpy(expandedKey.data(), key, static_cast<size_t>(keyLen));
    std::uint8_t rcon = 1;
    for (int i = keyWords; i < total; i++) {  // 密钥扩展
        std::uint8_t t[4]; std::memcpy(t, &expandedKey[static_cast<size_t>(i - 1) * 4], 4);
        if (i % keyWords == 0) {
            std::uint8_t x = t[0];
            t[0] = sBox[t[1]] ^ rcon; t[1] = sBox[t[2]]; t[2] = sBox[t[3]]; t[3] = sBox[x];
            rcon = xtime(rcon);
        } else if (keyWords > 6 && i % keyWords == 4) { for (int k = 0; k < 4; k++) t[k] = sBox[t[k]]; }
        for (int k = 0; k < 4; k++) expandedKey[static_cast<size_t>(i) * 4 + k] = expandedKey[static_cast<size_t>(i - keyWords) * 4 + k] ^ t[k];
    }
}

void Rijndael::addKey(std::uint8_t* s, int round) const {
    for (int i = 0; i < blockWords * 4; i++) s[i] ^= expandedKey[static_cast<size_t>(round) * blockWords * 4 + i];
}

void Rijndael::subBytes(std::uint8_t* s, const std::uint8_t* box) const {
    for (int i = 0; i < blockWords * 4; i++) s[i] = box[s[i]];
}

void Rijndael::shiftRows(std::uint8_t* s, bool invert) const {
    int sh[4] = {0, 1, 2, 3};
    if (blockWords == 8) { sh[2] = 3; sh[3] = 4; }
    std::uint8_t t[32];
    for (int r = 0; r < 4; r++)
        for (int c = 0; c < blockWords; c++) {
            int from = invert ? ((c - sh[r]) % blockWords + blockWords) % blockWords : (c + sh[r]) % blockWords;
            t[r + 4 * c] = s[r + 4 * from];
        }
    std::memcpy(s, t, static_cast<size_t>(blockWords) * 4);
}

void Rijndael::mixColumns(std::uint8_t* s, bool invert) const {
    static const std::uint8_t F[4] = {2, 3, 1, 1}, I[4] = {14, 11, 13, 9};
    const std::uint8_t* m = invert ? I : F;
    for (int c = 0; c < blockWords; c++) {
        std::uint8_t a[4], *col = s + 4 * c;
        std::memcpy(a, col, 4);
        for (int r = 0; r < 4; r++)
            col[r] = mul(a[0], m[(4 - r) % 4]) ^ mul(a[1], m[(5 - r) % 4]) ^ mul(a[2], m[(6 - r) % 4]) ^ mul(a[3], m[(7 - r) % 4]);
    }
}

void Rijndael::encryptBlock(std::uint8_t* s) const {
    addKey(s, 0);
    for (int r = 1; r < roundCount; r++) { subBytes(s, sBox); shiftRows(s, false); mixColumns(s, false); addKey(s, r); }
    subBytes(s, sBox); shiftRows(s, false); addKey(s, roundCount);
}

void Rijndael::decryptBlock(std::uint8_t* s) const {
    addKey(s, roundCount);
    for (int r = roundCount - 1; r >= 1; r--) { shiftRows(s, true); subBytes(s, inverseSBox); addKey(s, r); mixColumns(s, true); }
    shiftRows(s, true); subBytes(s, inverseSBox); addKey(s, 0);
}

}  // namespace pcp::rton
