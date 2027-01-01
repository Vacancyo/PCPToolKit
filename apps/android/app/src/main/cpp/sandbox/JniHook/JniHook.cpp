



#include <jni.h>
#include "JNIHook.h"
#include "Log.h"
#include "ArtMethod.h"

static struct {
    int apiLevel;
    unsigned int artFieldSize;
    int artFieldFlagsOffset;

    unsigned int artMethodSize;
    int artMethodFlagsOffset;
    int artMethodNativeOffset;

    int classFlagsOffset;

    jclass methodUtilsClass;
    jmethodID getMethodDescId;
    jmethodID getMethodDeclaringClassId;
    jmethodID getMethodNameId;

} hookEnv;

static const char *getMethodDesc(JNIEnv *env, jobject javaMethod) {
    auto desc = reinterpret_cast<jstring>(env->CallStaticObjectMethod(hookEnv.methodUtilsClass,
                                                                      hookEnv.getMethodDescId,
                                                                      javaMethod));
    return env->GetStringUTFChars(desc, JNI_FALSE);
}

static const char *getMethodDeclaringClass(JNIEnv *env, jobject javaMethod) {
    auto desc = reinterpret_cast<jstring>(env->CallStaticObjectMethod(hookEnv.methodUtilsClass,
                                                                      hookEnv.getMethodDeclaringClassId,
                                                                      javaMethod));
    return env->GetStringUTFChars(desc, JNI_FALSE);
}

static const char *getMethodName(JNIEnv *env, jobject javaMethod) {
    auto desc = reinterpret_cast<jstring>(env->CallStaticObjectMethod(hookEnv.methodUtilsClass,
                                                                      hookEnv.getMethodNameId,
                                                                      javaMethod));
    return env->GetStringUTFChars(desc, JNI_FALSE);
}

inline static uint32_t getAccessFlags(const char *artMethod) {
    return *reinterpret_cast<const uint32_t *>(artMethod + hookEnv.artMethodFlagsOffset);
}

inline static bool setAccessFlags(char *artMethod, uint32_t flags) {
    *reinterpret_cast<uint32_t *>(artMethod + hookEnv.artMethodFlagsOffset) = flags;
    return true;
}

inline static bool addAccessFlag(char *artMethod, uint32_t flag) {
    uint32_t oldFlag = getAccessFlags(artMethod);
    uint32_t newFlag = oldFlag | flag;
    return newFlag != oldFlag && setAccessFlags(artMethod, newFlag);
}

inline static bool clearAccessFlag(char *artMethod, uint32_t flag) {
    uint32_t oldFlag = getAccessFlags(artMethod);
    uint32_t newFlag = oldFlag & ~flag;
    return newFlag != oldFlag && setAccessFlags(artMethod, newFlag);
}

inline static bool hasAccessFlag(char *artMethod, uint32_t flag) {
    uint32_t flags = getAccessFlags(artMethod);
    ALOGD("AccessFlag:flags = 0x%x,flag = 0x%x",flags,flag);
    return (flags & flag) == flag;
}


inline static bool isNativeMethod(char *artMethod) {
    try {
        return hasAccessFlag(artMethod, ACC_NATIVE);
    } catch (...) {
        ALOGD("NativeCore: Error checking native method flag, assuming not native");
        return false;
    }
}

inline static bool clearFastNativeFlag(char *artMethod) {
    
    return hookEnv.apiLevel < __ANDROID_API_P__ && clearAccessFlag(artMethod, ACC_FAST_NATIVE);
}

static void *getArtMethod(JNIEnv *env, jclass clazz, jmethodID methodId) {
    if (hookEnv.apiLevel >= __ANDROID_API_Q__) {
        jclass executable = env->FindClass("java/lang/reflect/Executable");
        jfieldID artId = env->GetFieldID(executable, "artMethod", "J");
        jobject method = env->ToReflectedMethod(clazz, methodId, true);
        return reinterpret_cast<void *>(env->GetLongField(method, artId));
    } else {
        return methodId;
    }
}

static void *getFieldMethod(JNIEnv *env, jobject field) {
    if (hookEnv.apiLevel >= __ANDROID_API_Q__) {
        jclass fieldClass = env->FindClass("java/lang/reflect/Field");
        jmethodID getArtField = env->GetMethodID(fieldClass, "getArtField", "()J");
        return reinterpret_cast<void *>(env->CallLongMethod(field, getArtField));
    } else {
        return env->FromReflectedField(field);
    }
}

bool checkFlags(void *artMethod) {
    char *method = static_cast<char *>(artMethod);
    
    
    try {
        if (!hasAccessFlag(method, ACC_NATIVE)) {
            ALOGD("Method is not native, skipping hook");
            return false;
        }
        clearFastNativeFlag(method);
        return true;
    } catch (...) {
        ALOGD("Error checking method flags, assuming not native");
        return false;
    }
}

void JNIHook::hookJniFun(JNIEnv *env, jobject javaMethod, void *newFun,
                         void **origFun, bool isStatic) {
    const char *className = getMethodDeclaringClass(env, javaMethod);
    const char *methodName = getMethodName(env, javaMethod);
    const char *sign = getMethodDesc(env, javaMethod);
    hookJniFun(env, className, methodName, sign, newFun, origFun, isStatic);
}

void
JNIHook::hookJniFun(JNIEnv *env, const char *className, const char *methodName, const char *sign,
                    void *newFun, void **origFun, bool isStatic) {
    if (hookEnv.artMethodNativeOffset == 0) {
        return;
    }
    jclass clazz = env->FindClass(className);
    if (!clazz) {
        ALOGD("findClass fail: %s %s", className, methodName);
        env->ExceptionClear();
        return;
    }
    jmethodID method = nullptr;
    if (isStatic) {
        method = env->GetStaticMethodID(clazz, methodName, sign);
    } else {
        method = env->GetMethodID(clazz, methodName, sign);
    }
    if (!method) {
        env->ExceptionClear();
        ALOGD("get method id fail: %s %s", className, methodName);
        return;
    }
    JNINativeMethod nativeMethods[] = {
            {methodName, sign, (void *) newFun},
    };

    auto artMethod = reinterpret_cast<uintptr_t *>(getArtMethod(env, clazz, method));
    if (!checkFlags(artMethod)) {
        ALOGD("Skipping hook for non-native method: %s.%s", className, methodName);
        return;
    }
    *origFun = reinterpret_cast<void *>(artMethod[hookEnv.artMethodNativeOffset]);
    if (env->RegisterNatives(clazz, nativeMethods, 1) < 0) {
        ALOGE("jni hook error. class：%s, method：%s", className, methodName);
        return;
    }
    
    if (hookEnv.apiLevel == __ANDROID_API_O__ || hookEnv.apiLevel == __ANDROID_API_O_MR1__) {
        addAccessFlag((char *) artMethod, ACC_FAST_NATIVE);
    }
    ALOGD("register class：%s, method：%s success!", className, methodName);
}

__attribute__((section (".mytext")))  JNICALL void nativeOffset
        (JNIEnv *env, jclass obj) {
}

__attribute__((section (".mytext")))  JNICALL void nativeOffset2
        (JNIEnv *env, jclass obj) {
}

__attribute__((section (".mytext")))  JNICALL void setMethodAccessible
        (JNIEnv *env, jclass obj, jclass clazz, jobject method) {
    jmethodID methodId = env->FromReflectedMethod(method);
    char *artMethod = static_cast<char *>(getArtMethod(env, clazz, methodId));
    addAccessFlag(artMethod, ACC_PUBLIC);
    if (hookEnv.apiLevel >= __ANDROID_API_Q__) {
        addAccessFlag(artMethod, ACC_PUBLIC_API);
    }
}

__attribute__((section (".mytext")))  JNICALL void setFieldAccessible
        (JNIEnv *env, jclass obj, jclass clazz, jobject field) {
    char *artField = static_cast<char *>(getFieldMethod(env, field));
    addAccessFlag(artField, ACC_PUBLIC);
    if (hookEnv.apiLevel >= __ANDROID_API_Q__) {
        addAccessFlag(artField, ACC_PUBLIC_API);
    }
    clearAccessFlag(artField, ACC_FINAL);
}

void registerNative(JNIEnv *env) {
    jclass clazz = env->FindClass("com/pcptoolkit/sandbox/nativebridge/jni/JniHook");
    JNINativeMethod nativeMethods[] = {
            {"nativeOffset",  "()V",                                            (void *) nativeOffset},
            {"nativeOffset2", "()V",                                            (void *) nativeOffset2},
            {"setAccessible", "(Ljava/lang/Class;Ljava/lang/reflect/Method;)V", (void *) setMethodAccessible},
            {"setAccessible", "(Ljava/lang/Class;Ljava/lang/reflect/Field;)V",  (void *) setFieldAccessible},
    };
    if (env->RegisterNatives(clazz, nativeMethods, sizeof(nativeMethods) / sizeof(nativeMethods[0])) < 0) {
        ALOGE("jni register error.");
    }
}

void JNIHook::initJniHook(JNIEnv *env, int apiLevel) {
    registerNative(env);
    hookEnv.apiLevel = apiLevel;

    jclass clazz = env->FindClass("com/pcptoolkit/sandbox/nativebridge/jni/JniHook");
    jmethodID nativeOffsetId = env->GetStaticMethodID(clazz, "nativeOffset", "()V");
    jmethodID nativeOffset2Id = env->GetStaticMethodID(clazz, "nativeOffset2", "()V");

    jfieldID nativeOffsetFieldId = env->GetStaticFieldID(clazz, "NATIVE_OFFSET", "I");
    jfieldID nativeOffsetField2Id = env->GetStaticFieldID(clazz, "NATIVE_OFFSET_2", "I");

    void *nativeOffsetField = getFieldMethod(env, env->ToReflectedField(clazz, nativeOffsetFieldId,
                                                                        true));
    void *nativeOffsetField2 = getFieldMethod(env, env->ToReflectedField(clazz, nativeOffsetField2Id,
                                                                         true));
    hookEnv.artFieldSize = (size_t) nativeOffsetField2 - (size_t) nativeOffsetField;

    void *nativeOffset = getArtMethod(env, clazz, nativeOffsetId);
    void *nativeOffset2 = getArtMethod(env, clazz, nativeOffset2Id);
    hookEnv.artMethodSize = (size_t) nativeOffset2 - (size_t) nativeOffset;

    int i = 0;
    
    auto artMethod = reinterpret_cast<uintptr_t *>(nativeOffset);
    for (i = 0; i < hookEnv.artMethodSize; ++i) {
        if (reinterpret_cast<void *>(artMethod[i]) == nativeOffset) {
            hookEnv.artMethodNativeOffset = i;
            break;
        }
    }
    if(i == hookEnv.artMethodSize){
        ALOGE("init jni hook error. art_method_native_offset not found!");
        return;
    }

    uint32_t flags = 0x0;
    flags = flags | ACC_PUBLIC;
    flags = flags | ACC_STATIC;
    flags = flags | ACC_NATIVE;
    flags = flags | ACC_FINAL;
    if (apiLevel >= __ANDROID_API_Q__) {
        flags = flags | ACC_PUBLIC_API;
    }
    if (apiLevel >= __ANDROID_API_S__) {
        flags = flags | ACC_NTERP_INVOKE_FAST_PATH_FLAG;
    }

    char *start = reinterpret_cast<char *>(artMethod);
    for (i = 1; i < hookEnv.artMethodSize; ++i) {
        auto value = *(uint32_t *) (start + i * sizeof(uint32_t));

        if (value == flags) {
            hookEnv.artMethodFlagsOffset = i * sizeof(uint32_t);
            break;
        }
    }
    if(i == hookEnv.artMethodSize){
        ALOGE("init jni hook error. art_method_flags_offset not found!");
        return;
    }

    flags = 0x0;
    flags = flags | ACC_PUBLIC;
    flags = flags | ACC_STATIC;
    flags = flags | ACC_FINAL;
    if (apiLevel >= __ANDROID_API_Q__) {
        flags = flags | ACC_PUBLIC_API;
    }
    char *fieldStart = reinterpret_cast<char *>(nativeOffsetField);
    for (i = 1; i < hookEnv.artFieldSize; ++i) {
        auto value = *(int32_t *) (fieldStart + i * sizeof(int32_t));
        if (value == flags) {
            hookEnv.artFieldFlagsOffset = i * sizeof(int32_t);
            break;
        }
    }
    if(i == hookEnv.artFieldSize){
        ALOGE("init jni hook error. art_field_flags_offset not found!");
        return;
    }

    hookEnv.methodUtilsClass = env->FindClass("com/pcptoolkit/sandbox/nativebridge/MethodUtils");
    hookEnv.getMethodDescId = env->GetStaticMethodID(hookEnv.methodUtilsClass, "getDesc",
                                                        "(Ljava/lang/reflect/Method;)Ljava/lang/String;");
    hookEnv.getMethodDeclaringClassId = env->GetStaticMethodID(hookEnv.methodUtilsClass,
                                                                   "getDeclaringClass",
                                                                   "(Ljava/lang/reflect/Method;)Ljava/lang/String;");
    hookEnv.getMethodNameId = env->GetStaticMethodID(hookEnv.methodUtilsClass, "getMethodName",
                                                        "(Ljava/lang/reflect/Method;)Ljava/lang/String;");
}

