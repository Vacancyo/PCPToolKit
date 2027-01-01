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
 * @file Runtime.cpp
 * @brief 脚本运行时实现。
 *
 * 该代码文件实现脚本语句执行、表达式求值、视觉匹配等待、宿主调用和取消检查。
 */
#include "script/Runtime.h"

#include "script/Error.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <optional>
#include <string>
#include <unordered_map>
#include <unordered_set>

namespace pcp::script {
namespace {

/**
 * @brief 取出字符串值。
 * @param value 值。
 * @param line 行号。
 * @return 字符串内容。
 */
std::string string(const Value& value, int line) {
    if (value.kind() != Value::Kind::STRING) {
        throw ScriptRuntimeError("Expected a string", line);
    }
    return value.string();
}

/**
 * @brief 比较两个值。
 * @param op 比较运算符。
 * @param left 左操作数。
 * @param right 右操作数。
 * @param line 行号。
 * @return 比较结果。
 */
bool compareValues(const std::string& op, const Value& left, const Value& right, int line);

bool compareValues(const std::string& op, const Value& left, const Value& right, int line) {
    int comparison = 0;
    if (left.kind() == Value::Kind::NUMBER && right.kind() == Value::Kind::NUMBER) {
        comparison = left.number() < right.number() ? -1 : (left.number() > right.number() ? 1 : 0);
    } else if (left.kind() == Value::Kind::STRING && right.kind() == Value::Kind::STRING) {
        comparison = left.string().compare(right.string());
        comparison = comparison < 0 ? -1 : (comparison > 0 ? 1 : 0);
    } else {
        throw ScriptRuntimeError("Comparison expects two numbers or two strings", line);
    }
    if (op == "<") return comparison < 0;
    if (op == "<=") return comparison <= 0;
    if (op == ">") return comparison > 0;
    return comparison >= 0;
}

/**
 * @brief 判断一个值是否包含在另一个值里。
 * @param container 被查找的值（数组或字符串）。
 * @param needle 要查找的值。
 * @param line 行号。
 * @return 包含返回 true。
 */
bool containsValue(const Value& container, const Value& needle, int line) {
    if (container.kind() == Value::Kind::ARRAY) {
        for (const Value& item : container.items()) {
            if (item == needle) return true;
        }
        return false;
    }
    if (container.kind() == Value::Kind::STRING && needle.kind() == Value::Kind::STRING) {
        return container.string().find(needle.string()) != std::string::npos;
    }
    throw ScriptRuntimeError("'in' expects an array or a string on the right", line);
}

const std::unordered_set<std::string> BUILT_INS{
    "FOUND",
    "MATCH_COUNT",
    "MATCHES",
    "MATCH_X",
    "MATCH_Y",
    "MATCH_CX",
    "MATCH_CY",
    "MATCH_W",
    "MATCH_H",
    "MATCH_SCORE"
};

/** 脚本时长参数上限，避免转 int64 或 deadline 加法溢出。 */
constexpr int64_t MAX_DURATION_MILLIS = std::numeric_limits<int32_t>::max();

/**
 * @brief 判断状态是否为不可重试的永久错误。
 */
bool isPermanentStatus(int status) {
    switch (static_cast<MatchStatus>(status)) {
        case MatchStatus::INVALID_TEMPLATE:
        case MatchStatus::DECODE_FAILED:
        case MatchStatus::INVALID_ROI:
        case MatchStatus::TEMPLATE_TOO_LARGE:
        case MatchStatus::SERVICE_UNAVAILABLE:
        case MatchStatus::SECURE_WINDOW:
        case MatchStatus::NATIVE_ERROR:
            return true;
        case MatchStatus::CANCELLED:
            throw ScriptCancelled();
        default:
            return false;
    }
}

}  // namespace

ScriptRuntime::ScriptRuntime(Host& host) : runtimeHost(host) {}

void ScriptRuntime::execute(const Program& program) {
    executeBlock(program.statements);
}

ScriptRuntime::Flow ScriptRuntime::executeBlock(const Block& statements) {
    for (const auto& statement : statements) {
        checkCancelled();
        const Flow flow = executeStatement(*statement);
        if (flow != Flow::NORMAL) return flow;
    }
    return Flow::NORMAL;
}

ScriptRuntime::Flow ScriptRuntime::executeStatement(const Statement& statement) {
    switch (statement.kind()) {
        case StatementKind::DEFINE: {
            const auto& define = static_cast<const DefineStatement&>(statement);
            if (isBuiltIn(define.name)) {
                throw ScriptRuntimeError(
                    "Cannot define image object " + define.name,
                    define.line
                );
            }
            variables[define.name] = Value::image(define.name, define.text);
            return Flow::NORMAL;
        }
        case StatementKind::LET: {
            const auto& let = static_cast<const LetStatement&>(statement);
            if (isBuiltIn(let.name)) {
                throw ScriptRuntimeError(
                    "Cannot assign to built-in variable $" + let.name,
                    let.line
                );
            }
            variables[let.name] = evaluate(*let.expression);
            return Flow::NORMAL;
        }
        case StatementKind::ASSIGN: {
            const auto& assign = static_cast<const AssignStatement&>(statement);
            assignValue(*assign.target, evaluate(*assign.value));
            return Flow::NORMAL;
        }
        case StatementKind::SPEED: {
            const auto& speed = static_cast<const SpeedStatement&>(statement);
            const double value = number(evaluate(*speed.value), speed.value->line);
            if (!std::isfinite(value) || value < 0.0) {
                throw ScriptRuntimeError("Speed must not be negative", speed.line);
            }
            runtimeHost.setSpeed(value);
            return Flow::NORMAL;
        }
        case StatementKind::FILE: {
            executeFile(static_cast<const FileStatement&>(statement));
            return Flow::NORMAL;
        }
        case StatementKind::PRINT: {
            const auto& print = static_cast<const PrintStatement&>(statement);
            runtimeHost.log(displayText(evaluate(*print.expression)));
            return Flow::NORMAL;
        }
        case StatementKind::WAIT: {
            const auto& wait = static_cast<const WaitStatement&>(statement);
            const double milliseconds = number(evaluate(*wait.milliseconds), wait.line);
            runtimeHost.sleep(duration(milliseconds, wait.line, "wait"));
            return Flow::NORMAL;
        }
        case StatementKind::VISION: {
            executeVision(static_cast<const VisionStatement&>(statement));
            return Flow::NORMAL;
        }
        case StatementKind::TAP: {
            const auto& tap = static_cast<const TapStatement&>(statement);
            const double x = unit(evaluate(*tap.x), tap.x->line);
            const double y = unit(evaluate(*tap.y), tap.y->line);
            runtimeHost.tap(x, y);
            return Flow::NORMAL;
        }
        case StatementKind::SWIPE: {
            const auto& swipe = static_cast<const SwipeStatement&>(statement);
            const double x1 = unit(evaluate(*swipe.x1), swipe.x1->line);
            const double y1 = unit(evaluate(*swipe.y1), swipe.y1->line);
            const double x2 = unit(evaluate(*swipe.x2), swipe.x2->line);
            const double y2 = unit(evaluate(*swipe.y2), swipe.y2->line);
            const int64_t durationMillis = duration(
                number(evaluate(*swipe.duration), swipe.duration->line),
                swipe.line,
                "swipe"
            );
            runtimeHost.swipe(x1, y1, x2, y2, durationMillis);
            return Flow::NORMAL;
        }
        case StatementKind::IF: {
            const auto& ifStatement = static_cast<const IfStatement&>(statement);
            for (const auto& branch : ifStatement.branches) {
                if (truthy(evaluate(*branch.condition))) {
                    return executeBlock(branch.body);
                }
            }
            if (ifStatement.elseBody) return executeBlock(*ifStatement.elseBody);
            return Flow::NORMAL;
        }
        case StatementKind::FOR:
            return executeFor(static_cast<const ForStatement&>(statement));
        case StatementKind::WHILE:
            return executeWhile(static_cast<const WhileStatement&>(statement));
        case StatementKind::BREAK:
            if (loopDepth == 0) {
                throw ScriptRuntimeError("'break' outside a loop", statement.line);
            }
            return Flow::BREAK;
        case StatementKind::CONTINUE:
            if (loopDepth == 0) {
                throw ScriptRuntimeError("'continue' outside a loop", statement.line);
            }
            return Flow::CONTINUE;
        case StatementKind::STOP:
            return Flow::STOP;
    }
    return Flow::NORMAL;
}

void ScriptRuntime::executeVision(const VisionStatement& statement) {
    const Value image = evaluate(*statement.image);
    if (image.kind() != Value::Kind::IMAGE) {
        throw ScriptRuntimeError("Expected an image object", statement.image->line);
    }

    std::array<double, 4> values{};
    for (size_t i = 0; i < values.size(); ++i) {
        const double value = number(evaluate(*statement.values[i]), statement.values[i]->line);
        if (!std::isfinite(value) || value < 0.0 || value > 1.0) {
            throw ScriptRuntimeError(
                "Region coordinates must be between 0 and 1",
                statement.values[i]->line
            );
        }
        values[i] = value;
    }

    NormalizedRect rect;
    if (statement.mode == VisionRegionMode::RECT) {
        if (values[2] <= 0.0 || values[3] <= 0.0) {
            throw ScriptRuntimeError(
                "Rectangle width and height must be positive",
                statement.line
            );
        }
        rect = {values[0], values[1], values[0] + values[2], values[1] + values[3]};
    } else {
        if (values[2] <= values[0] || values[3] <= values[1]) {
            throw ScriptRuntimeError(
                "Right/bottom coordinates must be larger",
                statement.line
            );
        }
        rect = {values[0], values[1], values[2], values[3]};
    }
    constexpr double BOUNDARY_EPSILON = 1e-9;
    if (rect.right > 1.0 + BOUNDARY_EPSILON ||
        rect.bottom > 1.0 + BOUNDARY_EPSILON) {
        if (statement.mode == VisionRegionMode::RECT) {
            throw ScriptRuntimeError(
                "Rectangle extends outside the screen; rect uses x y width height. "
                "Use coord for x y right bottom.",
                statement.line
            );
        }
        throw ScriptRuntimeError(
            "Region must stay inside the screen",
            statement.line
        );
    }
    rect.right = std::min(rect.right, 1.0);
    rect.bottom = std::min(rect.bottom, 1.0);

    constexpr double DEFAULT_THRESHOLD = 0.82;
    const double threshold = statement.threshold
        ? number(evaluate(*statement.threshold), statement.threshold->line)
        : DEFAULT_THRESHOLD;
    if (!std::isfinite(threshold) || threshold < 0.0 || threshold > 1.0) {
        throw ScriptRuntimeError(
            "Match threshold must be between 0 and 1",
            statement.threshold ? statement.threshold->line : statement.line
        );
    }

    const int64_t requestId = ++visionRequestId;
    if (statement.findAll) {
        if (!statement.timeout) {
            auto results = runtimeHost.matchAll(
                image.templateText(),
                statement.color,
                rect,
                threshold,
                SINGLE_ATTEMPT_BUDGET_MILLIS,
                requestId
            );
            checkCancelled();
            applyMatches(std::move(results));
            return;
        }
        const int64_t timeout = duration(
            number(evaluate(*statement.timeout), statement.timeout->line),
            statement.timeout->line,
            "match_all timeout"
        );
        if (timeout <= 0) {
            auto results = runtimeHost.matchAll(
                image.templateText(),
                statement.color,
                rect,
                threshold,
                SINGLE_ATTEMPT_BUDGET_MILLIS,
                requestId
            );
            checkCancelled();
            applyMatches(std::move(results));
            return;
        }
        applyMatches(matchAllWithTimeout(
            image.templateText(),
            statement.color,
            rect,
            timeout,
            threshold,
            requestId
        ));
        return;
    }

    MatchResult result;
    if (!statement.timeout) {
        result = runtimeHost.match(
            image.templateText(),
            statement.color,
            rect,
            threshold,
            SINGLE_ATTEMPT_BUDGET_MILLIS,
            requestId
        );
        checkCancelled();
    } else {
        const int64_t timeout = duration(
            number(evaluate(*statement.timeout), statement.timeout->line),
            statement.timeout->line,
            "match timeout"
        );
        if (timeout <= 0) {
            result = runtimeHost.match(
                image.templateText(),
                statement.color,
                rect,
                threshold,
                SINGLE_ATTEMPT_BUDGET_MILLIS,
                requestId
            );
            checkCancelled();
        } else {
            result = matchWithTimeout(
                image.templateText(),
                statement.color,
                rect,
                timeout,
                threshold,
                requestId
            );
        }
    }
    if (result.status == static_cast<int>(MatchStatus::CANCELLED)) throw ScriptCancelled();
    applyMatch(result);
}

std::vector<MatchResult> ScriptRuntime::matchAllWithTimeout(
    std::string_view templateText,
    bool color,
    const NormalizedRect& rect,
    int64_t timeout,
    double threshold,
    int64_t requestId
) {
    return pollUntil(
        timeout,
        [&](int64_t budget) {
            return runtimeHost.matchAll(templateText, color, rect, threshold, budget, requestId);
        },
        [](const std::vector<MatchResult>& results) { return !results.empty(); },
        [](const std::vector<MatchResult>&) { return false; }
    );
}

MatchResult ScriptRuntime::matchWithTimeout(
    std::string_view templateText,
    bool color,
    const NormalizedRect& rect,
    int64_t timeout,
    double threshold,
    int64_t requestId
) {
    return pollUntil(
        timeout,
        [&](int64_t budget) {
            return runtimeHost.match(templateText, color, rect, threshold, budget, requestId);
        },
        [](const MatchResult& result) { return result.found; },
        [](const MatchResult& result) { return isPermanentStatus(result.status); }
    );
}

void ScriptRuntime::applyMatch(const MatchResult& result) {
    applyMatches(
        result.found
            ? std::vector<MatchResult>{result}
            : std::vector<MatchResult>{}
    );
}

void ScriptRuntime::applyMatches(std::vector<MatchResult> matches) {
    matchResults = std::move(matches);
    const MatchResult result = matchResults.empty() ? MatchResult{} : matchResults.front();
    matchFound = result.found;
    if (result.found) {
        matchLeft = result.left;
        matchTop = result.top;
        matchWidth = result.width;
        matchHeight = result.height;
        matchScore = result.score;
    } else {
        matchLeft = 0.0;
        matchTop = 0.0;
        matchWidth = 0.0;
        matchHeight = 0.0;
        matchScore = 0.0;
    }
}

ScriptRuntime::Flow ScriptRuntime::executeFor(const ForStatement& statement) {
    if (isBuiltIn(statement.variable)) {
        throw ScriptRuntimeError(
            "Cannot assign to built-in variable $" + statement.variable,
            statement.line
        );
    }
    const Value iterable = evaluate(*statement.iterable);
    if (iterable.kind() != Value::Kind::ARRAY) {
        throw ScriptRuntimeError("'for' expects an array", statement.iterable->line);
    }

    ++loopDepth;
    try {
        for (const Value& item : iterable.items()) {
            checkCancelled();
            variables[statement.variable] = item;
            const Flow flow = executeBlock(statement.body);
            if (flow == Flow::BREAK) break;
            if (flow == Flow::STOP) {
                --loopDepth;
                return Flow::STOP;
            }
        }
    } catch (...) {
        --loopDepth;
        throw;
    }
    --loopDepth;
    return Flow::NORMAL;
}

ScriptRuntime::Flow ScriptRuntime::executeWhile(const WhileStatement& statement) {
    ++loopDepth;
    try {
        while (truthy(evaluate(*statement.condition))) {
            checkCancelled();
            const Flow flow = executeBlock(statement.body);
            if (flow == Flow::BREAK) break;
            if (flow == Flow::STOP) {
                --loopDepth;
                return Flow::STOP;
            }
        }
    } catch (...) {
        --loopDepth;
        throw;
    }
    --loopDepth;
    return Flow::NORMAL;
}

Value ScriptRuntime::evaluate(const Expr& expression) {
    switch (expression.kind()) {
        case ExprKind::LITERAL:
            return static_cast<const LiteralExpr&>(expression).value;
        case ExprKind::VARIABLE:
            return readVariable(static_cast<const VariableExpr&>(expression));
        case ExprKind::CHAIN:
            return evaluateChain(static_cast<const ChainExpr&>(expression));
        case ExprKind::CALL:
            return evaluateCall(static_cast<const CallExpr&>(expression));
        case ExprKind::IMAGE: {
            const auto& image = static_cast<const ImageExpr&>(expression);
            const auto it = variables.find(image.name);
            if (it == variables.end() || it->second.kind() != Value::Kind::IMAGE) {
                throw ScriptRuntimeError("Undefined image object: &" + image.name, image.line);
            }
            return it->second;
        }
        case ExprKind::ARRAY: {
            const auto& array = static_cast<const ArrayExpr&>(expression);
            std::vector<Value> items;
            items.reserve(array.items.size());
            for (const auto& item : array.items) items.push_back(evaluate(*item));
            return Value::array(std::move(items));
        }
        case ExprKind::UNARY:
            return evaluateUnary(static_cast<const UnaryExpr&>(expression));
        case ExprKind::BINARY:
            return evaluateBinary(static_cast<const BinaryExpr&>(expression));
        case ExprKind::INDEX: {
            const auto& index = static_cast<const IndexExpr&>(expression);
            const Value target = evaluate(*index.target);
            if (target.kind() != Value::Kind::ARRAY) {
                throw ScriptRuntimeError("Index target must be an array", index.line);
            }
            const long long position = static_cast<long long>(
                number(evaluate(*index.index), index.index->line)
            );
            if (position < 0 ||
                static_cast<size_t>(position) >= target.items().size()) {
                throw ScriptRuntimeError("Array index out of range", index.line);
            }
            return target.items()[static_cast<size_t>(position)];
        }
    }
    throw ScriptRuntimeError("Unknown expression", expression.line);
}

Value ScriptRuntime::readVariable(const VariableExpr& expression) {
    if (auto builtin = builtIn(expression.name)) return *builtin;
    const auto it = variables.find(expression.name);
    if (it == variables.end()) {
        throw ScriptRuntimeError("Unknown variable $" + expression.name, expression.line);
    }
    return it->second;
}

std::optional<Value> ScriptRuntime::builtIn(const std::string& name) const {
    if (name == "FOUND") return Value::boolean(matchFound);
    if (name == "MATCH_COUNT") {
        return Value::number(static_cast<double>(matchResults.size()));
    }
    if (name == "MATCHES") {
        std::vector<Value> values;
        values.reserve(matchResults.size());
        for (const auto& match : matchResults) {
            values.push_back(Value::array({
                Value::number(match.left),
                Value::number(match.top),
                Value::number(match.width),
                Value::number(match.height),
                Value::number(match.score)
            }));
        }
        return Value::array(std::move(values));
    }
    if (name == "MATCH_X") return Value::number(matchLeft);
    if (name == "MATCH_Y") return Value::number(matchTop);
    if (name == "MATCH_CX") return Value::number(matchLeft + matchWidth / 2.0);
    if (name == "MATCH_CY") return Value::number(matchTop + matchHeight / 2.0);
    if (name == "MATCH_W") return Value::number(matchWidth);
    if (name == "MATCH_H") return Value::number(matchHeight);
    if (name == "MATCH_SCORE") return Value::number(matchScore);
    return std::nullopt;
}

bool ScriptRuntime::isBuiltIn(const std::string& name) const {
    return BUILT_INS.count(name) != 0;
}

Value ScriptRuntime::evaluateUnary(const UnaryExpr& expression) {
    const Value operand = evaluate(*expression.operand);
    if (expression.op == "-") return Value::number(-number(operand, expression.line));
    if (expression.op == "+") return Value::number(number(operand, expression.line));
    if (expression.op == "not") return Value::boolean(!truthy(operand));
    throw ScriptRuntimeError("Unknown unary operator " + expression.op, expression.line);
}

std::string ScriptRuntime::sandboxPath(const std::string& path, int line) const {
    if (path.empty() || path.front() != '/') {
        throw ScriptRuntimeError("Path must start with '/'", line);
    }
    static const char* ROOTS[] = {"/data/app", "/data/user/0", "/storage/emulated/0"};
    bool allowed = false;
    for (const char* root : ROOTS) {
        const size_t length = std::string(root).size();
        if (path.compare(0, length, root) != 0) continue;
        if (path.size() == length || path[length] == '/') {
            allowed = true;
            break;
        }
    }
    if (!allowed) {
        throw ScriptRuntimeError(
            "Path must be under /data/app, /data/user/0 or /storage/emulated/0",
            line
        );
    }
    // 不允许跳出根目录的片段
    size_t start = 0;
    while (start <= path.size()) {
        const size_t end = path.find('/', start);
        const std::string part = path.substr(
            start, end == std::string::npos ? std::string::npos : end - start
        );
        if (part == "..") throw ScriptRuntimeError("Path cannot contain '..'", line);
        if (end == std::string::npos) break;
        start = end + 1;
    }
    return path;
}

void ScriptRuntime::executeFile(const FileStatement& statement) {
    const std::string path = sandboxPath(
        string(evaluate(*statement.path), statement.path->line),
        statement.path->line
    );
    switch (statement.action) {
        case FileAction::CREATE_FILE: {
            const std::string text = string(evaluate(*statement.text), statement.text->line);
            runtimeHost.writeTextFile(path, text);
            return;
        }
        case FileAction::CREATE_FOLDER:
            runtimeHost.makeFolder(path);
            return;
        case FileAction::DELETE_FILE:
            runtimeHost.removePath(path, false);
            return;
        case FileAction::DELETE_FOLDER:
            runtimeHost.removePath(path, true);
            return;
    }
}

void ScriptRuntime::assignValue(const Expr& target, const Value& value) {
    if (target.kind() == ExprKind::VARIABLE) {
        const auto& variable = static_cast<const VariableExpr&>(target);
        if (isBuiltIn(variable.name)) {
            throw ScriptRuntimeError(
                "Cannot assign to built-in variable $" + variable.name,
                variable.line
            );
        }
        if (variables.find(variable.name) == variables.end()) {
            throw ScriptRuntimeError("Undefined variable $" + variable.name, variable.line);
        }
        variables[variable.name] = value;
        return;
    }
    if (target.kind() == ExprKind::INDEX) {
        const auto& index = static_cast<const IndexExpr&>(target);
        if (index.target->kind() != ExprKind::VARIABLE) {
            throw ScriptRuntimeError("Only $var[index] can be assigned", index.line);
        }
        const auto& variable = static_cast<const VariableExpr&>(*index.target);
        if (isBuiltIn(variable.name)) {
            throw ScriptRuntimeError(
                "Cannot assign to built-in variable $" + variable.name,
                variable.line
            );
        }
        const auto found = variables.find(variable.name);
        if (found == variables.end() || found->second.kind() != Value::Kind::ARRAY) {
            throw ScriptRuntimeError("$" + variable.name + " is not an array", variable.line);
        }
        const int position = static_cast<int>(number(evaluate(*index.index), index.index->line));
        std::vector<Value> items = found->second.items();
        if (position < 0 || static_cast<size_t>(position) >= items.size()) {
            throw ScriptRuntimeError("Array index out of range", index.index->line);
        }
        items[static_cast<size_t>(position)] = value;
        variables[variable.name] = Value::array(std::move(items));
        return;
    }
    throw ScriptRuntimeError("Invalid assignment target", target.line);
}

Value ScriptRuntime::evaluateChain(const ChainExpr& expression) {
    Value left = evaluate(*expression.first);
    for (size_t i = 0; i < expression.ops.size(); ++i) {
        const Value right = evaluate(*expression.operands[i]);
        const std::string& op = expression.ops[i];
        const bool ok = op == "==" ? left == right
                      : op == "!=" ? left != right
                      : op == "in" ? containsValue(right, left, expression.line)
                      : compareValues(op, left, right, expression.line);
        if (!ok) return Value::boolean(false);
        left = right;
    }
    return Value::boolean(true);
}

Value ScriptRuntime::evaluateCall(const CallExpr& expression) {
    if (expression.name == "len") {
        if (expression.args.size() != 1) {
            throw ScriptRuntimeError("len expects exactly 1 argument", expression.line);
        }
        const Value value = evaluate(*expression.args[0]);
        if (value.kind() == Value::Kind::ARRAY) return Value::number(value.items().size());
        if (value.kind() == Value::Kind::STRING) return Value::number(value.string().size());
        throw ScriptRuntimeError("len expects an array or a string", expression.line);
    }
    if (expression.name == "range") {
        if (expression.args.empty() || expression.args.size() > 3) {
            throw ScriptRuntimeError("range expects 1 to 3 arguments", expression.line);
        }
        std::vector<double> values;
        values.reserve(expression.args.size());
        for (const auto& arg : expression.args) {
            values.push_back(number(evaluate(*arg), arg->line));
        }
        double start = 0.0;
        double end = 0.0;
        double step = 1.0;
        if (values.size() == 1) {
            end = values[0];
        } else {
            start = values[0];
            end = values[1];
            if (values.size() == 3) step = values[2];
        }
        if (step == 0.0) throw ScriptRuntimeError("range step cannot be zero", expression.line);
        constexpr size_t LIMIT = 1'000'000;
        std::vector<Value> items;
        if (step > 0.0) {
            for (double value = start; value < end; value += step) {
                if (items.size() >= LIMIT) break;
                items.push_back(Value::number(value));
            }
        } else {
            for (double value = start; value > end; value += step) {
                if (items.size() >= LIMIT) break;
                items.push_back(Value::number(value));
            }
        }
        return Value::array(std::move(items));
    }
    throw ScriptRuntimeError("Unknown function " + expression.name, expression.line);
}

Value ScriptRuntime::evaluateBinary(const BinaryExpr& expression) {
    if (expression.op == "and") {
        const Value left = evaluate(*expression.left);
        return Value::boolean(truthy(left) && truthy(evaluate(*expression.right)));
    }
    if (expression.op == "or") {
        const Value left = evaluate(*expression.left);
        return Value::boolean(truthy(left) || truthy(evaluate(*expression.right)));
    }

    const Value left = evaluate(*expression.left);
    const Value right = evaluate(*expression.right);
    if (expression.op == "+") {
        if (left.kind() == Value::Kind::STRING || right.kind() == Value::Kind::STRING) {
            return Value::string(displayText(left) + displayText(right));
        }
        if (left.kind() == Value::Kind::NUMBER && right.kind() == Value::Kind::NUMBER) {
            return Value::number(left.number() + right.number());
        }
        if (left.kind() == Value::Kind::ARRAY && right.kind() == Value::Kind::ARRAY) {
            std::vector<Value> items = left.items();
            items.insert(items.end(), right.items().begin(), right.items().end());
            return Value::array(std::move(items));
        }
        throw ScriptRuntimeError("'+' expects numbers, strings, or arrays", expression.line);
    }
    if (expression.op == "-") {
        return Value::number(number(left, expression.line) - number(right, expression.line));
    }
    if (expression.op == "*") {
        return Value::number(number(left, expression.line) * number(right, expression.line));
    }
    if (expression.op == "/") {
        const double divisor = number(right, expression.line);
        if (divisor == 0.0) throw ScriptRuntimeError("Division by zero", expression.line);
        return Value::number(number(left, expression.line) / divisor);
    }
    if (expression.op == "==") return Value::boolean(left == right);
    if (expression.op == "!=") return Value::boolean(left != right);
    if (expression.op == "<" || expression.op == "<=" ||
        expression.op == ">" || expression.op == ">=") {
        return Value::boolean(compareValues(expression.op, left, right, expression.line));
    }
    throw ScriptRuntimeError("Unknown operator " + expression.op, expression.line);
}

double ScriptRuntime::number(const Value& value, int line) const {
    if (value.kind() != Value::Kind::NUMBER) throw ScriptRuntimeError("Expected a number", line);
    return value.number();
}

double ScriptRuntime::unit(const Value& value, int line) const {
    const double result = number(value, line);
    if (!std::isfinite(result) || result < 0.0 || result > 1.0) {
        throw ScriptRuntimeError("Coordinate must be between 0 and 1", line);
    }
    return result;
}

int64_t ScriptRuntime::duration(double value, int line, std::string_view label) const {
    if (!std::isfinite(value) || value < 0.0 ||
        value > static_cast<double>(MAX_DURATION_MILLIS)) {
        throw ScriptRuntimeError(std::string(label) + " must be a non-negative duration", line);
    }
    return static_cast<int64_t>(value);
}

void ScriptRuntime::checkCancelled() const {
    if (runtimeHost.cancelled()) throw ScriptCancelled();
}

}  // namespace pcp::script
