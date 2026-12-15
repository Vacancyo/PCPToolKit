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
 * @file VisionJni.cpp
 * @brief 图像匹配 JNI 桥。
 *
 * 该代码文件把 Kotlin 像素数组转换为模板匹配所需图像，提供编解码、旧单尺度兼容接口、
 * 批量多尺度接口以及会话级取消标志管理。
 */
#include "script/TemplateCodec.h"
#include "script/TemplateMatcher.h"

#include "JniUtils.h"

#include <jni.h>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <limits>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include <utility>
#include <vector>

namespace {

constexpr int64_t kMaxPixels = 16'777'216;
constexpr int kMaxDimension = 8192;
constexpr int kMaxTextChars = 2'000'001;
constexpr int kMaxCandidateSizes = 256;
constexpr int kMaxResultsLimit = 1024;

/**
 * @brief 会话级原子取消标志表。
 */
std::mutex gSessionMutex;
std::atomic<jlong> gNextSession{1};
std::unordered_map<jlong, std::shared_ptr<std::atomic<bool>>> gSessions;

/**
 * @brief 获取会话取消标志的共享引用，防止搜索过程中被并发释放。
 */
std::shared_ptr<std::atomic<bool>> sessionFlag(jlong session) {
    if (session == 0) return nullptr;
    std::lock_guard<std::mutex> lock(gSessionMutex);
    const auto it = gSessions.find(session);
    return it == gSessions.end() ? nullptr : it->second;
}

/**
 * @brief 校验宽高、数组长度和像素总数上限。
 */
bool validPixels(int width, int height, jlong length, int64_t cap) {
    if (width <= 0 || height <= 0 || length < 0 || cap <= 0) return false;
    if (width > kMaxDimension || height > kMaxDimension) return false;
    const int64_t count = static_cast<int64_t>(width) * static_cast<int64_t>(height);
    return count <= cap && count <= length;
}

/**
 * @brief 把 Java 整型像素数组复制为 0xAARRGGBB 像素容器。
 */
bool toPixels(
    JNIEnv* env,
    jintArray array,
    int width,
    int height,
    std::vector<std::uint32_t>& out
) {
    if (!array) return false;
    const jsize length = env->GetArrayLength(array);
    if (!validPixels(width, height, static_cast<jlong>(length), kMaxPixels)) return false;
    const size_t count = static_cast<size_t>(width) * static_cast<size_t>(height);
    out.resize(count);
    env->GetIntArrayRegion(
        array,
        0,
        static_cast<jsize>(count),
        reinterpret_cast<jint*>(out.data())
    );
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return false;
    }
    return true;
}

/**
 * @brief 把像素数组转换成 Java 的 [宽，高，像素...] 数组。
 */
jintArray toJavaPixels(JNIEnv* env, const pcp::script::RgbaImage& image) {
    const size_t count = image.pixels.size();
    if (count > static_cast<size_t>(std::numeric_limits<jsize>::max() - 2)) return nullptr;
    std::vector<jint> values(count + 2);
    values[0] = image.width;
    values[1] = image.height;
    for (size_t i = 0; i < count; i++) values[i + 2] = static_cast<jint>(image.pixels[i]);
    jintArray out = env->NewIntArray(static_cast<jsize>(values.size()));
    if (!out) return nullptr;
    env->SetIntArrayRegion(out, 0, static_cast<jsize>(values.size()), values.data());
    if (env->ExceptionCheck()) return nullptr;
    return out;
}

/**
 * @brief 把数值向量复制为 Java double 数组。
 */
jdoubleArray toJavaDoubles(JNIEnv* env, const std::vector<jdouble>& values) {
    if (values.size() > static_cast<size_t>(std::numeric_limits<jsize>::max())) return nullptr;
    jdoubleArray out = env->NewDoubleArray(static_cast<jsize>(values.size()));
    if (!out) return nullptr;
    env->SetDoubleArrayRegion(
        out,
        0,
        static_cast<jsize>(values.size()),
        values.data()
    );
    if (env->ExceptionCheck()) return nullptr;
    return out;
}

/**
 * @brief 生成只含状态码和 0 个尺度的错误结果数组。
 */
jdoubleArray statusArray(JNIEnv* env, pcp::script::VisionStatusCode status) {
    std::vector<jdouble> values{
        static_cast<jdouble>(static_cast<int>(status)),
        0.0
    };
    return toJavaDoubles(env, values);
}

/**
 * @brief 读取 Java 字符串并限制字符数量，避免异常大文本造成分配失控。
 */
bool toUtf8Limited(JNIEnv* env, jstring text, int maxChars, std::string& out) {
    if (!text) return false;
    const jsize length = env->GetStringLength(text);
    if (length < 0 || length > maxChars) return false;
    out = jni::toUtf8(env, text);
    return !out.empty();
}

/**
 * @brief 旧单尺度兼容接口的公共实现。
 */
std::vector<pcp::script::PixelMatch> runLegacyMatch(
    JNIEnv* env,
    jintArray templatePixels,
    int templateWidth,
    int templateHeight,
    jintArray screenPixels,
    int screenWidth,
    int screenHeight,
    int left,
    int top,
    int width,
    int height,
    double threshold,
    bool color,
    bool findAll
) {
    if (!std::isfinite(threshold) || threshold < 0.0 || threshold > 1.0) return {};
    if (width <= 0 || height <= 0) return {};
    std::vector<std::uint32_t> templateData;
    std::vector<std::uint32_t> screenData;
    if (!toPixels(env, templatePixels, templateWidth, templateHeight, templateData)) return {};
    if (!toPixels(env, screenPixels, screenWidth, screenHeight, screenData)) return {};
    pcp::script::RgbaImage templateImage(
        templateWidth,
        templateHeight,
        std::move(templateData)
    );
    pcp::script::RgbaImage screen(
        screenWidth,
        screenHeight,
        std::move(screenData)
    );
    pcp::script::TemplateMatcher matcher;
    const auto prepared = matcher.prepare(templateImage, color);
    const pcp::script::PixelRect region{left, top, width, height};
    const auto preparedRegion = matcher.prepareRegion(screen, &region, color, nullptr);
    if (!preparedRegion) return {};
    if (findAll) {
        return matcher.findAllIn(*preparedRegion, prepared, threshold, 64, nullptr).matches;
    }
    const auto result = matcher.findBest(*preparedRegion, prepared, threshold, nullptr);
    return result.matches;
}

/**
 * @brief 把匹配列表转换为每项五个数值的 Java 数组。
 */
jdoubleArray matchesToJava(JNIEnv* env, const std::vector<pcp::script::PixelMatch>& matches) {
    if (matches.empty()) return nullptr;
    std::vector<jdouble> values;
    values.reserve(matches.size() * 5);
    for (const auto& match : matches) {
        values.push_back(static_cast<jdouble>(match.left));
        values.push_back(static_cast<jdouble>(match.top));
        values.push_back(static_cast<jdouble>(match.width));
        values.push_back(static_cast<jdouble>(match.height));
        values.push_back(static_cast<jdouble>(match.score));
    }
    return toJavaDoubles(env, values);
}

}  // namespace

extern "C" {

/**
 * @brief 把像素数组编码成模板文本。对应 Kotlin：`ScriptVision.encodeTemplate(...)`
 */
JNIEXPORT jstring JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_encodeTemplate(
        JNIEnv* env, jclass, jintArray pixels, jint width, jint height, jboolean color,
        jint referenceHeight) {
    try {
        if (referenceHeight < 0) return nullptr;
        std::vector<std::uint32_t> data;
        if (!toPixels(env, pixels, width, height, data)) return nullptr;
        const pcp::script::RgbaImage image(width, height, std::move(data));
        const auto report = pcp::script::encodeTemplateImageReport(
            image, 0.82, color == JNI_TRUE, static_cast<int>(referenceHeight));
        if (report.text.empty()) return nullptr;
        return jni::toJString(env, report.text);
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
}

/**
 * @brief 编码模板并返回 [文本, 相似度, 是否达标("1"/"0"), 文本长度]。
 */
JNIEXPORT jobjectArray JNICALL
Java_com_pcptoolkit_app_feature_script_ScriptVision_encodeTemplateInfo(
        JNIEnv* env, jclass, jintArray pixels, jint width, jint height, jboolean color,
        jint referenceHeight) {
    try {
        if (referenceHeight < 0) return nullptr;
        std::vector<std::uint32_t> data;
        if (!toPixels(env, pixels, width, height, data)) return nullptr;
        const pcp::script::RgbaImage image(width, height, std::move(data));
        const auto report = pcp::script::encodeTemplateImageReport(
            image, 0.82, color == JNI_TRUE, static_cast<int>(referenceHeight));
        if (report.text.empty()) return nullptr;
        char score[64];
        std::snprintf(score, sizeof(score), "%.6f", report.similarity);
        const std::string items[4] = {
            report.text,
            score,
            report.achieved ? "1" : "0",
            std::to_string(report.text.size())
        };
        jclass stringClass = env->FindClass("java/lang/String");
        if (!stringClass) return nullptr;
        jobjectArray out = env->NewObjectArray(4, stringClass, nullptr);
        env->DeleteLocalRef(stringClass);
        if (!out) return nullptr;
        for (int i = 0; i < 4; i++) {
            jstring value = jni::toJString(env, items[i]);
            if (!value) {
                env->DeleteLocalRef(out);
                return nullptr;
            }
            env->SetObjectArrayElement(out, static_cast<jsize>(i), value);
            env->DeleteLocalRef(value);
            if (env->ExceptionCheck()) {
                env->DeleteLocalRef(out);
                return nullptr;
            }
        }
        return out;
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
}

/**
 * @brief 读取模板文本记录的录制内容区高度。
 */
JNIEXPORT jint JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_templateReferenceHeight(
        JNIEnv* env, jclass, jstring text) {
    try {
        std::string value;
        if (!toUtf8Limited(env, text, kMaxTextChars, value)) return 0;
        return pcp::script::templateReferenceHeight(value);
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return 0;
    }
}

/**
 * @brief 读取模板文本记录的原始尺寸。
 */
JNIEXPORT jintArray JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_templateSize(
        JNIEnv* env, jclass, jstring text) {
    try {
        std::string value;
        if (!toUtf8Limited(env, text, kMaxTextChars, value)) return nullptr;
        int width = 0;
        int height = 0;
        if (!pcp::script::templateSize(value, &width, &height)) return nullptr;
        jintArray out = env->NewIntArray(2);
        if (!out) return nullptr;
        const jint values[2] = {width, height};
        env->SetIntArrayRegion(out, 0, 2, values);
        if (env->ExceptionCheck()) return nullptr;
        return out;
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
}

/**
 * @brief 把模板文本按目标尺寸解码成像素数组。
 */
JNIEXPORT jintArray JNICALL
Java_com_pcptoolkit_app_feature_script_ScriptVision_decodeTemplateScaled(
        JNIEnv* env, jclass, jstring text, jint width, jint height) {
    try {
        if (width < 0 || height < 0 || width > kMaxDimension || height > kMaxDimension) {
            return nullptr;
        }
        std::string value;
        if (!toUtf8Limited(env, text, kMaxTextChars, value)) return nullptr;
        const pcp::script::RgbaImage image = pcp::script::decodeTemplateImage(
            value, static_cast<int>(width), static_cast<int>(height));
        return toJavaPixels(env, image);
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
}

JNIEXPORT jdoubleArray JNICALL

/**
 * @brief 旧单尺度查找接口（兼容 wrapper）。
 */
Java_com_pcptoolkit_app_feature_script_ScriptVision_find(
    JNIEnv* env,
    jobject,
    jintArray templatePixels,
    jint templateWidth,
    jint templateHeight,
    jintArray screenPixels,
    jint screenWidth,
    jint screenHeight,
    jint left,
    jint top,
    jint width,
    jint height,
    jdouble threshold,
    jboolean color
) {
    try {
        return matchesToJava(
            env,
            runLegacyMatch(
                env,
                templatePixels,
                templateWidth,
                templateHeight,
                screenPixels,
                screenWidth,
                screenHeight,
                left,
                top,
                width,
                height,
                threshold,
                color == JNI_TRUE,
                false
            )
        );
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
}

JNIEXPORT jdoubleArray JNICALL

/**
 * @brief 旧单尺度全部匹配接口（兼容 wrapper）。
 */
Java_com_pcptoolkit_app_feature_script_ScriptVision_findAll(
    JNIEnv* env,
    jobject,
    jintArray templatePixels,
    jint templateWidth,
    jint templateHeight,
    jintArray screenPixels,
    jint screenWidth,
    jint screenHeight,
    jint left,
    jint top,
    jint width,
    jint height,
    jdouble threshold,
    jboolean color
) {
    try {
        return matchesToJava(
            env,
            runLegacyMatch(
                env,
                templatePixels,
                templateWidth,
                templateHeight,
                screenPixels,
                screenWidth,
                screenHeight,
                left,
                top,
                width,
                height,
                threshold,
                color == JNI_TRUE,
                true
            )
        );
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
}

/**
 * @brief 批量多尺度搜索。
 *
 * 返回扁平 double 数组：
 *   [0] 总状态码，[1] 尺度数量；
 *   每尺度 5 项头部：width, height, bestScore, complete(0/1), count，
 *   随后 count*5 项 [left, top, width, height, score]（ROI 局部像素坐标）。
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_pcptoolkit_app_feature_script_ScriptVision_searchMulti(
    JNIEnv* env,
    jclass,
    jstring templateText,
    jboolean color,
    jintArray screenPixels,
    jint screenWidth,
    jint screenHeight,
    jintArray candidateSizes,
    jdouble threshold,
    jboolean findAll,
    jint maxResults,
    jlong budgetMillis,
    jlong session
) {
    try {
        std::string text;
        if (!toUtf8Limited(env, templateText, kMaxTextChars, text)) {
            return statusArray(env, pcp::script::VisionStatusCode::InvalidTemplate);
        }
        if (!std::isfinite(threshold) || threshold < 0.0 || threshold > 1.0 ||
            budgetMillis < 0 || maxResults < 0 || maxResults > kMaxResultsLimit) {
            return statusArray(env, pcp::script::VisionStatusCode::InvalidRoi);
        }
        std::vector<std::uint32_t> screenData;
        if (!toPixels(env, screenPixels, screenWidth, screenHeight, screenData)) {
            return statusArray(env, pcp::script::VisionStatusCode::InvalidRoi);
        }
        if (!candidateSizes) {
            return statusArray(env, pcp::script::VisionStatusCode::InvalidRoi);
        }
        const jsize sizeArrayLength = env->GetArrayLength(candidateSizes);
        if (sizeArrayLength <= 0 || (sizeArrayLength & 1) != 0 ||
            sizeArrayLength / 2 > kMaxCandidateSizes) {
            return statusArray(env, pcp::script::VisionStatusCode::InvalidRoi);
        }
        std::vector<jint> rawSizes(static_cast<size_t>(sizeArrayLength));
        env->GetIntArrayRegion(
            candidateSizes,
            0,
            sizeArrayLength,
            rawSizes.data()
        );
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return statusArray(env, pcp::script::VisionStatusCode::InvalidRoi);
        }
        std::vector<std::pair<int, int>> sizes;
        sizes.reserve(static_cast<size_t>(sizeArrayLength / 2));
        for (size_t i = 0; i < rawSizes.size(); i += 2) {
            sizes.emplace_back(static_cast<int>(rawSizes[i]), static_cast<int>(rawSizes[i + 1]));
        }

        pcp::script::RgbaImage roiImage(
            screenWidth,
            screenHeight,
            std::move(screenData)
        );
        const auto flag = sessionFlag(session);
        const pcp::script::MultiScaleSearchResult result = pcp::script::searchMultiScale(
            text,
            roiImage,
            sizes,
            color == JNI_TRUE,
            threshold,
            findAll == JNI_TRUE,
            static_cast<size_t>(maxResults),
            static_cast<int64_t>(budgetMillis),
            flag ? flag.get() : nullptr
        );
        std::vector<jdouble> values;
        values.reserve(2 + result.scales.size() * 5);
        values.push_back(static_cast<jdouble>(static_cast<int>(result.status)));
        values.push_back(static_cast<jdouble>(result.scales.size()));
        for (const auto& scale : result.scales) {
            values.push_back(static_cast<jdouble>(scale.width));
            values.push_back(static_cast<jdouble>(scale.height));
            values.push_back(static_cast<jdouble>(scale.bestScore));
            values.push_back(scale.complete ? 1.0 : 0.0);
            values.push_back(static_cast<jdouble>(scale.matches.size()));
            for (const auto& match : scale.matches) {
                values.push_back(static_cast<jdouble>(match.left));
                values.push_back(static_cast<jdouble>(match.top));
                values.push_back(static_cast<jdouble>(match.width));
                values.push_back(static_cast<jdouble>(match.height));
                values.push_back(static_cast<jdouble>(match.score));
            }
        }
        return toJavaDoubles(env, values);
    } catch (...) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return statusArray(env, pcp::script::VisionStatusCode::NativeError);
    }
}

/**
 * @brief 创建会话级取消标志。
 */
JNIEXPORT jlong JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_createSession(
        JNIEnv*, jclass) {
    const jlong id = gNextSession.fetch_add(1, std::memory_order_relaxed);
    auto flag = std::make_shared<std::atomic<bool>>(false);
    std::lock_guard<std::mutex> lock(gSessionMutex);
    gSessions.emplace(id, std::move(flag));
    return id;
}

/**
 * @brief 请求取消指定会话的原生搜索。
 */
JNIEXPORT void JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_cancelSession(
        JNIEnv*, jclass, jlong session) {
    const auto flag = sessionFlag(session);
    if (flag) flag->store(true, std::memory_order_relaxed);
}

/**
 * @brief 释放会话级取消标志。
 */
JNIEXPORT void JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_releaseSession(
        JNIEnv*, jclass, jlong session) {
    if (session == 0) return;
    std::lock_guard<std::mutex> lock(gSessionMutex);
    gSessions.erase(session);
}

}  // extern "C"
