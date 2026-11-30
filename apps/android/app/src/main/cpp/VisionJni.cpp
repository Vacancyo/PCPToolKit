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
 * 该代码文件把 Kotlin 像素数组转换为模板匹配所需图像，并返回匹配位置和评分。
 */
#include "script/TemplateMatcher.h"

#include <jni.h>
#include <cstdint>
#include <vector>

namespace {

/**
 * @brief 把 Java 整型像素数组复制为 RGB 像素容器。
 * @param env JNI 环境指针。
 * @param array Java 像素数组。
 * @param width 图像宽度。
 * @param height 图像高度。
 * @return 复制后的像素数据，参数非法时为空。
 */
std::vector<std::uint32_t> toPixels(
    JNIEnv* env,
    jintArray array,
    int width,
    int height
) {
    if (!array || width <= 0 || height <= 0) return {};
    const jsize length = env->GetArrayLength(array);
    const size_t expected = static_cast<size_t>(width) * height;
    if (length < 0 || static_cast<size_t>(length) < expected) return {};
    std::vector<std::uint32_t> pixels(expected);
    env->GetIntArrayRegion(
        array,
        0,
        static_cast<jsize>(expected),
        reinterpret_cast<jint*>(pixels.data())
    );
    return pixels;
}

/**
 * @brief 构造模板和屏幕图像并执行一次或多次匹配。
 */
std::vector<pcp::script::PixelMatch> findMatches(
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
    bool findAll
) {
    auto templateData = toPixels(env, templatePixels, templateWidth, templateHeight);
    auto screenData = toPixels(env, screenPixels, screenWidth, screenHeight);
    if (templateData.empty() || screenData.empty()) return {};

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
    const auto prepared = matcher.prepare(templateImage);
    const pcp::script::PixelRect region{left, top, width, height};
    if (findAll) {
        return matcher.findAll(screen, prepared, &region, threshold);
    }
    const auto match = matcher.find(screen, prepared, &region, threshold);
    return match
        ? std::vector<pcp::script::PixelMatch>{*match}
        : std::vector<pcp::script::PixelMatch>{};
}

/**
 * @brief 把匹配结果转换为每项五个数值的 Java 数组。
 */
jdoubleArray toDoubleArray(
    JNIEnv* env,
    const std::vector<pcp::script::PixelMatch>& matches
) {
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
    jdoubleArray result = env->NewDoubleArray(static_cast<jsize>(values.size()));
    if (!result) return nullptr;
    env->SetDoubleArrayRegion(
        result,
        0,
        static_cast<jsize>(values.size()),
        values.data()
    );
    return result;
}

}  // namespace

extern "C" {

JNIEXPORT jdoubleArray JNICALL

/**
 * @brief 执行 Kotlin 请求的模板匹配。
 * @param env JNI 环境指针。
 * @param templatePixels 模板像素数组。
 * @param templateWidth 模板宽度。
 * @param templateHeight 模板高度。
 * @param screenPixels 屏幕像素数组。
 * @param screenWidth 屏幕宽度。
 * @param screenHeight 屏幕高度。
 * @param left 搜索区域左侧坐标。
 * @param top 搜索区域顶部坐标。
 * @param width 搜索区域宽度。
 * @param height 搜索区域高度。
 * @param threshold 命中最低评分。
 * @return 匹配成功返回五个数值组成的数组，否则返回空。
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
    jdouble threshold
) {
    try {
        return toDoubleArray(
            env,
            findMatches(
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
                false
            )
        );
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jdoubleArray JNICALL

/**
 * @brief 执行 Kotlin 请求的全部模板匹配。
 * @return 每项五个数值组成的扁平数组，否则返回空。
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
    jdouble threshold
) {
    try {
        return toDoubleArray(
            env,
            findMatches(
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
                true
            )
        );
    } catch (...) {
        return nullptr;
    }
}

}  // extern "C"
