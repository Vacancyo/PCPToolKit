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
 * @file Converter.h
 * @brief JSON 与热更新 JSON 的互转。
 *
 * 提供单文件转换、批量扫描输入目录、进度回调和取消能力，接口形式与 RTON 转换一致。
 */
#pragma once

#include <atomic>
#include <cstddef>
#include <functional>
#include <string>
#include <vector>

namespace pcp::hotupdate {

/**
 * @brief 转换参数。
 */
struct ConvertOptions {
    std::vector<std::string> inputs;  ///< 输入的文件或目录。目录按内容挑选可处理文件。
    std::string outDir;               ///< 输出目录。为空则输出在原文件旁边。
    bool recursive = false;           ///< 输入是目录时，是否递归处理子目录。
    int mode = 0;                     ///< 0 按内容判断；1 热更新转 JSON；2 JSON 转热更新。
    std::string key;                  ///< 密钥。为空时使用内置默认密钥。
};

/**
 * @brief 单个文件的处理结果。
 */
struct TaskResult {
    std::string in;          ///< 输入路径。
    std::string out;         ///< 输出路径。无效输入时为空。
    bool ok = false;         ///< 是否成功。
    bool encoded = false;    ///< 成功且输出的是热更新文本。
    std::string message;     ///< 失败原因。成功时为空。
};

/**
 * @brief 进度回调。
 * @param done 已处理个数。
 * @param total 总个数。
 * @param result 本次结果。
 */
using ProgressFn = std::function<void(int done, int total, const TaskResult& result)>;

/**
 * @brief 判断一段文本是否为热更新 JSON。
 * @param text 文件文本内容。
 * @return 是热更新 JSON 返回 true。
 */
bool isHotUpdateText(const std::string& text);

/**
 * @brief 执行批量转换。
 * @param opt 转换参数。
 * @param onProgress 可选。每处理完一个文件（或发现一个无效输入）调用一次。
 * @param cancel 可选。被置为 true 后，在处理下一个文件之前停止。
 * @return 所有已处理项的结果。
 */
std::vector<TaskResult> runConversion(const ConvertOptions& opt,
                                      const ProgressFn& onProgress = nullptr,
                                      const std::atomic<bool>* cancel = nullptr);

}  // namespace pcp::hotupdate
