



#include "RuntimeHook.h"
#import "JniHook/JniHook.h"
#include "SandboxNativeCore.h"
#include "SpeedHook.h"

HOOK_JNI(jstring, NativeLoad, JNIEnv *env, jobject obj, jstring name, jobject classLoader) {
    const char *nameC = env->GetStringUTFChars(name, JNI_FALSE);
    ALOGD("nativeLoad: %s", nameC);
    jstring result = originalNativeLoad(env, obj, name, classLoader);
    SpeedHook::onLibraryLoaded(nameC);
    env->ReleaseStringUTFChars(name, nameC);
    return result;
}

HOOK_JNI(jstring, NativeLoad2, JNIEnv *env, jobject obj, jstring name, jobject classLoader,
         jobject caller) {
    const char *nameC = env->GetStringUTFChars(name, JNI_FALSE);
    ALOGD("nativeLoad: %s", nameC);
    jstring result = originalNativeLoad2(env, obj, name, classLoader, caller);
    SpeedHook::onLibraryLoaded(nameC);
    env->ReleaseStringUTFChars(name, nameC);
    return result;
}

void RuntimeHook::init(JNIEnv *env) {
    const char *className = "java/lang/Runtime";
    if (SandboxNativeCore::getApiLevel() >= __ANDROID_API_Q__) {
        JNIHook::hookJniFun(env, className, "nativeLoad",
                            "(Ljava/lang/String;Ljava/lang/ClassLoader;Ljava/lang/Class;)Ljava/lang/String;",
                            (void *) hookedNativeLoad2,
                            (void **) (&originalNativeLoad2), true);
    } else {
        JNIHook::hookJniFun(env, className, "nativeLoad",
                            "(Ljava/lang/String;Ljava/lang/ClassLoader;)Ljava/lang/String;",
                            (void *) hookedNativeLoad,
                            (void **) (&originalNativeLoad), true);
    }
}
