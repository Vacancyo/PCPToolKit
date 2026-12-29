#ifndef PCP_SANDBOX_SPEEDHOOK_H
#define PCP_SANDBOX_SPEEDHOOK_H

#include <jni.h>

class SpeedHook {
public:
    static void init(JNIEnv *env);
    static void onLibraryLoaded(const char *name);
    static void setSpeed(float speed);
};

#endif
