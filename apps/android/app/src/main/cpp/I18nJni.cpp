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
 * @file I18nJni.cpp
 * @brief 多语言与 JNI 的桥接。
 *
 * 把语言注册、语言切换和文本翻译暴露给 Kotlin，是 NativeBridge 中 i18n 部分的唯一入口。
 */

#include <jni.h>
#include <string>

#include "JniUtils.h"
#include "common/I18n.h"

extern "C" {

/**
 * @brief 注册一种语言。对应 Kotlin：`NativeBridge.addLanguage(code, json): Boolean`
 * @param env JNI 环境指针。
 * @param code 语言代码。
 * @param json 该语言的 JSON 文本。
 * @return 注册成功返回 JNI_TRUE。
 */
JNIEXPORT jboolean JNICALL Java_com_pcptoolkit_app_core_native_NativeBridge_addLanguage(JNIEnv* env, jobject, jstring code, jstring json) {
    return pcp::i18n::addLanguage(jni::toUtf8(env, code), jni::toUtf8(env, json)) ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief 切换语言。对应 Kotlin：`NativeBridge.setLanguage(code): Boolean`
 * @param env JNI 环境指针。
 * @param code 语言代码。
 * @return 切换成功返回 JNI_TRUE。
 */
JNIEXPORT jboolean JNICALL Java_com_pcptoolkit_app_core_native_NativeBridge_setLanguage(JNIEnv* env, jobject, jstring code) {
    return pcp::i18n::setLanguage(jni::toUtf8(env, code)) ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief 取翻译文本。对应 Kotlin：`NativeBridge.tr(key, args): String`
 * @param env JNI 环境指针。
 * @param key 翻译键名。
 * @param args 占位符参数。
 * @return Java 字符串形式的翻译文本。
 */
JNIEXPORT jstring JNICALL Java_com_pcptoolkit_app_core_native_NativeBridge_tr(JNIEnv* env, jobject, jstring key, jobjectArray args) {
    return jni::toJString(env, pcp::i18n::translate(jni::toUtf8(env, key), jni::toVector(env, args)));
}

}  // extern "C"
