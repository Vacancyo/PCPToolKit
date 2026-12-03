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
 * @file Converter.cpp
 * @brief JSON 与热更新 JSON 的互转实现。
 */
#include "hotupdate/Converter.h"

#include <algorithm>
#include <cctype>
#include <filesystem>
#include <stdexcept>
#include <system_error>

#include "common/FileIO.h"
#include "common/I18n.h"
#include "hotupdate/Base64.h"
#include "hotupdate/Crypto.h"

namespace pcp::hotupdate {

namespace fs = std::filesystem;

namespace {

/**
 * @brief 待转换的内部任务。
 */
struct Task {
    fs::path in;   ///< 输入文件
    fs::path out;  ///< 输出文件
    int mode;      ///< 1 解码；2 编码
};

/**
 * @brief 去掉文本首尾空白。
 * @param text 原始文本。
 * @return 去掉空白后的文本。
 */
std::string trim(const std::string& text) {
    size_t begin = 0;
    size_t end = text.size();
    while (begin < end && std::isspace(static_cast<unsigned char>(text[begin]))) begin++;
    while (end > begin && std::isspace(static_cast<unsigned char>(text[end - 1]))) end--;
    return text.substr(begin, end - begin);
}

/**
 * @brief 由内容判断方向。返回 1 解码、2 编码，无法判定返回 0。
 * @param path 输入文件。
 * @return 方向。
 */
int decideMode(const fs::path& path) {
    Bytes raw = pcp::common::readAll(path.string());
    const std::string text = trim(std::string(raw.begin(), raw.end()));
    if (text.empty()) return 0;
    if (text[0] == '{' || text[0] == '[') return 2;
    try {
        Bytes decoded = base64Decode(text);
        if (decoded.size() >= 2 && decoded[0] == 0x10 && decoded[1] == 0x00) return 1;
    } catch (const std::exception&) {
        return 0;
    }
    return 0;
}

/**
 * @brief 去掉文件名末尾的 `~` 去重标识。
 * @param name 文件名。
 * @return 去掉标识后的文件名。
 */
std::string stripMarker(const std::string& name) {
    std::string out = name;
    while (!out.empty() && out.back() == '~') out.pop_back();
    return out;
}

/**
 * @brief 计算输出路径。
 * @param in 输入文件。
 * @param base 输入根目录，单个文件传空路径。
 * @param opt 转换参数。
 * @param mode 方向。
 * @return 输出路径。
 */
fs::path makeOutPath(const fs::path& in, const fs::path& base, const ConvertOptions& opt, int mode) {
    fs::path target;
    if (opt.outDir.empty()) target = in;
    else target = base.empty() ? fs::path(opt.outDir) / in.filename()
                               : fs::path(opt.outDir) / fs::relative(in, base);

    std::string name = stripMarker(target.filename().u8string());
    if (mode == 1) {
        // 解码产物统一是 .json
        if (name.size() < 5 || name.compare(name.size() - 5, 5, ".json") != 0) {
            const size_t dot = name.find_last_of('.');
            if (dot != std::string::npos && dot + 1 < name.size()) name = name.substr(0, dot) + ".json";
            else name += ".json";
        }
    }
    target.replace_filename(name);
    return target;
}

/**
 * @brief 收集任务：展开目录、判断方向、生成输出路径；无效输入记入 invalid。
 * @param opt 转换参数。
 * @param tasks 输出任务。
 * @param invalid 输出无效项。
 */
void collect(const ConvertOptions& opt, std::vector<Task>& tasks, std::vector<TaskResult>& invalid) {
    for (const std::string& s : opt.inputs) {
        fs::path input(s);
        std::error_code ec;
        if (fs::is_directory(input, ec)) {
            std::vector<fs::path> files;
            if (opt.recursive) {
                for (auto& e : fs::recursive_directory_iterator(input, ec))
                    if (e.is_regular_file()) files.push_back(e.path());
            } else {
                for (auto& e : fs::directory_iterator(input, ec))
                    if (e.is_regular_file()) files.push_back(e.path());
            }
            std::sort(files.begin(), files.end());
            for (auto& f : files) {
                int m = opt.mode ? opt.mode : decideMode(f);
                if (m) tasks.push_back({f, makeOutPath(f, input, opt, m), m});
            }
        } else if (fs::is_regular_file(input, ec)) {
            int m = opt.mode ? opt.mode : decideMode(input);
            if (!m) {
                TaskResult r;
                r.in = input.u8string();
                r.message = pcp::i18n::translate("hotupdate.not_convertible");
                invalid.push_back(r);
                continue;
            }
            tasks.push_back({input, makeOutPath(input, fs::path(), opt, m), m});
        } else {
            TaskResult r;
            r.in = input.u8string();
            r.message = pcp::i18n::translate("batch.path_not_found", {input.u8string()});
            invalid.push_back(r);
        }
    }
}

/**
 * @brief 把一个文件转换为另一个格式。
 * @param task 任务。
 * @param key 密钥。
 */
void convertOne(const Task& task, const std::string& key) {
    if (task.mode == 1) {
        const Bytes raw = pcp::common::readAll(task.in.string());
        const std::string text = trim(std::string(raw.begin(), raw.end()));
        Bytes decoded;
        try {
            decoded = base64Decode(text);
        } catch (const std::exception& e) {
            throw std::runtime_error(pcp::i18n::translate("hotupdate.decode_failed", {e.what()}));
        }
        const Bytes plain = decryptData(decoded, key);
        pcp::common::writeAll(task.out.string(), plain.data(), plain.size());
    } else {
        const Bytes raw = pcp::common::readAll(task.in.string());
        const Bytes encrypted = encryptData(raw, key);
        const std::string text = base64Encode(encrypted);
        pcp::common::writeAll(task.out.string(), text.data(), text.size());
    }
}

}  // namespace

bool isHotUpdateText(const std::string& text) {
    try {
        const Bytes decoded = base64Decode(trim(text));
        return decoded.size() >= 2 && decoded[0] == 0x10 && decoded[1] == 0x00;
    } catch (const std::exception&) {
        return false;
    }
}

std::vector<TaskResult> runConversion(const ConvertOptions& opt, const ProgressFn& onProgress,
                                      const std::atomic<bool>* cancel) {
    std::vector<Task> tasks;
    std::vector<TaskResult> invalid, results;
    collect(opt, tasks, invalid);

    const int total = static_cast<int>(tasks.size() + invalid.size());
    int done = 0;
    auto report = [&](const TaskResult& r) {
        results.push_back(r);
        if (onProgress) onProgress(++done, total, r);
    };

    for (const TaskResult& r : invalid) report(r);

    for (const Task& t : tasks) {
        if (cancel && cancel->load()) break;
        TaskResult r;
        r.in = t.in.u8string();
        r.out = t.out.u8string();
        try {
            if (t.out.has_parent_path()) fs::create_directories(t.out.parent_path());
            convertOne(t, opt.key);
            r.ok = true;
            r.encoded = t.mode == 2;
        } catch (const std::exception& e) {
            r.message = e.what();
        }
        report(r);
    }
    return results;
}

}  // namespace pcp::hotupdate
