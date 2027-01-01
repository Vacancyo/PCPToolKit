#include <android/log.h>

#define TAG "NativeCore"

#if 1
#define logPrintError(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)
#define logPrintDebug(...) __android_log_print(ANDROID_LOG_DEBUG, TAG, __VA_ARGS__)
#else
#define logPrintError(...)
#endif

#define ALOGE(...) logPrintError(__VA_ARGS__)
#define ALOGD(...) logPrintDebug(__VA_ARGS__)

#ifndef SPEED_LOG_H
#define SPEED_LOG_H 1

#endif
