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
 * @file Runtime.h
 * @brief 脚本运行时接口。
 *
 * 该代码文件声明脚本运行宿主、视觉匹配结果、运行时错误处理和脚本执行接口。
 */
#pragma once

#include "script/Ast.h"

#include <algorithm>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <unordered_map>
#include <vector>

namespace pcp::script {

/**
 * @brief 单次视觉识别尝试的独立安全上限（毫秒）。
 *
 * 默认兼容模式下，PCS timeout 是轮询窗口，单次 fetch 仍可有界完成。
 */
constexpr int64_t SINGLE_ATTEMPT_BUDGET_MILLIS = 5'000;

/**
 * @brief 视觉匹配状态码（与 Kotlin VisionStatusCode 及原生状态值一致）。
 */
enum class MatchStatus : int {
    FOUND = 0,
    BELOW_THRESHOLD = 1,
    INVALID_TEMPLATE = 2,
    DECODE_FAILED = 3,
    INVALID_ROI = 4,
    TEMPLATE_TOO_LARGE = 5,
    INVALID_FRAME = 6,
    CAPTURE_FAILED = 7,
    RATE_LIMITED = 8,
    SERVICE_UNAVAILABLE = 9,
    SECURE_WINDOW = 10,
    TIMEOUT = 11,
    CANCELLED = 12,
    NATIVE_ERROR = 13,
    SEARCH_INCOMPLETE = 14
};

/**
 * @brief 以 0 至 1 的比例坐标表示的屏幕区域。
 */
struct NormalizedRect {
    double left;
    double top;
    double right;
    double bottom;
};

/**
 * @brief 模板匹配结果。
 */
struct MatchResult {
    bool found = false;
    double left = 0.0;
    double top = 0.0;
    double width = 0.0;
    double height = 0.0;
    double score = 0.0;
    int status = static_cast<int>(MatchStatus::BELOW_THRESHOLD);
};

/**
 * @brief 脚本运行时需要宿主提供的取消、计时、日志、输入、休眠和视觉匹配能力。
 */
class Host {
public:
    virtual ~Host() = default;

    /**
     * @brief 查询脚本是否已被取消。
     * @return 已取消返回 true。
     */
    virtual bool cancelled() const = 0;

    /**
     * @brief 获取宿主当前时间。
     * @return 自某一固定起点以来的毫秒数。
     */
    virtual int64_t nowMillis() const = 0;

    /**
     * @brief 输出脚本日志。
     * @param message 日志文本。
     */
    virtual void log(std::string_view message) = 0;

    /**
     * @brief 让当前脚本线程休眠。
     * @param milliseconds 休眠毫秒数。
     */
    virtual void sleep(int64_t milliseconds) = 0;

    /**
     * @brief 在归一化屏幕坐标处执行单击。
     * @param x 横坐标。
     * @param y 纵坐标。
     */
    virtual void tap(double x, double y) = 0;

    /**
     * @brief 执行归一化坐标之间的滑动。
     * @param x1 起点横坐标。
     * @param y1 起点纵坐标。
     * @param x2 终点横坐标。
     * @param y2 终点纵坐标。
     * @param durationMillis 滑动持续时间，单位为毫秒。
     */
    virtual void swipe(double x1, double y1, double x2, double y2, int64_t durationMillis) = 0;

    /**
     * @brief 修改沙箱内应用的运行速度。
     * @param speed 倍速，必须为非负数。
     */
    virtual void setSpeed(double speed) = 0;

    /**
     * @brief 在沙箱目录下写入 UTF-8 文本文件，已存在则覆盖。
     * @param path 以斜杠开头的沙箱路径。
     * @param text 文件内容。
     */
    virtual void writeTextFile(std::string_view path, std::string_view text) = 0;

    /**
     * @brief 在沙箱目录下创建文件夹，父目录一并创建，已存在则跳过。
     * @param path 以斜杠开头的沙箱路径。
     */
    virtual void makeFolder(std::string_view path) = 0;

    /**
     * @brief 删除沙箱目录下的文件或文件夹。
     * @param path 以斜杠开头的沙箱路径。
     * @param folder true 递归删除文件夹，false 只删文件。
     */
    virtual void removePath(std::string_view path, bool folder) = 0;

    /**
     * @brief 在指定屏幕区域内查找模板图像。
     * @param templateText 编码后的模板文本。
     * @param color 是否比较颜色。
     * @param region 归一化匹配区域。
     * @param threshold 命中最低评分。
     * @return 模板匹配结果。
     */
    virtual MatchResult match(
        std::string_view templateText,
        bool color,
        const NormalizedRect& region,
        double threshold,
        int64_t budgetMillis,
        int64_t requestId
    ) = 0;

    /**
     * @brief 查找区域内所有达到阈值的非重叠模板。
     * @param threshold 命中最低评分。
     */
    virtual std::vector<MatchResult> matchAll(
        std::string_view templateText,
        bool color,
        const NormalizedRect& region,
        double threshold,
        int64_t budgetMillis,
        int64_t requestId
    ) = 0;

    /**
     * @brief 是否启用严格的视觉全链路总预算模式。
     *
     * 默认 false 保持 PCS 兼容语义：timeout 仅限制开始新的轮询，单次识别在
     * kSingleAttemptBudgetMillis 内可完成；设为 true 时 timeout 同时作为每次
     * fetch 的剩余预算并丢弃超过截止时间的迟到结果（显式可选模式）。
     */
    virtual bool strictVisionBudget() const { return false; }
};

/**
 * @brief 解释并执行脚本语法树，同时维护变量、控制流和视觉匹配状态。
 */
class ScriptRuntime {
public:

    /**
     * @brief 构造脚本运行时。
     * @param host 脚本宿主。
     */
    explicit ScriptRuntime(Host& host);

    /**
     * @brief 执行完整的脚本程序。
     * @param program 待执行的程序语法树。
     */
    void execute(const Program& program);

private:

    /**
     * @brief 脚本语句块执行后的控制流状态。
     */
    enum class Flow {
        NORMAL,
        BREAK,
        CONTINUE,
        STOP
    };

    Host& runtimeHost;
    int loopDepth = 0;
    int64_t visionRequestId = 0;
    bool matchFound = false;
    double matchLeft = 0.0;
    double matchTop = 0.0;
    double matchWidth = 0.0;
    double matchHeight = 0.0;
    double matchScore = 0.0;
    std::vector<MatchResult> matchResults;
    std::unordered_map<std::string, Value> variables;

    /**
     * @brief 按顺序执行一组语句。
     * @param statements 待执行的语句列表。
     * @return 语句块执行后的控制流状态。
     */
    Flow executeBlock(const Block& statements);

    /**
     * @brief 执行单条语句。
     * @param statement 待执行的语句。
     * @return 语句执行后的控制流状态。
     */
    Flow executeStatement(const Statement& statement);

    /**
     * @brief 执行数组遍历循环。
     * @param statement 循环语句。
     * @return 循环结束后的控制流状态。
     */
    Flow executeFor(const ForStatement& statement);

    /**
     * @brief 执行条件循环。
     * @param statement 循环语句。
     * @return 循环结束后的控制流状态。
     */
    Flow executeWhile(const WhileStatement& statement);

    /**
     * @brief 执行视觉查找或等待命中语句。
     * @param statement 视觉语句。
     */
    void executeVision(const VisionStatement& statement);

    /**
     * @brief 把匹配结果写入内置变量。
     * @param result 匹配结果。
     */
    void applyMatch(const MatchResult& result);

    /**
     * @brief 把全部匹配结果写入内置变量。
     */
    void applyMatches(std::vector<MatchResult> matches);

    /**
     * @brief 计算表达式的值。
     * @param expression 表达式节点。
     * @return 表达式结果。
     */
    Value evaluate(const Expr& expression);

    /**
     * @brief 在超时时间内反复采样，直到满足条件或超时。
     * @param timeout 最长等待毫秒数。
     * @param fetch 每次采样。
     * @param accept 判断采样结果是否可以返回。
     * @return 最后一次采样结果。
     */
    template <class Fetch, class Accept, class Permanent>
    auto pollUntil(
        int64_t timeout,
        Fetch fetch,
        Accept accept,
        Permanent permanent
    ) -> decltype(fetch(int64_t{})) {
        using Result = decltype(fetch(int64_t{}));
        const int64_t start = runtimeHost.nowMillis();
        const int64_t maxTime = std::numeric_limits<int64_t>::max();
        const int64_t deadline = timeout > maxTime - start ? maxTime : start + timeout;
        const auto remaining = [&]() -> int64_t {
            const int64_t now = runtimeHost.nowMillis();
            if (now >= deadline) return 0;
            return deadline - now;
        };
        if (runtimeHost.strictVisionBudget()) {
            // 显式严格模式：timeout 是整次 fetch 的剩余预算，迟到成功不采纳。
            for (;;) {
                checkCancelled();
                const int64_t left = remaining();
                if (left <= 0) return Result{};
                Result value = fetch(left);
                checkCancelled();
                if (permanent(value)) return value;
                if (remaining() <= 0) return Result{};
                if (accept(value)) return value;
                runtimeHost.sleep(std::min<int64_t>(100, remaining()));
            }
        }
        // 旧 PCS 兼容模式：timeout 是继续轮询的窗口；首次 fetch 无条件获得一次尝试。
        bool first = true;
        for (;;) {
            checkCancelled();
            const int64_t now = runtimeHost.nowMillis();
            const int64_t elapsed = now >= start ? now - start : 0;
            if (!first && elapsed >= timeout) break;
            first = false;
            Result value = fetch(SINGLE_ATTEMPT_BUDGET_MILLIS);
            checkCancelled();
            if (permanent(value)) return value;
            if (accept(value)) return value;
            const int64_t after = runtimeHost.nowMillis();
            const int64_t elapsedAfter = after >= start ? after - start : 0;
            const int64_t left = timeout > elapsedAfter ? timeout - elapsedAfter : 0;
            if (left <= 0) break;
            runtimeHost.sleep(std::min<int64_t>(100, left));
        }
        return Result{};
    }

    /**
     * @brief 在超时时间内轮询全部匹配。
     */
    std::vector<MatchResult> matchAllWithTimeout(
        std::string_view templateText,
        bool color,
        const NormalizedRect& rect,
        int64_t timeout,
        double threshold,
        int64_t requestId
    );

    /**
     * @brief 在超时时间内轮询单次匹配。
     */
    MatchResult matchWithTimeout(
        std::string_view templateText,
        bool color,
        const NormalizedRect& rect,
        int64_t timeout,
        double threshold,
        int64_t requestId
    );

    /**
     * @brief 执行文件与目录操作。
     * @param statement 文件操作语句。
     */
    void executeFile(const FileStatement& statement);

    /**
     * @brief 校验并返回合法的沙箱路径。
     * @param path 脚本给出的路径。
     * @param line 行号。
     * @return 校验通过的路径。
     */
    std::string sandboxPath(const std::string& path, int line) const;

    /**
     * @brief 计算连写比较表达式。
     * @param expression 连写比较表达式节点。
     * @return 表达式结果。
     */
    Value evaluateChain(const ChainExpr& expression);

    /**
     * @brief 执行内置函数调用。
     * @param expression 调用表达式节点。
     * @return 调用结果。
     */
    Value evaluateCall(const CallExpr& expression);

    /**
     * @brief 计算一元表达式。
     * @param expression 一元表达式节点。
     * @return 表达式结果。
     */
    Value evaluateUnary(const UnaryExpr& expression);

    /**
     * @brief 计算二元表达式。
     * @param expression 二元表达式节点。
     * @return 表达式结果。
     */
    Value evaluateBinary(const BinaryExpr& expression);

    /**
     * @brief 执行赋值语句。
     * @param target 赋值目标。
     * @param value 赋的值。
     */
    void assignValue(const Expr& target, const Value& value);

    /**
     * @brief 读取变量值。
     * @param expression 变量表达式节点。
     * @return 变量值。
     */
    Value readVariable(const VariableExpr& expression);

    /**
     * @brief 查询视觉匹配产生的内置变量。
     * @param name 变量名。
     * @return 存在时返回变量值。
     */
    std::optional<Value> builtIn(const std::string& name) const;

    /**
     * @brief 判断名称是否为内置变量。
     * @param name 变量名。
     * @return 是内置变量返回 true。
     */
    bool isBuiltIn(const std::string& name) const;

    /**
     * @brief 把值转换为数字。
     * @param value 待转换的值。
     * @param line 出错时使用的脚本行号。
     * @return 数字结果。
     */
    double number(const Value& value, int line) const;

    /**
     * @brief 把值转换为 0 至 1 的归一化坐标。
     * @param value 待转换的值。
     * @param line 出错时使用的脚本行号。
     * @return 归一化坐标。
     */
    double unit(const Value& value, int line) const;

    /**
     * @brief 把值转换为非负毫秒数。
     * @param value 待转换的值。
     * @param line 出错时使用的脚本行号。
     * @param label 用于错误提示的名称。
     * @return 毫秒数。
     */
    int64_t duration(double value, int line, std::string_view label) const;

    /**
     * @brief 检查脚本是否已被取消。
     */
    void checkCancelled() const;
};

}  // namespace pcp::script
