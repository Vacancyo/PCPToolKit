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
 * @file Value.cpp
 * @brief 脚本运行时值实现。
 *
 * 该代码文件实现运行时值的构造、真值判断、文本显示、调试输出和相等比较。
 */
#include "script/Value.h"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <iomanip>
#include <sstream>
#include <stdexcept>

namespace pcp::script {

Value Value::number(double value) {
    Value result;
    result.valueKind = Kind::NUMBER;
    result.numberValue = value;
    return result;
}

Value Value::boolean(bool value) {
    Value result;
    result.valueKind = Kind::BOOL;
    result.booleanValue = value;
    return result;
}

Value Value::string(std::string value) {
    Value result;
    result.valueKind = Kind::STRING;
    result.stringValue = std::move(value);
    return result;
}

Value Value::image(std::string name, std::string templateText) {
    Value result;
    result.valueKind = Kind::IMAGE;
    result.imageKey = std::move(name);
    result.encodedTemplate = std::move(templateText);
    return result;
}

Value Value::array(std::vector<Value> items) {
    Value result;
    result.valueKind = Kind::ARRAY;
    result.arrayItems = std::make_shared<const std::vector<Value>>(std::move(items));
    return result;
}

bool truthy(const Value& value) {
    switch (value.kind()) {
        case Value::Kind::BOOL: return value.boolean();
        case Value::Kind::NUMBER: return value.number() != 0.0;
        case Value::Kind::STRING: return !value.string().empty();
        case Value::Kind::ARRAY: return !value.items().empty();
        case Value::Kind::IMAGE: return true;
    }
    return false;
}

/**
 * @brief 把数字格式化为稳定显示文本。
 * @param value 数字。
 * @return 显示文本。
 */
std::string formatNumber(double value) {
    if (!std::isfinite(value)) {
        std::ostringstream out;
        out << value;
        return out.str();
    }
    std::ostringstream out;
    out << std::fixed << std::setprecision(6) << value;
    std::string text = out.str();
    while (!text.empty() && text.back() == '0') text.pop_back();
    if (!text.empty() && text.back() == '.') text.pop_back();
    return text.empty() ? "0" : text;
}

/**
 * @brief 转义调试文本中的特殊字符。
 * @param text 原始文本。
 * @return 转义后的文本。
 */
std::string escape(const std::string& text) {
    std::string result;
    result.reserve(text.size());
    for (char c : text) {
        switch (c) {
            case '\\': result += "\\\\"; break;
            case '"': result += "\\\""; break;
            case '\n': result += "\\n"; break;
            case '\t': result += "\\t"; break;
            default: result += c; break;
        }
    }
    return result;
}

std::string displayText(const Value& value) {
    switch (value.kind()) {
        case Value::Kind::BOOL: return value.boolean() ? "true" : "false";
        case Value::Kind::NUMBER: return formatNumber(value.number());
        case Value::Kind::STRING: return value.string();
        case Value::Kind::IMAGE: return "&" + value.imageName();
        case Value::Kind::ARRAY: {
            std::string result = "[";
            const auto& items = value.items();
            for (size_t i = 0; i < items.size(); ++i) {
                if (i) result += ", ";
                result += displayText(items[i]);
            }
            result += "]";
            return result;
        }
    }
    return {};
}

std::string debugText(const Value& value) {
    if (value.kind() == Value::Kind::STRING) return "\"" + escape(value.string()) + "\"";
    if (value.kind() == Value::Kind::ARRAY) {
        std::string result = "[";
        const auto& items = value.items();
        for (size_t i = 0; i < items.size(); ++i) {
            if (i) result += ", ";
            result += debugText(items[i]);
        }
        result += "]";
        return result;
    }
    return displayText(value);
}

bool operator==(const Value& left, const Value& right) {
    if (left.kind() != right.kind()) return false;
    switch (left.kind()) {
        case Value::Kind::BOOL: return left.boolean() == right.boolean();
        case Value::Kind::NUMBER: return left.number() == right.number();
        case Value::Kind::STRING: return left.string() == right.string();
        case Value::Kind::IMAGE: return left.templateText() == right.templateText();
        case Value::Kind::ARRAY: return left.items() == right.items();
    }
    return false;
}

bool operator!=(const Value& left, const Value& right) {
    return !(left == right);
}

}  // namespace pcp::script
