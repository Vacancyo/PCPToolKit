



#ifndef PCP_SANDBOX_NATIVE_CORE_H
#define PCP_SANDBOX_NATIVE_CORE_H

#include <jni.h>

#define VMCORE_CLASS "com/pcptoolkit/sandbox/core/NativeCore"

class SandboxNativeCore {
public:
    static JavaVM *getJavaVM();
    static int getApiLevel();
    static int getCallingUid(JNIEnv *env, int orig);
    static jstring redirectPathString(JNIEnv *env, jstring path);
    static jobject redirectPathFile(JNIEnv *env, jobject path);
    static jlongArray loadEmptyDex(JNIEnv *env);
};


#endif 
