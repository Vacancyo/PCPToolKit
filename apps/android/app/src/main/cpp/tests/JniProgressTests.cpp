/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * @file JNIProgressTests.cpp
 * @brief 使用假 JNI 函数表验证 E-02 公共进度回调的宿主可执行测试。
 *
 * 编译（JAVA_HOME 指向带 include/jni.h 的 JDK）：
 * g++ -std=c++17 -O2 -Wall -Wextra -I apps/android/app/src/main/cpp
 *   -I "$JAVA_HOME/include" -I "$JAVA_HOME/include/win32"
 *   apps/android/app/src/main/cpp/JNIUtils.cpp
 *   apps/android/app/src/main/cpp/tests/JNIProgressTests.cpp -o build/testwork/jni_progress_tests
 */
#include <cstdarg>
#include <cstdint>
#include <cstring>
#include <iostream>
#include <string>
#include <vector>

#include "JNIUtils.h"

namespace {

int failures = 0;

void check(bool value, const std::string& what) {
    if (!value) {
        failures++;
        std::cerr << "FAIL: " << what << "\n";
    }
}

struct ProgressCall {
    jint done = 0;
    jint total = 0;
    bool ok = false;
    bool flag = false;
    std::u16string input;
    std::u16string output;
    std::u16string message;
};

struct FakeState {
    JNINativeInterface_ table{};
    int getObjectClassCalls = 0;
    int getMethodIdCalls = 0;
    int deleteLocalRefCalls = 0;
    std::string methodName;
    std::string methodSig;
    bool methodFound = true;
    bool exceptionPending = false;
    int pushFrames = 0;
    int popFrames = 0;
    int frameDepth = 0;
    int newStringCalls = 0;
    int failNewStringAt = 0;
    bool failPush = false;
    bool throwOnCall = false;
    std::vector<std::vector<jchar>> strings;
    std::vector<ProgressCall> calls;
};

FakeState* activeState = nullptr;

std::u16string decode(jstring handle) {
    if (!handle) return {};
    const size_t index = static_cast<size_t>(reinterpret_cast<std::uintptr_t>(handle)) - 1;
    if (index >= activeState->strings.size()) return {};
    std::u16string out;
    for (jchar c : activeState->strings[index]) out.push_back(static_cast<char16_t>(c));
    return out;
}

jclass JNICALL fakeGetObjectClass(JNIEnv*, jobject) {
    activeState->getObjectClassCalls++;
    return reinterpret_cast<jclass>(static_cast<std::uintptr_t>(0x1000));
}

jmethodID JNICALL fakeGetMethodID(JNIEnv*, jclass, const char* name, const char* sig) {
    activeState->getMethodIdCalls++;
    activeState->methodName = name ? name : "";
    activeState->methodSig = sig ? sig : "";
    if (!activeState->methodFound) {
        activeState->exceptionPending = true;
        return nullptr;
    }
    return reinterpret_cast<jmethodID>(static_cast<std::uintptr_t>(0x2000));
}

void JNICALL fakeDeleteLocalRef(JNIEnv*, jobject) { activeState->deleteLocalRefCalls++; }

jboolean JNICALL fakeExceptionCheck(JNIEnv*) { return activeState->exceptionPending ? JNI_TRUE : JNI_FALSE; }

void JNICALL fakeCallVoidMethodV(JNIEnv*, jobject, jmethodID, va_list args) {
    ProgressCall call;
    call.done = va_arg(args, jint);
    call.total = va_arg(args, jint);
    call.ok = va_arg(args, int) == JNI_TRUE;
    call.flag = va_arg(args, int) == JNI_TRUE;
    call.input = decode(va_arg(args, jstring));
    call.output = decode(va_arg(args, jstring));
    call.message = decode(va_arg(args, jstring));
    activeState->calls.push_back(std::move(call));
    if (activeState->throwOnCall) activeState->exceptionPending = true;
}

jstring JNICALL fakeNewString(JNIEnv*, const jchar* chars, jsize len) {
    activeState->newStringCalls++;
    if (activeState->failNewStringAt != 0 && activeState->newStringCalls == activeState->failNewStringAt) {
        activeState->exceptionPending = true;
        return nullptr;
    }
    activeState->strings.emplace_back(chars, chars + len);
    return reinterpret_cast<jstring>(static_cast<std::uintptr_t>(activeState->strings.size()));
}

jint JNICALL fakePushLocalFrame(JNIEnv*, jint) {
    activeState->pushFrames++;
    if (activeState->failPush) {
        activeState->exceptionPending = true;
        return JNI_ERR;
    }
    activeState->frameDepth++;
    return JNI_OK;
}

jobject JNICALL fakePopLocalFrame(JNIEnv*, jobject) {
    activeState->popFrames++;
    activeState->frameDepth--;
    return nullptr;
}

void install(FakeState& state) {
    state = FakeState{};
    state.table.GetObjectClass = fakeGetObjectClass;
    state.table.GetMethodID = fakeGetMethodID;
    state.table.DeleteLocalRef = fakeDeleteLocalRef;
    state.table.ExceptionCheck = fakeExceptionCheck;
    state.table.CallVoidMethodV = fakeCallVoidMethodV;
    state.table.NewString = fakeNewString;
    state.table.PushLocalFrame = fakePushLocalFrame;
    state.table.PopLocalFrame = fakePopLocalFrame;
    activeState = &state;
}

void testMethodLookup() {
    FakeState state;
    install(state);
    JNIEnv env{};
    env.functions = &state.table;
    jobject listener = reinterpret_cast<jobject>(static_cast<std::uintptr_t>(0x3000));

    const jmethodID mid = jni::findProgressMethod(&env, listener);
    check(mid != nullptr, "findProgressMethod returns method id");
    check(state.getObjectClassCalls == 1 && state.getMethodIdCalls == 1 && state.deleteLocalRefCalls == 1,
          "findProgressMethod releases class local ref");
    check(state.methodName == "onProgress", "findProgressMethod name");
    check(state.methodSig == "(IIZZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", "findProgressMethod signature");
    check(!state.exceptionPending, "findProgressMethod leaves no pending exception");

    FakeState missing;
    install(missing);
    missing.methodFound = false;
    env.functions = &missing.table;
    const jmethodID none = jni::findProgressMethod(&env, listener);
    check(none == nullptr, "missing method returns null");
    check(missing.deleteLocalRefCalls == 1, "missing method still releases class local ref");
    check(missing.exceptionPending, "missing method keeps pending Java exception");
}

void testNotifyUnicodeAndFlags() {
    FakeState state;
    install(state);
    JNIEnv env{};
    env.functions = &state.table;
    jobject listener = reinterpret_cast<jobject>(static_cast<std::uintptr_t>(0x3000));
    jmethodID mid = reinterpret_cast<jmethodID>(static_cast<std::uintptr_t>(0x2000));

    std::string input = "in/\xE4\xB8\xAD\xE6\x96\x87/\xF0\x9F\x98\x80.json";
    input.push_back('\0');
    input += "tail";
    const std::string output = "out/\xE6\x96\x87\xE4\xBB\xB6.json";
    const std::string message = "ok \xF0\x9F\x98\x80";
    jni::notifyProgress(&env, listener, mid, 3, 9, true, true, input, output, message);
    jni::notifyProgress(&env, listener, mid, 4, 9, false, false, "", "", "err");

    check(state.calls.size() == 2, "notifyProgress calls listener each time");
    check(state.pushFrames == 2 && state.popFrames == 2 && state.frameDepth == 0,
          "notifyProgress local frames balanced");
    check(state.newStringCalls == 6, "notifyProgress converts all three strings per callback");
    check(!state.exceptionPending, "notifyProgress leaves no pending exception");
    if (state.calls.size() == 2) {
        const auto& first = state.calls[0];
        check(first.done == 3 && first.total == 9 && first.ok && first.flag, "notifyProgress scalar args and true flags");
        std::u16string expectedInput = u"in/\u4e2d\u6587/\U0001F600.json";
        expectedInput.push_back(u'\0');
        expectedInput += u"tail";
        check(first.input == expectedInput, "notifyProgress standard UTF-8 including emoji and NUL");
        check(first.output == u"out/\u6587\u4ef6.json", "notifyProgress output string");
        check(first.message == u"ok \U0001F600", "notifyProgress message string");
        const auto& second = state.calls[1];
        check(second.done == 4 && second.total == 9 && !second.ok && !second.flag, "notifyProgress false flags");
        check(second.input.empty() && second.output.empty() && second.message == u"err", "notifyProgress empty strings");
    }
}

void testNotifyExceptionAndAllocationFailure() {
    FakeState state;
    install(state);
    JNIEnv env{};
    env.functions = &state.table;
    jobject listener = reinterpret_cast<jobject>(static_cast<std::uintptr_t>(0x3000));
    jmethodID mid = reinterpret_cast<jmethodID>(static_cast<std::uintptr_t>(0x2000));

    state.exceptionPending = true;
    jni::notifyProgress(&env, listener, mid, 1, 2, true, false, "in", "out", "");
    check(state.pushFrames == 0 && state.newStringCalls == 0 && state.calls.empty(),
          "pending Java exception skips notification");
    check(state.exceptionPending, "pending Java exception preserved");

    install(state);
    env.functions = &state.table;
    state.throwOnCall = true;
    jni::notifyProgress(&env, listener, mid, 1, 2, true, false, "in", "out", "");
    check(state.calls.size() == 1 && state.popFrames == 1 && state.frameDepth == 0,
          "listener exception still pops local frame");
    check(state.exceptionPending, "listener exception propagated");
    jni::notifyProgress(&env, listener, mid, 2, 2, true, false, "in", "out", "");
    check(state.calls.size() == 1 && state.newStringCalls == 3 && state.pushFrames == 1,
          "later callbacks skipped after listener exception");

    install(state);
    env.functions = &state.table;
    state.failNewStringAt = 2;
    jni::notifyProgress(&env, listener, mid, 1, 2, true, false, "in", "out", "");
    check(state.newStringCalls == 3 && state.calls.empty(), "string allocation failure skips listener call");
    check(state.pushFrames == 1 && state.popFrames == 1 && state.frameDepth == 0,
          "allocation failure releases local frame");
    check(state.exceptionPending, "string allocation failure exception propagated");

    install(state);
    env.functions = &state.table;
    state.failPush = true;
    jni::notifyProgress(&env, listener, mid, 1, 2, true, false, "in", "out", "");
    check(state.newStringCalls == 0 && state.calls.empty() && state.popFrames == 0,
          "PushLocalFrame failure stops notification");
    check(state.exceptionPending, "PushLocalFrame failure exception propagated");
}

}  // namespace

int main() {
    testMethodLookup();
    testNotifyUnicodeAndFlags();
    testNotifyExceptionAndAllocationFailure();
    if (failures == 0) {
        std::cout << "all JNI progress tests passed\n";
        return 0;
    }
    std::cerr << failures << " JNI progress test checks failed\n";
    return 1;
}
