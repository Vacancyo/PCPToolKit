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

/**
 * @brief 统计文本中三引号出现的次数。
 * @param text 文本。
 * @return 出现次数。
 */
size_t countTripleQuote(const std::string& text) {
    size_t count = 0;
    for (size_t i = 0; i + 2 < text.size(); ++i) {
        if (text[i] == '\'' && text[i + 1] == '\'' && text[i + 2] == '\'') {
            ++count;
            i += 2;
        }
    }
    return count;
}

}  // namespace

std::vector<Token> Lexer::tokenize() {
    size_t position = 0;
    int lineNumber = 1;
    while (position <= source_.size()) {
        const size_t newline = source_.find('\n', position);
        const size_t end = newline == std::string::npos ? source_.size() : newline;
        std::string raw = source_.substr(position, end - position);
        if (!raw.empty() && raw.back() == '\r') raw.pop_back();

        size_t offset = 0;
        int indent = 0;
        while (offset < raw.size() && (raw[offset] == ' ' || raw[offset] == '\t')) {
            indent += raw[offset] == '\t' ? 4 : 1;
            ++offset;
        }
        std::string content = raw.substr(offset);
        bool advancedPastBlock = false;
        // 三引号字符串可以跨行：把后续行原样拼进来，直到出现结束的三引号
        if (countTripleQuote(content) % 2 == 1) {
            if (newline == std::string::npos) {
                throw ScriptParseError("Unterminated multi-line string", lineNumber, 1);
            }
            position = newline + 1;   // 移到下一行行首
            ++lineNumber;
            for (;;) {
                const size_t lineEnd = source_.find('\n', position);
                std::string next = source_.substr(
                    position,
                    lineEnd == std::string::npos ? std::string::npos : lineEnd - position
                );
                if (!next.empty() && next.back() == '\r') next.pop_back();
                content += "\n";
                content += next;
                if (lineEnd == std::string::npos) {
                    position = source_.size();
                    ++lineNumber;
                    if (countTripleQuote(next) % 2 == 1) break;
                    throw ScriptParseError("Unterminated multi-line string", lineNumber, 1);
                }
                position = lineEnd + 1;
                ++lineNumber;
                if (countTripleQuote(next) % 2 == 1) break;
            }
            advancedPastBlock = true;
        }
        if (!content.empty() && content[0] != '#') {
            if (indent > indents_.back()) {
                indents_.push_back(indent);
                add(TokenKind::Indent, std::to_string(indent), lineNumber, 1);
            } else if (indent < indents_.back()) {
                while (indent < indents_.back()) {
                    indents_.pop_back();
                    add(TokenKind::Dedent, std::to_string(indent), lineNumber, 1);
                }
                if (indent != indents_.back()) {
                    throw ScriptParseError("Inconsistent indentation", lineNumber, 1);
                }
            }
            scanLine(content, lineNumber, static_cast<int>(offset) + 1);
            add(TokenKind::Newline, "\n", lineNumber, static_cast<int>(raw.size()) + 1);
        }

        if (!advancedPastBlock) {
            if (newline == std::string::npos) break;
            position = newline + 1;
            ++lineNumber;
        } else if (position >= source_.size()) {
            break;
        }

    }

    while (indents_.size() > 1) {
        indents_.pop_back();
        add(TokenKind::Dedent, "0", lineNumber, 1);
    }
    add(TokenKind::End, "", lineNumber, 1);
    return std::move(tokens_);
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
    // 三引号：多行字符串，内容不转义，原样保留（含换行和缩进）
    if (start + 2 < line.size() && line[start + 1] == '\'' && line[start + 2] == '\'') {
        std::string value;
        size_t index = start + 3;
        while (index < line.size()) {
            if (line[index] == '\'' && index + 2 < line.size() &&
                line[index + 1] == '\'' && line[index + 2] == '\'') {
                add(TokenKind::String, std::move(value), lineNumber,
                    columnOffset + static_cast<int>(start));
                return index + 3;
            }
            value += line[index];
            ++index;
        }
        throw ScriptParseError("Unterminated multi-line string", lineNumber,
                               columnOffset + static_cast<int>(start));
    }

    const char quote = line[start];
    std::string value;
    size_t index = start + 1;
    while (index < line.size()) {
        const char c = line[index];
        if (c == quote) {
            add(TokenKind::String, std::move(value), lineNumber, columnOffset + static_cast<int>(start));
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
    add(TokenKind::Number, text, lineNumber, columnOffset + static_cast<int>(start));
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
        TokenKind::Variable,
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
        TokenKind::Image,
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
        text == "true" || text == "false" ? TokenKind::Boolean : TokenKind::Identifier,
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
        add(TokenKind::EqualEqual, two, lineNumber, column);
        return start + 2;
    }
    if (two == "!=") {
        add(TokenKind::BangEqual, two, lineNumber, column);
        return start + 2;
    }
    if (two == "<=") {
        add(TokenKind::LessEqual, two, lineNumber, column);
        return start + 2;
    }
    if (two == ">=") {
        add(TokenKind::GreaterEqual, two, lineNumber, column);
        return start + 2;
    }
    if (two == "&&") {
        add(TokenKind::AndAnd, two, lineNumber, column);
        return start + 2;
    }
    if (two == "||") {
        add(TokenKind::OrOr, two, lineNumber, column);
        return start + 2;
    }

    switch (line[start]) {
        case '+': add(TokenKind::Plus, "+", lineNumber, column); break;
        case '-': add(TokenKind::Minus, "-", lineNumber, column); break;
        case '*': add(TokenKind::Star, "*", lineNumber, column); break;
        case '/': add(TokenKind::Slash, "/", lineNumber, column); break;
        case '=': add(TokenKind::Equal, "=", lineNumber, column); break;
        case '!': add(TokenKind::Bang, "!", lineNumber, column); break;
        case '<': add(TokenKind::Less, "<", lineNumber, column); break;
        case '>': add(TokenKind::Greater, ">", lineNumber, column); break;
        case '(': add(TokenKind::LeftParen, "(", lineNumber, column); break;
        case ')': add(TokenKind::RightParen, ")", lineNumber, column); break;
        case '[': add(TokenKind::LeftBracket, "[", lineNumber, column); break;
        case ']': add(TokenKind::RightBracket, "]", lineNumber, column); break;
        case ',': add(TokenKind::Comma, ",", lineNumber, column); break;
        case ':': add(TokenKind::Colon, ":", lineNumber, column); break;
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
    tokens_.push_back(Token{kind, std::move(text), line, column});
}

}  // namespace pcp::script
