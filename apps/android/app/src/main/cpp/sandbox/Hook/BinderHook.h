



#ifndef PCP_SANDBOX_BINDERHOOK_H
#define PCP_SANDBOX_BINDERHOOK_H


#include "BaseHook.h"

class BinderHook : public BaseHook{
public:
    static void init(JNIEnv *env);
};

#endif 
