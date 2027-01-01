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
 * @file Decoder.cpp
 * @brief RTON 二进制解码实现。
 *
 * 该代码文件实现 RTON 类型标记解析、二进制值读取、对象和数组递归解码，以及最终 RTON 字节流验证。
 */
#include "rton/Decoder.h"

#include <cstdio>
#include <stdexcept>

#include "rton/NumberFormat.h"
#include "rton/RTONFormat.h"
#include "common/I18n.h"

using std::string;

namespace pcp::rton {

namespace {

/**
 * @brief 把类型字节格式化为 0xNN，用于错误信息。
 */
std::string hexByte(std::uint8_t t) {
    char buf[8];
    std::snprintf(buf, sizeof buf, "0x%02X", t);
    return buf;
}

}  // namespace

string Decoder::readBinary() {
    reader.u8();  // 保留字节，忽略
    string s = reader.strHead();
    auto i = static_cast<std::int32_t>(reader.uvar32());
    return "$BINARY(\"" + s + "\", " + std::to_string(i) + ")";
}

string Decoder::readRTID() {
    std::uint8_t t = reader.u8();
    char buf[64];
    switch (t) {
        case 0x00: return "RTID(0)";
        case 0x01: {
            std::uint32_t v2 = reader.uvar32(), v1 = reader.uvar32(), x = reader.u32();
            std::snprintf(buf, sizeof buf, "RTID(%d.%d.%08x@)", static_cast<std::int32_t>(v1), static_cast<std::int32_t>(v2), x);
            return buf;
        }
        case 0x02: {
            reader.uvar32();  // 字符数，忽略
            string s = reader.strHead();
            std::uint32_t v2 = reader.uvar32(), v1 = reader.uvar32(), x = reader.u32();
            std::snprintf(buf, sizeof buf, "RTID(%d.%d.%08x@", static_cast<std::int32_t>(v1), static_cast<std::int32_t>(v2), x);
            return string(buf) + s + ")";
        }
        case 0x03: {
            reader.uvar32(); string s2 = reader.strHead();
            reader.uvar32(); string s1 = reader.strHead();
            return "RTID(" + s1 + "@" + s2 + ")";
        }
        default: reader.back(); reader.fail("decoder.unknown_rtid_subtype", {hexByte(t)});
    }
}

bool Decoder::readStringLike(std::uint8_t t, string& out) {
    switch (t) {
        case 0x02: out = "*"; return true;
        case 0x81: out = reader.strHead(); return true;
        case 0x82: reader.uvar32(); out = reader.strHead(); return true;
        case 0x83: out = readRTID(); return true;
        case 0x84: out = "RTID(0)"; return true;
        case 0x87: out = readBinary(); return true;
        case 0x90: out = reader.strHead(); asciiStringPool.push_back(out); return true;
        case 0x91: { auto i = reader.uvar32(); if (i >= asciiStringPool.size()) reader.fail("decoder.pool90_oob"); out = asciiStringPool[i]; return true; }
        case 0x92: reader.uvar32(); out = reader.strHead(); utf8StringPool.push_back(out); return true;
        case 0x93: { auto i = reader.uvar32(); if (i >= utf8StringPool.size()) reader.fail("decoder.pool92_oob"); out = utf8StringPool[i]; return true; }
    }
    return false;
}

Value Decoder::readValue(std::uint8_t t) {
    using std::int32_t; using std::int64_t; using std::uint32_t; using std::uint64_t;
    string s;
    if (readStringLike(t, s)) return Value::str(std::move(s));
    switch (t) {
        case 0x00: return Value::boolean(false);
        case 0x01: return Value::boolean(true);
        case 0x08: return Value::num(std::to_string(static_cast<int>(static_cast<std::int8_t>(reader.u8()))));
        case 0x0A: return Value::num(std::to_string(static_cast<int>(reader.u8())));
        case 0x10: return Value::num(std::to_string(static_cast<int>(static_cast<std::int16_t>(reader.u16()))));
        case 0x12: return Value::num(std::to_string(static_cast<int>(reader.u16())));
        case 0x20: return Value::num(std::to_string(static_cast<int32_t>(reader.u32())));
        case 0x22: return Value::num(makeFloatText(fmtFloat(reader.f32())));
        case 0x24: return Value::num(std::to_string(static_cast<int32_t>(reader.uvar32())));
        case 0x25: { uint32_t u = reader.uvar32(); return Value::num(std::to_string(static_cast<int32_t>((u >> 1) ^ (0u - (u & 1))))); }   // ZigZag32
        case 0x26: return Value::num(std::to_string(reader.u32()));
        case 0x28: return Value::num(std::to_string(reader.uvar32()));
        case 0x40: return Value::num(std::to_string(static_cast<int64_t>(reader.u64())));
        case 0x42: return Value::num(makeFloatText(fmtDouble(reader.f64())));
        case 0x44: return Value::num(std::to_string(static_cast<int64_t>(reader.uvar64())));
        case 0x45: { uint64_t u = reader.uvar64(); return Value::num(std::to_string(static_cast<int64_t>((u >> 1) ^ (0ull - (u & 1))))); }  // ZigZag64
        case 0x46: return Value::num(std::to_string(reader.u64()));
        case 0x48: return Value::num(std::to_string(reader.uvar64()));
        case 0x09: case 0x0B: case 0x11: case 0x13: case 0x21: case 0x27: case 0x41: case 0x47: return Value::num("0");  // 各种零值类型
        case 0x23: case 0x43: return Value::num("0.0");
        case 0x85: return readObject();
        case 0x86: return readArray();
        case 0xBC: return Value::boolean(reader.u8() != 0);
        case 0xB0: case 0xB1: case 0xB2: case 0xB3: case 0xB4: case 0xB5: case 0xB6: case 0xB7: case 0xB8: case 0xB9: case 0xBA: case 0xBB: reader.back(); reader.fail("decoder.unsupported_b0bb");
    }
    reader.back(); reader.fail("decoder.unknown_value_type", {hexByte(t)});
}

Value Decoder::readObject() {
    Value o; o.type = Value::OBJ;
    while (true) {
        std::uint8_t t = reader.u8();
        if (t == 0xFF) break;
        string key;
        if (!readStringLike(t, key)) { reader.back(); reader.fail("decoder.invalid_key_type"); }
        o.keys.push_back(std::move(key));
        o.arr.push_back(readValue(reader.u8()));
    }
    return o;
}

Value Decoder::readArray() {
    Value a; a.type = Value::ARR;
    reader.expect8(0xFD);
    std::uint32_t n = reader.uvar32();
    for (std::uint32_t i = 0; i < n; i++) a.arr.push_back(readValue(reader.u8()));
    reader.expect8(0xFE);
    return a;
}

Value Decoder::decode() {
    if (reader.bytes(4) != MAGIC) throw std::runtime_error(pcp::i18n::translate("decoder.bad_magic"));
    if (reader.u32() != VERSION) throw std::runtime_error(pcp::i18n::translate("decoder.bad_version"));
    Value root = readObject();
    if (reader.bytes(4) != EOF_TAG) throw std::runtime_error(pcp::i18n::translate("decoder.missing_done"));
    return root;
}

}  // namespace pcp::rton
