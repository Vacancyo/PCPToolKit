



#ifndef PCP_SANDBOX_RUNTIMEHOOK_H
#define PCP_SANDBOX_RUNTIMEHOOK_H


#include "BaseHook.h"
#include <jni.h>

class RuntimeHook : public BaseHook {
public:
    static void init(JNIEnv *env);
};


#endif 
