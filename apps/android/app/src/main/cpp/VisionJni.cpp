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
#include "script/TemplateCodec.h"
#include "script/TemplateMatcher.h"

#include "JniUtils.h"

#include <jni.h>
#include <cstdint>
#include <vector>

namespace {

/**
 * @brief 把 Java 整型像素数组复制为像素容器（实现在下方匿名命名空间中）。
 */
std::vector<std::uint32_t> toPixels(JNIEnv* env, jintArray array, int width, int height);

/**
 * @brief 把像素数组转换成 Java 的 [宽，高，像素...] 数组。
 * @param env JNI 环境指针。
 * @param image 图像。
 * @return Java 数组，失败时返回 null。
 */
jintArray toJavaPixels(JNIEnv* env, const pcp::script::RgbaImage& image) {
    const size_t count = image.pixels.size();
    std::vector<jint> values(count + 2);
    values[0] = image.width;
    values[1] = image.height;
    for (size_t i = 0; i < count; i++) values[i + 2] = static_cast<jint>(image.pixels[i]);
    jintArray out = env->NewIntArray(static_cast<jsize>(values.size()));
    if (!out) return nullptr;
    env->SetIntArrayRegion(out, 0, static_cast<jsize>(values.size()), values.data());
    return out;
}

}  // namespace

extern "C" {

/**
 * @brief 把像素数组编码成模板文本。对应 Kotlin：`ScriptVision.encodeTemplate(...)`
 * @param env JNI 环境指针。
 * @param pixels ARGB 像素数组。
 * @param width 图像宽度。
 * @param height 图像高度。
 * @param color 是否保留颜色。
 * @param referenceHeight 录制时内容区高度，0 表示未知。
 * @return 模板文本，编码失败时返回 null。
 */
JNIEXPORT jstring JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_encodeTemplate(
        JNIEnv* env, jclass, jintArray pixels, jint width, jint height, jboolean color,
        jint referenceHeight) {
    try {
        const auto data = toPixels(env, pixels, width, height);
        if (data.empty()) return nullptr;
        const pcp::script::RgbaImage image(width, height, data);
        return jni::toJString(
            env,
            pcp::script::encodeTemplateImage(
                image, 0.82, color == JNI_TRUE, static_cast<int>(referenceHeight)));
    } catch (...) {
        return nullptr;
    }
}

/**
 * @brief 读取模板文本记录的录制内容区高度。
 * @param env JNI 环境指针。
 * @param text 模板文本。
 * @return 录制高度，未知时返回 0。
 */
JNIEXPORT jint JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_templateReferenceHeight(
        JNIEnv* env, jclass, jstring text) {
    try {
        return pcp::script::templateReferenceHeight(jni::toUtf8(env, text));
    } catch (...) {
        return 0;
    }
}

/**
 * @brief 读取模板文本记录的原始尺寸。
 * @param env JNI 环境指针。
 * @param text 模板文本。
 * @return [宽，高]，非法时返回 null。
 */
JNIEXPORT jintArray JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_templateSize(
        JNIEnv* env, jclass, jstring text) {
    int width = 0;
    int height = 0;
    if (!pcp::script::templateSize(jni::toUtf8(env, text), &width, &height)) return nullptr;
    jintArray out = env->NewIntArray(2);
    if (!out) return nullptr;
    const jint values[2] = {width, height};
    env->SetIntArrayRegion(out, 0, 2, values);
    return out;
}

/**
 * @brief 把模板文本按目标尺寸解码成像素数组。
 * @param env JNI 环境指针。
 * @param text 模板文本。
 * @param width 目标宽度，0 表示按录制尺寸。
 * @param height 目标高度，0 表示按录制尺寸。
 * @return [宽，高，像素...]，文本非法时返回 null。
 */
JNIEXPORT jintArray JNICALL Java_com_pcptoolkit_app_feature_script_ScriptVision_decodeTemplateScaled(
        JNIEnv* env, jclass, jstring text, jint width, jint height) {
    try {
        return toJavaPixels(
            env,
            pcp::script::decodeTemplateImage(
                jni::toUtf8(env, text), static_cast<int>(width), static_cast<int>(height)));
    } catch (...) {
        return nullptr;
    }
}

}  // extern "C"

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
    bool color,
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
    const auto prepared = matcher.prepare(templateImage, color);
    const pcp::script::PixelRect region{left, top, width, height};
    if (findAll) {
        return matcher.findAll(screen, prepared, &region, threshold, 64, color);
    }
    const auto match = matcher.find(screen, prepared, &region, threshold, color);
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
 * @param color 是否比较颜色。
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
    jdouble threshold,
    jboolean color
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
                color == JNI_TRUE,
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
    jdouble threshold,
    jboolean color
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
                color == JNI_TRUE,
                true
            )
        );
    } catch (...) {
        return nullptr;
    }
}

}  // extern "C"
