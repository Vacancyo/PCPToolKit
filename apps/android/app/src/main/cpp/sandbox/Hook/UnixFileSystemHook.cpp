



#include <IO.h>
#include "UnixFileSystemHook.h"
#import "JniHook/JniHook.h"
#include "BaseHook.h"


HOOK_JNI(jstring, Canonicalize0, JNIEnv *env, jobject obj, jstring path) {
    jstring redirect = IO::redirectPath(env, path);
    return originalCanonicalize0(env, obj, redirect);
}


HOOK_JNI(jint, GetBooleanAttributes0, JNIEnv *env, jobject obj, jstring abspath) {
    jstring redirect = IO::redirectPath(env, abspath);
    return originalGetBooleanAttributes0(env, obj, redirect);
}


HOOK_JNI(jlong, GetLastModifiedTime0, JNIEnv *env, jobject obj, jobject path) {
    jobject redirect = IO::redirectPath(env, path);
    return originalGetLastModifiedTime0(env, obj, redirect);
}


HOOK_JNI(jboolean, SetPermission0, JNIEnv *env, jobject obj, jobject file, jint access,
         jboolean enable, jboolean owneronly) {
    jobject redirect = IO::redirectPath(env, file);
    return originalSetPermission0(env, obj, redirect, access, enable, owneronly);
}


HOOK_JNI(jboolean, CreateFileExclusively0, JNIEnv *env, jobject obj, jstring path) {
    jstring redirect = IO::redirectPath(env, path);
    return originalCreateFileExclusively0(env, obj, redirect);
}


HOOK_JNI(jobjectArray, List0, JNIEnv *env, jobject obj, jobject file) {
    jobject redirect = IO::redirectPath(env, file);
    return originalList0(env, obj, redirect);
}


HOOK_JNI(jboolean, CreateDirectory0, JNIEnv *env, jobject obj, jobject path) {
    jobject redirect = IO::redirectPath(env, path);
    return originalCreateDirectory0(env, obj, redirect);
}


HOOK_JNI(jboolean, SetLastModifiedTime0, JNIEnv *env, jobject obj, jobject file, jobject time) {
    jobject redirect = IO::redirectPath(env, file);
    return originalSetLastModifiedTime0(env, obj, redirect, time);
}


HOOK_JNI(jboolean, SetReadOnly0, JNIEnv *env, jobject obj, jobject file) {
    jobject redirect = IO::redirectPath(env, file);
    return originalSetReadOnly0(env, obj, redirect);
}


HOOK_JNI(jboolean, GetSpace0, JNIEnv *env, jobject obj, jobject file, jint t) {
    jobject redirect = IO::redirectPath(env, file);
    return originalGetSpace0(env, obj, redirect, t);
}

void UnixFileSystemHook::init(JNIEnv *env) {
    const char *className = "java/io/UnixFileSystem";
    
    
    try {
        JNIHook::hookJniFun(env, className, "canonicalize0", "(Ljava/lang/String;)Ljava/lang/String;",
                            (void *) hookedCanonicalize0, (void **) (&originalCanonicalize0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook canonicalize0, continuing without it");
    }
    



    
    
    try {
        JNIHook::hookJniFun(env, className, "getLastModifiedTime0", "(Ljava/io/File;)J",
                            (void *) hookedGetLastModifiedTime0, (void **) (&originalGetLastModifiedTime0),
                            false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook getLastModifiedTime0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "setPermission0", "(Ljava/io/File;IZZ)Z",
                            (void *) hookedSetPermission0, (void **) (&originalSetPermission0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook setPermission0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "createFileExclusively0", "(Ljava/lang/String;)Z",
                            (void *) hookedCreateFileExclusively0,
                            (void **) (&originalCreateFileExclusively0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook createFileExclusively0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "list0", "(Ljava/io/File;)[Ljava/lang/String;",
                            (void *) hookedList0, (void **) (&originalList0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook list0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "createDirectory0", "(Ljava/io/File;)Z",
                            (void *) hookedCreateDirectory0, (void **) (&originalCreateDirectory0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook createDirectory0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "setLastModifiedTime0", "(Ljava/io/File;J)Z",
                            (void *) hookedSetLastModifiedTime0, (void **) (&originalSetLastModifiedTime0),
                            false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook setLastModifiedTime0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "setReadOnly0", "(Ljava/io/File;)Z",
                            (void *) hookedSetReadOnly0, (void **) (&originalSetReadOnly0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook setReadOnly0, continuing without it");
    }
    
    try {
        JNIHook::hookJniFun(env, className, "getSpace0", "(Ljava/io/File;I)J",
                            (void *) hookedGetSpace0, (void **) (&originalGetSpace0), false);
    } catch (...) {
        ALOGD("UnixFileSystemHook: Failed to hook getSpace0, continuing without it");
    }
}