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
 * @file BatchConvert.h
 * @brief 批量转换公共框架：目录枚举排序与任务执行。
 */
#pragma once

#include <algorithm>
#include <atomic>
#include <exception>
#include <filesystem>
#include <system_error>
#include <vector>

namespace pcp::common {

/**
 * @brief 枚举目录中的普通文件并升序排序。
 * @param dir 待扫描目录。
 * @param recursive 是否递归子目录。
 * @return 排序后的普通文件路径。符号链接与错误处理沿用 std::filesystem 迭代器语义。
 */
inline std::vector<std::filesystem::path> scanSortedRegularFiles(const std::filesystem::path& dir,
                                                                 bool recursive) {
    std::vector<std::filesystem::path> files;
    std::error_code ec;
    if (recursive) {
        for (auto& e : std::filesystem::recursive_directory_iterator(dir, ec))
            if (e.is_regular_file()) files.push_back(e.path());
    } else {
        for (auto& e : std::filesystem::directory_iterator(dir, ec))
            if (e.is_regular_file()) files.push_back(e.path());
    }
    std::sort(files.begin(), files.end());
    return files;
}

/**
 * @brief 执行批量转换任务：先报告无效项，再依次建立输出目录并执行有效任务。
 * @param tasks 待转换任务，任务需提供 in/out 路径且结果为 Result 类型。
 * @param invalid 已判定的无效项结果，先于有效任务报告。
 * @param onProgress 可选进度回调，总数包含 invalid。
 * @param cancel 可选取消标志，在每个有效任务开始前检查。
 * @param execute 格式模块的单项转换回调，负责设置 ok 与格式专属成功标记。
 * @return 按报告顺序排列的全部结果；取消时仅包含已处理项。
 */
template <typename Task, typename Result, typename Progress, typename Execute>
std::vector<Result> runBatch(const std::vector<Task>& tasks, const std::vector<Result>& invalid,
                             const Progress& onProgress, const std::atomic<bool>* cancel,
                             Execute execute) {
    std::vector<Result> results;
    results.reserve(tasks.size() + invalid.size());
    const int total = static_cast<int>(tasks.size() + invalid.size());
    int done = 0;
    auto report = [&](const Result& r) {
        results.push_back(r);
        if (onProgress) onProgress(++done, total, r);
    };
    for (const auto& r : invalid) report(r);
    for (const auto& task : tasks) {
        if (cancel && cancel->load()) break;
        Result r;
        r.in = task.in.u8string();
        r.out = task.out.u8string();
        try {
            if (task.out.has_parent_path()) {
                std::filesystem::create_directories(task.out.parent_path());
            }
            execute(task, r);
        } catch (const std::exception& e) {
            r.message = e.what();
        }
        report(r);
    }
    return results;
}

}  // namespace pcp::common
