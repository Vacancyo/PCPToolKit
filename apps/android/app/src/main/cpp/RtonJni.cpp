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
 * @file RTONJNI.cpp
 * @brief RTON 与 JNI 的桥接。
 *
 * 把 RTON 转换函数暴露给 Kotlin，并在转换过程中转发进度和转换结果。
 */

#include <atomic>
#include <cstdint>
#include <jni.h>
#include <string>
#include <vector>

#include "JNIUtils.h"
#include "rton/Converter.h"

namespace {

std::atomic<bool> cancelRequested{false};  ///< 取消标志。cancel() 置位，convert() 开始时清零

}  // namespace

extern "C" {

/**
 * @brief 请求取消正在进行的转换。
 */
JNIEXPORT void JNICALL Java_com_pcptoolkit_app_core_native_NativeBridge_cancel(JNIEnv*, jobject) {
    cancelRequested = true;
}

/**
 * @brief 执行 JSON 与 RTON 的转换。
 * @param env JNI 环境指针。
 * @param inputs 输入的文件或目录。
 * @param outDir 输出目录。
 * @param recursive 输入是目录时，是否递归处理子目录。
 * @param mode 0 则自动按扩展名；1 为 RTON 到 JSON 的转换；2 为 JSON 到 RTON 的转换。
 * @param key RTONKey。
 * @param listener 实现了 ProgressListener 的对象，每处理完一项在调用线程上回调一次。
 * @return 失败的项数。
 *
 * 阻塞线程。必须在后台线程调用。
 */
JNIEXPORT jint JNICALL Java_com_pcptoolkit_app_core_native_NativeBridge_convert(
        JNIEnv* env, jobject, jobjectArray inputs, jstring outDir, jboolean recursive,
        jint mode, jstring key, jobject listener) {
    pcp::rton::ConvertOptions opt;
    opt.inputs = jni::toVector(env, inputs);
    opt.outDir = jni::toUtf8(env, outDir);
    opt.recursive = (recursive == JNI_TRUE);
    opt.mode = (mode == 1) ? 'd' : (mode == 2) ? 'e' : 0;
    opt.key = jni::toUtf8(env, key);

    jmethodID mid = jni::findProgressMethod(env, listener);
    if (!mid) return -1;  // 找不到回调方法，等待抛出 Java 异常

    cancelRequested = false;
    auto results = pcp::rton::RTONConverter(opt).run(
        [&](int done, int total, const pcp::rton::TaskResult& r) {
            jni::notifyProgress(env, listener, mid, done, total, r.ok, r.encrypted, r.in, r.out, r.message);
        },
        &cancelRequested);

    int failed = 0;
    for (const auto& r : results) if (!r.ok) failed++;
    return failed;
}

}  // extern "C"
