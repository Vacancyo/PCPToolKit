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
 * @file Base64.h
 * @brief Base64 编解码。
 *
 * 热更新 JSON 外层是标准 Base64 文本，这里提供不折行的编码和容忍换行的解码。
 */
#pragma once

#include <string>

#include "common/Bytes.h"

namespace pcp::hotupdate {

using pcp::common::Bytes;

/**
 * @brief 把字节编码为 Base64 文本。
 * @param data 原始字节。
 * @return 不折行的 Base64 文本。
 */
std::string base64Encode(const Bytes& data);

/**
 * @brief 解码 Base64 文本。
 * @param text Base64 文本，忽略其中的空白字符。
 * @return 解码后的字节。
 * @throw std::runtime_error 当出现非法字符或长度不合法时抛出。
 */
Bytes base64Decode(const std::string& text);

}  // namespace pcp::hotupdate
