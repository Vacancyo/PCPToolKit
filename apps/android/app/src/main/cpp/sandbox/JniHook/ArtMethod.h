


#include <stdio.h>

#ifndef ARTHOOK_ART_METHOD_H
#define ARTHOOK_ART_METHOD_H

#define __ANDROID_API_R__ 30
#define __ANDROID_API_Q__ 29
#define __ANDROID_API_P__ 28

static constexpr uint32_t ACC_PUBLIC =       0x0001;  
static constexpr uint32_t ACC_PRIVATE =      0x0002;  
static constexpr uint32_t ACC_PROTECTED =    0x0004;  
static constexpr uint32_t ACC_STATIC =       0x0008;  
static constexpr uint32_t ACC_FINAL =        0x0010;  
static constexpr uint32_t ACC_SYNCHRONIZED = 0x0020;  
static constexpr uint32_t ACC_SUPER =        0x0020;  
static constexpr uint32_t ACC_VOLATILE =     0x0040;  
static constexpr uint32_t ACC_BRIDGE =       0x0040;  
static constexpr uint32_t ACC_TRANSIENT =    0x0080;  
static constexpr uint32_t ACC_VARARGS =      0x0080;  
static constexpr uint32_t ACC_NATIVE =       0x0100;  
static constexpr uint32_t ACC_INTERFACE =    0x0200;  
static constexpr uint32_t ACC_ABSTRACT =     0x0400;  
static constexpr uint32_t ACC_STRICT =       0x0800;  
static constexpr uint32_t ACC_SYNTHETIC =    0x1000;  
static constexpr uint32_t ACC_ANNOTATION =   0x2000;  
static constexpr uint32_t ACC_ENUM =         0x4000;  

static constexpr uint32_t ACC_PUBLIC_API =             0x10000000;  
static constexpr uint32_t ACC_CORE_PLATFORM_API =       0x20000000;  




static constexpr uint32_t ACC_FAST_NATIVE =            0x00080000;  
static constexpr uint32_t ACC_CRITICAL_NATIVE =        0x00100000;  

static constexpr uint32_t ACC_NTERP_INVOKE_FAST_PATH_FLAG     = 0x00200000;  

#endif 
