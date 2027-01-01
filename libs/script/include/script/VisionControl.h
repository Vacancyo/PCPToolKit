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
 * @file VisionControl.h
 * @brief 视觉搜索的时间预算与取消控制。
 *
 * 所有搜索循环使用 steady_clock 截止时间以及会话级原子取消标志；
 * 检查频率由调用方控制，避免在热点循环中频繁调用 JNI 或系统时钟。
 */
#pragma once

#include <atomic>
#include <chrono>
#include <cstdint>

namespace pcp::script {

/**
 * @brief 搜索被停止的原因。
 */
enum class StopReason {
    NONE,
    TIMEOUT,
    CANCELLED
};

/**
 * @brief 单次原生搜索共享的截止时间与取消标志。
 */
struct SearchControl {
    std::chrono::steady_clock::time_point deadline{};
    bool hasDeadline = false;
    const std::atomic<bool>* cancelFlag = nullptr;
    mutable StopReason reason = StopReason::NONE;

    /**
     * @brief 检查是否应停止搜索。
     * @return 已超时或已取消返回 true。
     */
    bool stopped() const {
        if (reason != StopReason::NONE) return true;
        if (cancelFlag && cancelFlag->load(std::memory_order_relaxed)) {
            reason = StopReason::CANCELLED;
            return true;
        }
        if (hasDeadline && std::chrono::steady_clock::now() >= deadline) {
            reason = StopReason::TIMEOUT;
            return true;
        }
        return false;
    }

    /**
     * @brief 是否因超时停止。
     */
    bool timedOut() const { return reason == StopReason::TIMEOUT; }

    /**
     * @brief 是否因取消停止。
     */
    bool cancelled() const { return reason == StopReason::CANCELLED; }
};

/**
 * @brief 以剩余毫秒数构造搜索控制。
 * @param budgetMillis 剩余预算；大于 0 时启用截止时间，否则不限时。
 * @param cancelFlag 可选的会话取消标志。
 * @return 搜索控制对象。
 */
inline SearchControl makeSearchControl(
    int64_t budgetMillis,
    const std::atomic<bool>* cancelFlag = nullptr
) {
    SearchControl control;
    control.cancelFlag = cancelFlag;
    if (budgetMillis > 0) {
        // 上限避免极值导致时间点溢出；实际调用方预算来自剩余毫秒数。
        constexpr int64_t MAX_BUDGET_MILLIS = 24LL * 60 * 60 * 1000;
        const int64_t bounded = budgetMillis > MAX_BUDGET_MILLIS ? MAX_BUDGET_MILLIS : budgetMillis;
        control.hasDeadline = true;
        control.deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(bounded);
    }
    return control;
}

}  // namespace pcp::script
