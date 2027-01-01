



#include "BinderHook.h"
#include <IO.h>
#include <SandboxNativeCore.h>
#include "UnixFileSystemHook.h"
#import "JniHook/JniHook.h"



HOOK_JNI(jint, GetCallingUid, JNIEnv *env, jobject obj) {
    int orig = originalGetCallingUid(env, obj);
    return SandboxNativeCore::getCallingUid(env, orig);
}


void BinderHook::init(JNIEnv *env) {
    const char *clazz = "android/os/Binder";
    JNIHook::hookJniFun(env, clazz, "getCallingUid", "()I", (void *) hookedGetCallingUid,
                        (void **) (&originalGetCallingUid), true);
}