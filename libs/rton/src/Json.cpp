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
 * @file Json.cpp
 * @brief JSON 文本解析与序列化实现。
 *
 * 该代码文件实现带缩进的 JSON 序列化、宽松 JSON 解析、UTF-8 代理项处理和错误定位。
 */
#include "rton/Json.h"

#include <cctype>
#include <cstdint>
#include <cstdio>
#include <stdexcept>

#include "common/I18n.h"

using std::string;

namespace pcp::rton {

namespace {

/**
 * @brief 把字符串按 JSON 规则转义后追加到 o。
 */
void jsonEscape(const string& s, string& o) {
    o += '"';
    for (unsigned char c : s) {
        switch (c) {
            case '"': o += "\\\""; break;
            case '\\': o += "\\\\"; break;
            case '\b': o += "\\b"; break;
            case '\f': o += "\\f"; break;
            case '\n': o += "\\n"; break;
            case '\r': o += "\\r"; break;
            case '\t': o += "\\t"; break;
            default:
                if (c < 0x20) { char buf[8]; std::snprintf(buf, sizeof buf, "\\u%04X", c); o += buf; }
                else o += static_cast<char>(c);
        }
    }
    o += '"';
}

/**
 * @brief 递归序列化。depth 为当前嵌套层级，用于缩进。
 */
void writeValue(const Value& v, string& o, int depth) {
    auto indent = [&](int d) { o.append(static_cast<size_t>(d) * 2, ' '); };
    switch (v.type) {
        case Value::NULL_VALUE: o += "null"; break;
        case Value::BOOL: o += v.bvalue ? "true" : "false"; break;
        case Value::NUM: o += v.svalue; break;
        case Value::STR: jsonEscape(v.svalue, o); break;
        case Value::ARR:
            if (v.arr.empty()) { o += "[]"; break; }
            o += "[\n";
            for (size_t i = 0; i < v.arr.size(); i++) {
                indent(depth + 1);
                writeValue(v.arr[i], o, depth + 1);
                if (i + 1 < v.arr.size()) o += ',';
                o += '\n';
            }
            indent(depth); o += ']';
            break;
        case Value::OBJ:
            if (v.arr.empty()) { o += "{}"; break; }
            o += "{\n";
            for (size_t i = 0; i < v.arr.size(); i++) {
                indent(depth + 1);
                jsonEscape(v.keys[i], o);
                o += ": ";
                writeValue(v.arr[i], o, depth + 1);
                if (i + 1 < v.arr.size()) o += ',';
                o += '\n';
            }
            indent(depth); o += '}';
            break;
    }
}

/**
 * @brief 递归下降 JSON 解析器。
 */
class JsonParser {
public:
    /**
     * @brief 构造 JSON 解析器。
     * @param str 待解析文本。
     */
    explicit JsonParser(const string& str) : inputText(str) {}

    /**
     * @brief 解析整个文本，并确认根值之后没有多余内容。
     */
    Value parseDocument() {
        Value root = parseValue(0);
        ws();
        if (parsePosition != inputText.size()) fail("json.trailing_data");
        return root;
    }

private:
    const string& inputText;  ///< 待解析文本
    size_t parsePosition = 0;     ///< 当前读取位置

    /**
     * @brief 抛出带偏移量的错误；key 是具体原因的消息键。
     */
    [[noreturn]] void fail(const string& key) const {
        throw std::runtime_error(pcp::i18n::translate("json.error_at", {std::to_string(parsePosition), pcp::i18n::translate(key)}));
    }

    /**
     * @brief 跳过 JSON 空白字符。
     */
    void ws() { while (parsePosition < inputText.size() && (inputText[parsePosition] == ' ' || inputText[parsePosition] == '\t' || inputText[parsePosition] == '\n' || inputText[parsePosition] == '\r')) parsePosition++; }

    /**
     * @brief 把 Unicode 码点编码为 UTF-8 并追加。
     */
    static void putUtf8(string& o, uint32_t c) {
        if (c < 0x80) o += static_cast<char>(c);
        else if (c < 0x800) { o += static_cast<char>(0xC0 | (c >> 6)); o += static_cast<char>(0x80 | (c & 0x3F)); }
        else if (c < 0x10000) { o += static_cast<char>(0xE0 | (c >> 12)); o += static_cast<char>(0x80 | ((c >> 6) & 0x3F)); o += static_cast<char>(0x80 | (c & 0x3F)); }
        else { o += static_cast<char>(0xF0 | (c >> 18)); o += static_cast<char>(0x80 | ((c >> 12) & 0x3F)); o += static_cast<char>(0x80 | ((c >> 6) & 0x3F)); o += static_cast<char>(0x80 | (c & 0x3F)); }
    }

    /**
     * @brief 读取 \u 后的 4 位十六进制数。
     */
    uint32_t hex4() {
        if (parsePosition + 4 > inputText.size()) fail("json.u_incomplete");
        uint32_t v = 0;
        for (int i = 0; i < 4; i++) {
            char c = inputText[parsePosition++]; v <<= 4;
            if (c >= '0' && c <= '9') v |= c - '0';
            else if (c >= 'a' && c <= 'f') v |= c - 'a' + 10;
            else if (c >= 'A' && c <= 'F') v |= c - 'A' + 10;
            else fail("json.bad_hex");
        }
        return v;
    }

    /**
     * @brief 解析字符串，处理转义与代理对。
     */
    string parseString() {
        if (parsePosition >= inputText.size() || inputText[parsePosition] != '"') fail("json.expect_string");
        parsePosition++; string o;
        while (true) {
            if (parsePosition >= inputText.size()) fail("json.unterminated_string");
            char c = inputText[parsePosition++];
            if (c == '"') break;
            if (c != '\\') { o += c; continue; }
            if (parsePosition >= inputText.size()) fail("json.escape_incomplete");
            char e = inputText[parsePosition++];
            switch (e) {
                case '"': o += '"'; break; case '\\': o += '\\'; break; case '/': o += '/'; break;
                case 'b': o += '\b'; break; case 'f': o += '\f'; break; case 'n': o += '\n'; break;
                case 'r': o += '\r'; break; case 't': o += '\t'; break;
                case 'u': {
                    uint32_t cp = hex4();
                    if (cp >= 0xD800 && cp < 0xDC00) {  // 高代理项，需接低代理项
                        if (parsePosition + 1 < inputText.size() && inputText[parsePosition] == '\\' && inputText[parsePosition + 1] == 'u') {
                            parsePosition += 2; uint32_t lo = hex4();
                            if (lo >= 0xDC00 && lo < 0xE000) cp = 0x10000 + ((cp - 0xD800) << 10) + (lo - 0xDC00);
                            else cp = 0xFFFD;
                        } else cp = 0xFFFD;
                    } else if (cp >= 0xDC00 && cp < 0xE000) cp = 0xFFFD;
                    putUtf8(o, cp);
                    break;
                }
                default: fail("json.unknown_escape");
            }
        }
        return o;
    }

    /**
     * @brief 解析任意值。depth 用于限制嵌套深度。
     */
    Value parseValue(int depth) {
        if (depth > 512) fail("json.too_deep");
        ws();
        if (parsePosition >= inputText.size()) fail("json.unexpected_end");
        char c = inputText[parsePosition];
        if (c == '{') {
            parsePosition++; Value v; v.type = Value::OBJ;
            ws();
            if (parsePosition < inputText.size() && inputText[parsePosition] == '}') { parsePosition++; return v; }
            while (true) {
                ws(); if (parsePosition < inputText.size() && inputText[parsePosition] == '}') { parsePosition++; break; }  // 尾逗号
                string k = parseString();
                ws(); if (parsePosition >= inputText.size() || inputText[parsePosition] != ':') fail("json.expect_colon"); parsePosition++;
                v.keys.push_back(std::move(k));
                v.arr.push_back(parseValue(depth + 1)); ws();
                if (parsePosition < inputText.size() && inputText[parsePosition] == ',') { parsePosition++; continue; }
                if (parsePosition < inputText.size() && inputText[parsePosition] == '}') { parsePosition++; break; }
                fail("json.expect_comma_brace");
            }
            return v;
        }
        if (c == '[') {
            parsePosition++; Value v; v.type = Value::ARR;
            ws();
            if (parsePosition < inputText.size() && inputText[parsePosition] == ']') { parsePosition++; return v; }
            while (true) {
                ws(); if (parsePosition < inputText.size() && inputText[parsePosition] == ']') { parsePosition++; break; }  // 尾逗号
                v.arr.push_back(parseValue(depth + 1));
                ws(); if (parsePosition < inputText.size() && inputText[parsePosition] == ',') { parsePosition++; continue; }
                if (parsePosition < inputText.size() && inputText[parsePosition] == ']') { parsePosition++; break; }
                fail("json.expect_comma_bracket");
            }
            return v;
        }
        if (c == '"') return Value::str(parseString());
        if (inputText.compare(parsePosition, 4, "true") == 0) { parsePosition += 4; return Value::boolean(true); }
        if (inputText.compare(parsePosition, 5, "false") == 0) { parsePosition += 5; return Value::boolean(false); }
        if (inputText.compare(parsePosition, 4, "null") == 0) { parsePosition += 4; return Value(); }
        size_t st = parsePosition;
        while (parsePosition < inputText.size() && (std::isdigit(static_cast<unsigned char>(inputText[parsePosition])) || inputText[parsePosition] == '-' || inputText[parsePosition] == '+' || inputText[parsePosition] == '.' || inputText[parsePosition] == 'e' || inputText[parsePosition] == 'E')) parsePosition++;
        if (st == parsePosition) fail("json.unknown_char");
        return Value::num(inputText.substr(st, parsePosition - st));
    }
};

}  // namespace

Value parseJson(const std::string& text) {
    std::string t = text;
    if (t.size() >= 3 && static_cast<uint8_t>(t[0]) == 0xEF && static_cast<uint8_t>(t[1]) == 0xBB && static_cast<uint8_t>(t[2]) == 0xBF) t.erase(0, 3);
    JsonParser parser(t);
    return parser.parseDocument();
}

std::string writeJson(const Value& v) {
    std::string o;
    writeValue(v, o, 0);
    return o;
}

}  // namespace pcp::rton
