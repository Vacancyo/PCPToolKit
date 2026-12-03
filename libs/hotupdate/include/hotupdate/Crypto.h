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
 * @file Crypto.h
 * @brief 热更新 JSON 的压缩与加密。
 *
 * 明文与热更新文本之间的管线：PopCap zlib 压缩 → Rijndael-192-CBC 加密 → 0x10 0x00 文件头。
 * 密钥派生、分组长度与 IV 取法都与游戏一致。
 */
#pragma once

#include <string>

#include "common/Bytes.h"

namespace pcp::hotupdate {

using pcp::common::Bytes;

/**
 * @brief 明文转热更新数据。
 * @param plain 明文 JSON 字节。
 * @param key 密钥字符串，为空时使用内置默认密钥。
 * @return 以 0x10 0x00 开头的热更新数据。
 */
Bytes encryptData(const Bytes& plain, const std::string& key);

/**
 * @brief 热更新数据转明文。
 * @param data 去掉 Base64 外层后的热更新数据。
 * @param key 密钥字符串，为空时使用内置默认密钥。
 * @return 解密并解压后的明文字节。
 * @throw std::runtime_error 当数据长度非法或解密失败时抛出。
 */
Bytes decryptData(const Bytes& data, const std::string& key);

}  // namespace pcp::hotupdate
