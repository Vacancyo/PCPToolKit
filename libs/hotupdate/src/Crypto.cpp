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
 * @file Crypto.cpp
 * @brief 热更新 JSON 的压缩与加密实现。
 */
#include "hotupdate/Crypto.h"

#include <cstring>
#include <stdexcept>
#include <vector>

#include <zlib.h>

#include "common/I18n.h"
#include "rton/MD5.h"
#include "rton/Rijndael.h"

namespace pcp::hotupdate {

namespace {

constexpr int kBlock = 24;                     ///< 分组字节数（192 位）
constexpr std::uint32_t kZlibMagic = 0xDEADFED4;  ///< PopCap zlib 魔数
const char* kDefaultKey = "com_popcap_pvz2_magento_product_2013_05_05";

/**
 * @brief 由密钥字符串生成 32 字节密钥。
 *
 * 32 个十六进制字符的密钥直接按 ASCII 使用，其余字符串取 MD5 的十六进制文本（同样按 ASCII）。
 *
 * @param key 密钥字符串，为空时使用默认密钥。
 * @return 32 字节密钥。
 */
std::string prepareKey(const std::string& key) {
    const std::string& effective = key.empty() ? std::string(kDefaultKey) : key;
    bool isHex = effective.size() == 32;
    for (char c : effective) {
        const bool hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
        if (!hex) {
            isHex = false;
            break;
        }
    }
    if (isHex) return effective;
    return pcp::rton::md5Hex(effective);
}

/**
 * @brief 按密钥构造分组密码，并取出 IV。
 * @param keyBytes 32 字节密钥。
 * @param iv 输出：24 字节 IV，取自密钥第 4 到第 28 字节。
 * @return 分组密码对象。
 */
pcp::rton::Rijndael makeCipher(const std::string& keyBytes, std::uint8_t iv[kBlock]) {
    std::memcpy(iv, keyBytes.data() + 4, kBlock);
    return pcp::rton::Rijndael(reinterpret_cast<const std::uint8_t*>(keyBytes.data()),
                               static_cast<int>(keyBytes.size()), kBlock);
}

/**
 * @brief PopCap zlib 压缩。
 * @param data 原始字节。
 * @return 魔数 + 原文长度 + zlib 数据。
 */
Bytes popcapCompress(const Bytes& data) {
    uLongf bound = compressBound(static_cast<uLong>(data.size()));
    Bytes zlibData(bound);
    if (compress2(zlibData.data(), &bound, data.data(), static_cast<uLong>(data.size()),
                  Z_DEFAULT_COMPRESSION) != Z_OK) {
        throw std::runtime_error(pcp::i18n::translate("hotupdate.compress_failed"));
    }
    zlibData.resize(bound);

    Bytes out(8 + zlibData.size());
    const std::uint32_t size = static_cast<std::uint32_t>(data.size());
    for (int i = 0; i < 4; i++) {
        out[i] = static_cast<std::uint8_t>((kZlibMagic >> (8 * i)) & 0xFF);
        out[4 + i] = static_cast<std::uint8_t>((size >> (8 * i)) & 0xFF);
    }
    std::memcpy(out.data() + 8, zlibData.data(), zlibData.size());
    return out;
}

/**
 * @brief inflate 一段 zlib 数据。
 * @param data 数据指针。
 * @param n 数据长度。
 * @return 解压后的字节。
 */
Bytes inflateAll(const std::uint8_t* data, size_t n) {
    z_stream stream{};
    if (inflateInit(&stream) != Z_OK) {
        throw std::runtime_error(pcp::i18n::translate("hotupdate.decompress_failed"));
    }
    stream.next_in = const_cast<Bytef*>(data);
    stream.avail_in = static_cast<uInt>(n);
    Bytes out;
    std::vector<std::uint8_t> buffer(4096);
    int status = Z_OK;
    while (status == Z_OK) {
        stream.next_out = buffer.data();
        stream.avail_out = static_cast<uInt>(buffer.size());
        status = inflate(&stream, Z_NO_FLUSH);
        if (status != Z_OK && status != Z_STREAM_END) break;
        out.insert(out.end(), buffer.data(), buffer.data() + (buffer.size() - stream.avail_out));
    }
    inflateEnd(&stream);
    if (status != Z_STREAM_END) {
        throw std::runtime_error(pcp::i18n::translate("hotupdate.decompress_failed"));
    }
    return out;
}

/**
 * @brief PopCap zlib 解压；非压缩数据原样返回。
 * @param data 输入字节。
 * @return 解压后的字节。
 */
Bytes popcapDecompress(const Bytes& data) {
    if (data.size() < 8) return data;
    std::uint32_t magic = 0;
    for (int i = 0; i < 4; i++) magic |= static_cast<std::uint32_t>(data[i]) << (8 * i);
    if (magic == kZlibMagic) return inflateAll(data.data() + 8, data.size() - 8);
    if (!data.empty() && data[0] == 0x78) return inflateAll(data.data(), data.size());
    return data;
}

}  // namespace

Bytes encryptData(const Bytes& plain, const std::string& key) {
    const std::string keyBytes = prepareKey(key);
    std::uint8_t prev[kBlock];
    pcp::rton::Rijndael cipher = makeCipher(keyBytes, prev);

    Bytes compressed = popcapCompress(plain);
    const size_t pad = (kBlock - compressed.size() % kBlock) % kBlock;
    compressed.insert(compressed.end(), pad, 0);

    Bytes out = {0x10, 0x00};
    for (size_t off = 0; off < compressed.size(); off += kBlock) {
        std::uint8_t block[kBlock];
        for (int i = 0; i < kBlock; i++) block[i] = compressed[off + i] ^ prev[i];
        cipher.encryptBlock(block);
        std::memcpy(prev, block, kBlock);
        out.insert(out.end(), block, block + kBlock);
    }
    return out;
}

Bytes decryptData(const Bytes& data, const std::string& key) {
    const size_t offset = (data.size() >= 2 && data[0] == 0x10 && data[1] == 0x00) ? 2 : 0;
    const size_t n = data.size() - offset;
    if (n == 0 || n % kBlock) {
        throw std::runtime_error(pcp::i18n::translate("crypto.bad_length"));
    }

    const std::string keyBytes = prepareKey(key);
    std::uint8_t prev[kBlock];
    pcp::rton::Rijndael cipher = makeCipher(keyBytes, prev);

    Bytes plain;
    plain.reserve(n);
    for (size_t pos = offset; pos < data.size(); pos += kBlock) {
        std::uint8_t block[kBlock];
        std::memcpy(block, &data[pos], kBlock);
        std::uint8_t current[kBlock];
        std::memcpy(current, block, kBlock);
        cipher.decryptBlock(block);
        for (int i = 0; i < kBlock; i++) block[i] ^= prev[i];
        std::memcpy(prev, current, kBlock);
        plain.insert(plain.end(), block, block + kBlock);
    }

    // 去掉分组补的零：从尾部往前找第一个非零字节
    size_t end = plain.size();
    const size_t limit = end > static_cast<size_t>(kBlock) ? end - kBlock + 1 : 0;
    while (end > limit) {
        end--;
        if (plain[end] != 0) {
            plain.resize(end + 1);
            break;
        }
    }
    return popcapDecompress(plain);
}

}  // namespace pcp::hotupdate
