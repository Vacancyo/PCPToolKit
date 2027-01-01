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
 * @file Lexer.cpp
 * @brief 脚本词法分析实现。
 *
 * 该代码文件实现缩进识别、注释跳过、数字和字符串扫描、图像路径扫描以及运算符切分。
 */
#include "Lexer.h"

#include "script/Error.h"

#include <cctype>
#include <cstdlib>

namespace pcp::script {
namespace {

/**
 * @brief 判断字符是否为十进制数字。
 * @param c 待判断字符。
 * @return 是数字返回 true。
 */
bool isDigit(char c) {
    return c >= '0' && c <= '9';
}

/**
 * @brief 判断字符是否可以开始标识符。
 * @param c 待判断字符。
 * @return 可以开始标识符返回 true。
 */
bool isIdentifierStart(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
}

/**
 * @brief 判断字符是否可以作为标识符后续字符。
 * @param c 待判断字符。
 * @return 可以作为后续字符返回 true。
 */
bool isIdentifierPart(char c) {
    return isIdentifierStart(c) || isDigit(c);
}

/**
 * @brief 判断字符是否可以出现在图像对象名中。
 * @param c 待判断字符。
 * @return 可以出现返回 true。
 */
bool isImagePart(char c) {
    return isIdentifierPart(c);
}

}  // namespace

std::vector<Token> Lexer::tokenize() {
    size_t position = 0;
    int lineNumber = 1;
    while (position <= sourceText.size()) {
        const size_t newline = sourceText.find('\n', position);
        const size_t end = newline == std::string::npos ? sourceText.size() : newline;
        std::string raw = sourceText.substr(position, end - position);
        if (!raw.empty() && raw.back() == '\r') raw.pop_back();

        size_t offset = 0;
        int indent = 0;
        while (offset < raw.size() && (raw[offset] == ' ' || raw[offset] == '\t')) {
            indent += raw[offset] == '\t' ? 4 : 1;
            ++offset;
        }
        std::string content = raw.substr(offset);
        if (!content.empty() && content[0] != '#') {
            if (indent > indentLevels.back()) {
                indentLevels.push_back(indent);
                add(TokenKind::INDENT, std::to_string(indent), lineNumber, 1);
            } else if (indent < indentLevels.back()) {
                while (indent < indentLevels.back()) {
                    indentLevels.pop_back();
                    add(TokenKind::DEDENT, std::to_string(indent), lineNumber, 1);
                }
                if (indent != indentLevels.back()) {
                    throw ScriptParseError("Inconsistent indentation", lineNumber, 1);
                }
            }
            scanLine(content, lineNumber, static_cast<int>(offset) + 1);
            add(TokenKind::NEWLINE, "\n", lineNumber, static_cast<int>(raw.size()) + 1);
        }

        if (newline == std::string::npos) break;
        position = newline + 1;
        ++lineNumber;
    }

    while (indentLevels.size() > 1) {
        indentLevels.pop_back();
        add(TokenKind::DEDENT, "0", lineNumber, 1);
    }
    add(TokenKind::END, "", lineNumber, 1);
    return std::move(tokenList);
}

void Lexer::scanLine(const std::string& line, int lineNumber, int columnOffset) {
    size_t index = 0;
    while (index < line.size()) {
        const char c = line[index];
        if (c == ' ' || c == '\t') {
            ++index;
        } else if (c == '#') {
            return;
        } else if (c == '"' || c == '\'') {
            index = scanString(line, index, lineNumber, columnOffset);
        } else if (isDigit(c) || (c == '.' && index + 1 < line.size() && isDigit(line[index + 1]))) {
            index = scanNumber(line, index, lineNumber, columnOffset);
        } else if (c == '$') {
            index = scanVariable(line, index, lineNumber, columnOffset);
        } else if (c == '&' && index + 1 < line.size() && line[index + 1] == '&') {
            index = scanOperator(line, index, lineNumber, columnOffset);
        } else if (c == '&') {
            index = scanImage(line, index, lineNumber, columnOffset);
        } else if (isIdentifierStart(c)) {
            index = scanIdentifier(line, index, lineNumber, columnOffset);
        } else {
            index = scanOperator(line, index, lineNumber, columnOffset);
        }
    }
}

size_t Lexer::scanString(
    const std::string& line,
    size_t start,
    int lineNumber,
    int columnOffset
) {
    const char quote = line[start];
    std::string value;
    size_t index = start + 1;
    while (index < line.size()) {
        const char c = line[index];
        if (c == quote) {
            add(TokenKind::STRING, std::move(value), lineNumber, columnOffset + static_cast<int>(start));
            return index + 1;
        }
        if (c == '\\') {
            if (index + 1 >= line.size()) {
                throw ScriptParseError(
                    "Incomplete escape sequence",
                    lineNumber,
                    columnOffset + static_cast<int>(index)
                );
            }
            const char escaped = line[index + 1];
            switch (escaped) {
                case '\\': value += '\\'; break;
                case '"': value += '"'; break;
                case '\'': value += '\''; break;
                case 'n': value += '\n'; break;
                case 'r': value += '\r'; break;
                case 't': value += '\t'; break;
                default:
                    throw ScriptParseError(
                        std::string("Unknown escape: \\") + escaped,
                        lineNumber,
                        columnOffset + static_cast<int>(index)
                    );
            }
            index += 2;
        } else {
            value += c;
            ++index;
        }
    }
    throw ScriptParseError("Unterminated string", lineNumber, columnOffset + static_cast<int>(start));
}

size_t Lexer::scanNumber(
    const std::string& line,
    size_t start,
    int lineNumber,
    int columnOffset
) {
    size_t index = start;
    bool dot = false;
    while (index < line.size()) {
        const char c = line[index];
        if (isDigit(c)) {
            ++index;
        } else if (c == '.' && !dot) {
            dot = true;
            ++index;
        } else {
            break;
        }
    }
    const std::string text = line.substr(start, index - start);
    char* end = nullptr;
    std::strtod(text.c_str(), &end);
    if (!end || *end != '\0') {
        throw ScriptParseError("Invalid number: " + text, lineNumber, columnOffset + static_cast<int>(start));
    }
    add(TokenKind::NUMBER, text, lineNumber, columnOffset + static_cast<int>(start));
    return index;
}

size_t Lexer::scanVariable(
    const std::string& line,
    size_t start,
    int lineNumber,
    int columnOffset
) {
    size_t index = start + 1;
    while (index < line.size() && isIdentifierPart(line[index])) ++index;
    if (index == start + 1) {
        throw ScriptParseError("Expected a variable name after '$'", lineNumber, columnOffset + static_cast<int>(start));
    }
    add(
        TokenKind::VARIABLE,
        line.substr(start + 1, index - start - 1),
        lineNumber,
        columnOffset + static_cast<int>(start)
    );
    return index;
}

size_t Lexer::scanImage(
    const std::string& line,
    size_t start,
    int lineNumber,
    int columnOffset
) {
    size_t index = start + 1;
    bool expectPart = true;
    while (index < line.size()) {
        const char c = line[index];
        if (expectPart) {
            if (!isImagePart(c)) break;
            expectPart = false;
            ++index;
        } else if (c == '.') {
            expectPart = true;
            ++index;
        } else if (isImagePart(c)) {
            ++index;
        } else {
            break;
        }
    }
    if (expectPart || index == start + 1) {
        throw ScriptParseError("Invalid image object after '&'", lineNumber, columnOffset + static_cast<int>(start));
    }
    add(
        TokenKind::IMAGE,
        line.substr(start + 1, index - start - 1),
        lineNumber,
        columnOffset + static_cast<int>(start)
    );
    return index;
}

size_t Lexer::scanIdentifier(
    const std::string& line,
    size_t start,
    int lineNumber,
    int columnOffset
) {
    size_t index = start;
    while (index < line.size() && isIdentifierPart(line[index])) ++index;
    const std::string text = line.substr(start, index - start);
    add(
        text == "true" || text == "false" ? TokenKind::BOOLEAN : TokenKind::IDENTIFIER,
        text,
        lineNumber,
        columnOffset + static_cast<int>(start)
    );
    return index;
}

size_t Lexer::scanOperator(
    const std::string& line,
    size_t start,
    int lineNumber,
    int columnOffset
) {
    const int column = columnOffset + static_cast<int>(start);
    const std::string two = line.substr(start, 2);
    if (two == "==") {
        add(TokenKind::EQUAL_EQUAL, two, lineNumber, column);
        return start + 2;
    }
    if (two == "!=") {
        add(TokenKind::BANG_EQUAL, two, lineNumber, column);
        return start + 2;
    }
    if (two == "<=") {
        add(TokenKind::LESS_EQUAL, two, lineNumber, column);
        return start + 2;
    }
    if (two == ">=") {
        add(TokenKind::GREATER_EQUAL, two, lineNumber, column);
        return start + 2;
    }
    if (two == "&&") {
        add(TokenKind::AND_AND, two, lineNumber, column);
        return start + 2;
    }
    if (two == "||") {
        add(TokenKind::OR_OR, two, lineNumber, column);
        return start + 2;
    }

    switch (line[start]) {
        case '+': add(TokenKind::PLUS, "+", lineNumber, column); break;
        case '-': add(TokenKind::MINUS, "-", lineNumber, column); break;
        case '*': add(TokenKind::STAR, "*", lineNumber, column); break;
        case '/': add(TokenKind::SLASH, "/", lineNumber, column); break;
        case '=': add(TokenKind::EQUAL, "=", lineNumber, column); break;
        case '!': add(TokenKind::BANG, "!", lineNumber, column); break;
        case '<': add(TokenKind::LESS, "<", lineNumber, column); break;
        case '>': add(TokenKind::GREATER, ">", lineNumber, column); break;
        case '(': add(TokenKind::LEFT_PAREN, "(", lineNumber, column); break;
        case ')': add(TokenKind::RIGHT_PAREN, ")", lineNumber, column); break;
        case '[': add(TokenKind::LEFT_BRACKET, "[", lineNumber, column); break;
        case ']': add(TokenKind::RIGHT_BRACKET, "]", lineNumber, column); break;
        case ',': add(TokenKind::COMMA, ",", lineNumber, column); break;
        case ':': add(TokenKind::COLON, ":", lineNumber, column); break;
        default:
            throw ScriptParseError(
                std::string("Unexpected character: ") + line[start],
                lineNumber,
                column
            );
    }
    return start + 1;
}

void Lexer::add(TokenKind kind, std::string text, int line, int column) {
    tokenList.push_back(Token{kind, std::move(text), line, column});
}

}  // namespace pcp::script
