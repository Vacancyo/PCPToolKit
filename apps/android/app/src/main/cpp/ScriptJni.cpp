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
 * @file ScriptJNI.cpp
 * @brief 脚本执行 JNI 桥。
 *
 * 该代码文件把脚本宿主回调、脚本执行和错误上报能力暴露给 Kotlin。
 */
#include "JNIUtils.h"
#include "script/Error.h"
#include "script/Parser.h"
#include "script/Runtime.h"

#include <jni.h>
#include <stdexcept>
#include <string>

namespace {

/**
 * @brief 读取并清除当前 Java 异常。
 * @param env JNI 环境指针。
 * @param fallback 无法读取异常文本时使用的备用说明。
 * @return Java 异常文本或备用说明。
 */
std::string takeJavaException(JNIEnv* env, const std::string& fallback) {
    if (!env->ExceptionCheck()) return fallback;
    jthrowable throwable = env->ExceptionOccurred();
    env->ExceptionClear();
    if (!throwable) return fallback;

    std::string message = fallback;
    jclass throwableClass = env->FindClass("java/lang/Throwable");
    if (throwableClass) {
        jmethodID getMessage = env->GetMethodID(
            throwableClass,
            "getMessage",
            "()Ljava/lang/String;"
        );
        if (getMessage) {
            jstring value = static_cast<jstring>(
                env->CallObjectMethod(throwable, getMessage)
            );
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            } else if (value) {
                const std::string text = jni::toUtf8(env, value);
                if (!text.empty()) message = text;
                env->DeleteLocalRef(value);
            }
        }
        env->DeleteLocalRef(throwableClass);
    }
    env->DeleteLocalRef(throwable);
    return message;
}

/**
 * @brief Java 回调抛出异常时用于中断脚本执行的内部异常。
 */
class JavaCallbackException final : public std::runtime_error {
public:

    /**
     * @brief 构造 Java 回调异常。
     */
    explicit JavaCallbackException(const std::string& message)
        : std::runtime_error(message) {}
};

/**
 * @brief 把 Java 宿主对象适配为脚本运行时宿主。
 */
class JNIHost final : public pcp::script::Host {
public:

    /**
     * @brief 构造 JNI 宿主并缓存 Java 方法标识。
     * @param env JNI 环境指针。
     * @param host 实现脚本宿主回调的 Java 对象。
     */
    JNIHost(JNIEnv* env, jobject host) : jniEnv(env), scriptHost(host) {
        if (!scriptHost) {
            hostValid = false;
            return;
        }
        jclass cls = jniEnv->GetObjectClass(scriptHost);
        if (!cls) {
            hostValid = false;
            return;
        }
        hostClass = cls;
        cancelledMethod = jniEnv->GetMethodID(hostClass, "isCancelled", "()Z");
        nowMethod = jniEnv->GetMethodID(hostClass, "nowMillis", "()J");
        logMethod = jniEnv->GetMethodID(hostClass, "log", "(Ljava/lang/String;)V");
        sleepMethod = jniEnv->GetMethodID(hostClass, "sleep", "(J)V");
        tapMethod = jniEnv->GetMethodID(hostClass, "tap", "(DD)V");
        swipeMethod = jniEnv->GetMethodID(hostClass, "swipe", "(DDDDJ)V");
        matchMethod = jniEnv->GetMethodID(
            hostClass,
            "match",
            "(Ljava/lang/String;ZDDDDDJJ)Lcom/pcptoolkit/app/feature/script/MatchResult;"
        );
        matchAllMethod = jniEnv->GetMethodID(
            hostClass,
            "matchAll",
            "(Ljava/lang/String;ZDDDDDJJ)[D"
        );
        speedMethod = jniEnv->GetMethodID(hostClass, "setSpeed", "(D)V");
        writeMethod = jniEnv->GetMethodID(
            hostClass,
            "writeTextFile",
            "(Ljava/lang/String;Ljava/lang/String;)V"
        );
        folderMethod = jniEnv->GetMethodID(hostClass, "makeFolder", "(Ljava/lang/String;)V");
        deleteMethod = jniEnv->GetMethodID(hostClass, "removePath", "(Ljava/lang/String;Z)V");
        jclass resultClass = jniEnv->FindClass("com/pcptoolkit/app/feature/script/MatchResult");
        if (!resultClass) {
            hostValid = false;
            return;
        }
        visionResultClass = resultClass;
        foundMethod = jniEnv->GetMethodID(visionResultClass, "getFound", "()Z");
        leftMethod = jniEnv->GetMethodID(visionResultClass, "getLeft", "()D");
        topMethod = jniEnv->GetMethodID(visionResultClass, "getTop", "()D");
        widthMethod = jniEnv->GetMethodID(visionResultClass, "getWidth", "()D");
        heightMethod = jniEnv->GetMethodID(visionResultClass, "getHeight", "()D");
        scoreMethod = jniEnv->GetMethodID(visionResultClass, "getScore", "()D");
        statusMethod = jniEnv->GetMethodID(visionResultClass, "getStatus", "()I");
        hostValid = cancelledMethod && nowMethod && logMethod && sleepMethod &&
                 tapMethod && swipeMethod && matchMethod && foundMethod &&
                 leftMethod && topMethod && widthMethod && heightMethod &&
                 scoreMethod && statusMethod && matchAllMethod && writeMethod && folderMethod &&
                 deleteMethod && speedMethod;
    }

    /**
     * @brief 判断 JNI 宿主是否初始化成功。
     * @return 初始化成功返回 true。
     */
    bool valid() const { return hostValid; }

    /**
     * @brief 查询 Java 宿主是否已请求取消。
     * @return 已请求取消返回 true。
     */
    bool cancelled() const override {
        const jboolean result = jniEnv->CallBooleanMethod(scriptHost, cancelledMethod);
        check();
        return result == JNI_TRUE;
    }

    /**
     * @brief 获取 Java 宿主提供的当前毫秒时间。
     * @return 当前毫秒时间。
     */
    int64_t nowMillis() const override {
        const jlong result = jniEnv->CallLongMethod(scriptHost, nowMethod);
        check();
        return static_cast<int64_t>(result);
    }

    /**
     * @brief 把脚本日志转发给 Java 宿主。
     * @param message 日志文本。
     */
    void log(std::string_view message) override {
        jstring value = jni::toJString(jniEnv, std::string(message));
        jniEnv->CallVoidMethod(scriptHost, logMethod, value);
        jniEnv->DeleteLocalRef(value);
        check();
    }

    /**
     * @brief 请求 Java 宿主休眠。
     * @param milliseconds 休眠毫秒数。
     */
    void sleep(int64_t milliseconds) override {
        jniEnv->CallVoidMethod(scriptHost, sleepMethod, static_cast<jlong>(milliseconds));
        check();
    }

    /**
     * @brief 请求 Java 宿主执行单击。
     * @param x 归一化横坐标。
     * @param y 归一化纵坐标。
     */
    void tap(double x, double y) override {
        jniEnv->CallVoidMethod(scriptHost, tapMethod, static_cast<jdouble>(x), static_cast<jdouble>(y));
        check();
    }

    /**
     * @brief 请求 Java 宿主执行滑动。
     * @param x1 起点横坐标。
     * @param y1 起点纵坐标。
     * @param x2 终点横坐标。
     * @param y2 终点纵坐标。
     * @param durationMillis 滑动持续时间，单位为毫秒。
     */
    void swipe(double x1, double y1, double x2, double y2, int64_t durationMillis) override {
        jniEnv->CallVoidMethod(
            scriptHost,
            swipeMethod,
            static_cast<jdouble>(x1),
            static_cast<jdouble>(y1),
            static_cast<jdouble>(x2),
            static_cast<jdouble>(y2),
            static_cast<jlong>(durationMillis)
        );
        check();
    }

    /**
     * @brief 请求 Java 宿主执行模板匹配。
     * @param templateText 编码后的模板文本。
     * @param color 是否比较颜色。
     * @param region 归一化匹配区域。
     * @return 模板匹配结果。
     */
    pcp::script::MatchResult match(
        std::string_view templateText,
        bool color,
        const pcp::script::NormalizedRect& region,
        double threshold,
        int64_t budgetMillis,
        int64_t requestId
    ) override {
        jstring path = jni::toJString(jniEnv, std::string(templateText));
        jobject result = jniEnv->CallObjectMethod(
            scriptHost,
            matchMethod,
            path,
            static_cast<jboolean>(color ? JNI_TRUE : JNI_FALSE),
            static_cast<jdouble>(region.left),
            static_cast<jdouble>(region.top),
            static_cast<jdouble>(region.right),
            static_cast<jdouble>(region.bottom),
            static_cast<jdouble>(threshold),
            static_cast<jlong>(budgetMillis),
            static_cast<jlong>(requestId)
        );
        jniEnv->DeleteLocalRef(path);
        check();
        if (!result) throw JavaCallbackException("Java match returned no result");

        pcp::script::MatchResult value;
        value.found = jniEnv->CallBooleanMethod(result, foundMethod) == JNI_TRUE;
        value.left = jniEnv->CallDoubleMethod(result, leftMethod);
        value.top = jniEnv->CallDoubleMethod(result, topMethod);
        value.width = jniEnv->CallDoubleMethod(result, widthMethod);
        value.height = jniEnv->CallDoubleMethod(result, heightMethod);
        value.score = jniEnv->CallDoubleMethod(result, scoreMethod);
        value.status = jniEnv->CallIntMethod(result, statusMethod);
        jniEnv->DeleteLocalRef(result);
        check();
        return value;
    }

    /**
     * @brief 请求 Java 宿主修改运行速度。
     */
    void setSpeed(double speed) override {
        jniEnv->CallVoidMethod(scriptHost, speedMethod, static_cast<jdouble>(speed));
        check();
    }

    /**
     * @brief 请求 Java 宿主写入文本文件。
     */
    void writeTextFile(std::string_view path, std::string_view text) override {
        jstring target = jni::toJString(jniEnv, std::string(path));
        jstring body = jni::toJString(jniEnv, std::string(text));
        jniEnv->CallVoidMethod(scriptHost, writeMethod, target, body);
        jniEnv->DeleteLocalRef(target);
        jniEnv->DeleteLocalRef(body);
        check();
    }

    /**
     * @brief 请求 Java 宿主创建文件夹。
     */
    void makeFolder(std::string_view path) override {
        jstring target = jni::toJString(jniEnv, std::string(path));
        jniEnv->CallVoidMethod(scriptHost, folderMethod, target);
        jniEnv->DeleteLocalRef(target);
        check();
    }

    /**
     * @brief 请求 Java 宿主删除文件或文件夹。
     */
    void removePath(std::string_view path, bool folder) override {
        jstring target = jni::toJString(jniEnv, std::string(path));
        jniEnv->CallVoidMethod(
            scriptHost,
            deleteMethod,
            target,
            static_cast<jboolean>(folder ? JNI_TRUE : JNI_FALSE)
        );
        jniEnv->DeleteLocalRef(target);
        check();
    }

    /**
     * @brief 请求 Java 宿主执行全部模板匹配。
     */
    std::vector<pcp::script::MatchResult> matchAll(
        std::string_view templateText,
        bool color,
        const pcp::script::NormalizedRect& region,
        double threshold,
        int64_t budgetMillis,
        int64_t requestId
    ) override {
        jstring path = jni::toJString(jniEnv, std::string(templateText));
        jdoubleArray result = static_cast<jdoubleArray>(jniEnv->CallObjectMethod(
            scriptHost,
            matchAllMethod,
            path,
            static_cast<jboolean>(color ? JNI_TRUE : JNI_FALSE),
            static_cast<jdouble>(region.left),
            static_cast<jdouble>(region.top),
            static_cast<jdouble>(region.right),
            static_cast<jdouble>(region.bottom),
            static_cast<jdouble>(threshold),
            static_cast<jlong>(budgetMillis),
            static_cast<jlong>(requestId)
        ));
        jniEnv->DeleteLocalRef(path);
        check();
        if (!result) return {};

        const jsize length = jniEnv->GetArrayLength(result);
        if (length <= 0 || length % 5 != 0) {
            jniEnv->DeleteLocalRef(result);
            return {};
        }
        std::vector<jdouble> values(static_cast<size_t>(length));
        jniEnv->GetDoubleArrayRegion(result, 0, length, values.data());
        jniEnv->DeleteLocalRef(result);
        check();

        std::vector<pcp::script::MatchResult> matches;
        matches.reserve(static_cast<size_t>(length) / 5);
        for (size_t offset = 0; offset < values.size(); offset += 5) {
            matches.push_back(pcp::script::MatchResult{
                true,
                values[offset],
                values[offset + 1],
                values[offset + 2],
                values[offset + 3],
                values[offset + 4],
                static_cast<int>(pcp::script::MatchStatus::FOUND)
            });
        }
        return matches;
    }

private:

    /**
     * @brief 检查 Java 回调是否产生异常。
     */
    void check() const {
        if (jniEnv->ExceptionCheck()) {
            throw JavaCallbackException(
                takeJavaException(jniEnv, "Java callback failed")
            );
        }
    }

    JNIEnv* jniEnv;
    jobject scriptHost;
    jclass hostClass = nullptr;
    bool hostValid = true;

    jmethodID cancelledMethod = nullptr;
    jmethodID nowMethod = nullptr;
    jmethodID logMethod = nullptr;
    jmethodID sleepMethod = nullptr;
    jmethodID tapMethod = nullptr;
    jmethodID swipeMethod = nullptr;
    jmethodID matchMethod = nullptr;
    jmethodID matchAllMethod = nullptr;
    jmethodID speedMethod = nullptr;
    jmethodID writeMethod = nullptr;
    jmethodID folderMethod = nullptr;
    jmethodID deleteMethod = nullptr;
    jclass visionResultClass = nullptr;
    jmethodID foundMethod = nullptr;
    jmethodID leftMethod = nullptr;
    jmethodID topMethod = nullptr;
    jmethodID widthMethod = nullptr;
    jmethodID heightMethod = nullptr;
    jmethodID scoreMethod = nullptr;
    jmethodID statusMethod = nullptr;
};

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL

/**
 * @brief 执行 Kotlin 传入的 PCS 脚本并返回错误文本。
 * @param env JNI 环境指针。
 * @param source PCS 脚本源码。
 * @param host 实现脚本宿主回调的 Java 对象。
 * @return 成功返回空，失败返回错误文本。
 */
Java_com_pcptoolkit_app_feature_script_ScriptEngine_executeNative(
    JNIEnv* env,
    jobject,
    jstring source,
    jobject host
) {
    if (!source || !host) {
        return jni::toJString(env, "Script source and host are required");
    }
    try {
        JNIHost jniHost(env, host);
        if (!jniHost.valid()) {
            if (env->ExceptionCheck()) {
                return jni::toJString(
                    env,
                    takeJavaException(env, "Unable to initialize script host")
                );
            }
            return jni::toJString(env, "Unable to initialize script host");
        }
        const auto program = pcp::script::parseScript(jni::toUtf8(env, source));
        pcp::script::ScriptRuntime(jniHost).execute(program);
        return nullptr;
    } catch (const std::exception& error) {
        if (env->ExceptionCheck()) {
            return jni::toJString(
                env,
                takeJavaException(env, "Java callback failed")
            );
        }
        return jni::toJString(env, error.what());
    } catch (...) {
        if (env->ExceptionCheck()) {
            return jni::toJString(
                env,
                takeJavaException(env, "Java callback failed")
            );
        }
        return jni::toJString(env, "Unknown script error");
    }
}

}  // extern "C"
