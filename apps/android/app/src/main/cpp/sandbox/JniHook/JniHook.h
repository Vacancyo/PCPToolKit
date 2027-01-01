



#ifndef VIRTUAL_APP_JNIHOOK_H
#define VIRTUAL_APP_JNIHOOK_H

#include "ArtMethod.h"

#define HOOK_JNI(ret, functionName, ...) \
  ret (*original##functionName)(__VA_ARGS__); \
  ret hooked##functionName(__VA_ARGS__)

class JNIHook {
public:
    static void initJniHook(JNIEnv *env, int apiLevel);
    static void hookJniFun(JNIEnv *env, const char *className, const char *methodName, const char *sign, void * newFun, void ** origFun,
                           bool isStatic);
    static void hookJniFun(JNIEnv *env, jobject javaMethod, void *newFun, void **origFun, bool isStatic);
};

#endif 
