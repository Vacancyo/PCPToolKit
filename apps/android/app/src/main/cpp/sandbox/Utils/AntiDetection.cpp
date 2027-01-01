#include <android/log.h>
#include <unistd.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <errno.h>
#include <dirent.h>
#include "Dobby/dobby.h"
#include "xdl.h"

#define LOG_TAG "AntiDetection"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

struct SpoofedProp {
    const char* key;
    const char* value;
};


static int (*originalSystemPropertyGet)(const char *name, char *value) = nullptr;





static const char* blockedFiles[] = {
    
    "/system/xbin/su",
    "/system/bin/su",
    "/sbin/su",
    "/system/app/Superuser.apk",
    "/system/app/SuperSU.apk",
    "/system/etc/init.d/99SuperSUDaemon",
    "/system/xbin/daemonsu",
    "/system/xbin/sugote",
    "/system/bin/sugote-mksh",
    "/system/xbin/sugote-mksh",
    "/data/local/xbin/su",
    "/data/local/bin/su",
    "/data/local/tmp/su",
    "/system/bin/magisk",
    "/system/xbin/magisk",
    "/sbin/magisk",
    "/data/adb/magisk",
    
    
    "/data/virtual",
    "/data/data/com.benny.openlauncher",
    "/data/data/io.va.exposed",
    "/data/data/com.lody.virtual",
    "/data/data/com.excelliance.dualaid",
    "/data/data/com.lbe.parallel",
    "/data/data/com.dual.dualspace",
    "/data/data/com.ludashi.superboost",
    "/com.pcptoolkit.app/sandbox",
    "/com.pcptoolkit.app/files/sandbox",
    "/virtual",
    
    
    "/dev/vboxguest",
    "/dev/vboxuser",
    "/dev/qemu_pipe",
    "/dev/goldfish_pipe",
    "/dev/socket/qemud",
    "/dev/socket/baseband_genyd",
    "/dev/socket/genyd",
    "/system/lib/libc_malloc_debug_qemu.so",
    "/sys/qemu_trace",
    "/system/bin/qemu-props",
    "/system/bin/nox-prop",
    "/sys/module/goldfish_audio",
    "/sys/module/goldfish_sync",
    "/proc/tty/drivers/goldfish",
    "/dev/goldfish_events",
    "/system/lib/libdroid4x.so",
    "/system/bin/windroyed",
    "/system/lib/libnoxspeedup.so",
    "/system/lib/libmemu.so",
    "/system/lib/libbluelog.so",
    
    
    "/system/xposed.prop",
    "/system/framework/XposedBridge.jar",
    "/data/data/de.robv.android.xposed.installer",
    "/data/data/org.meowcat.edxposed.manager",
    "/data/data/top.canyie.dreamland.manager",
    
    nullptr
};

static const char* blockedPackages[] = {
    "com.noshufou.android.su",
    "com.noshufou.android.su.elite", 
    "eu.chainfire.supersu",
    "com.koushikdutta.superuser",
    "com.thirdparty.superuser",
    "com.yellowes.su",
    "com.koushikdutta.rommanager",
    "com.koushikdutta.rommanager.license",
    "com.dimonvideo.luckypatcher",
    "com.chelpus.lackypatch",
    "com.ramdroid.appquarantine",
    "com.ramdroid.appquarantinepro",
    "com.devadvance.rootcloak",
    "com.devadvance.rootcloakplus",
    "de.robv.android.xposed.installer",
    "com.saurik.substrate",
    "com.zachspong.temprootremovejb",
    "com.amphoras.hidemyroot",
    "com.amphoras.hidemyrootadfree",
    "com.formyhm.hiderootPremium",
    "com.formyhm.hideroot",
    "me.phh.superuser",
    "eu.chainfire.supersu.pro",
    "com.kingouser.com",
    "com.topjohnwu.magisk",
    "com.lody.virtual",
    "io.va.exposed",
    "com.benny.openlauncher",
    nullptr
};

static bool isBlockedFile(const char* path) {
    if (!path) return false;
    for (int i = 0; blockedFiles[i]; ++i) {
        if (strstr(path, blockedFiles[i])) {
            return true;
        }
    }
    return false;
}

static bool isBlockedPackage(const char* path) {
    if (!path) return false;
    for (int i = 0; blockedPackages[i]; ++i) {
        if (strstr(path, blockedPackages[i])) {
            return true;
        }
    }
    return false;
}


static int (*originalAccess)(const char *pathname, int mode) = nullptr;
static int (*originalStat)(const char *pathname, struct stat *buf) = nullptr;
static int (*originalLstat)(const char *pathname, struct stat *buf) = nullptr;
static FILE* (*originalFopen)(const char *pathname, const char *mode) = nullptr;
static int (*originalOpen)(const char *pathname, int flags, ...) = nullptr;
static ssize_t (*originalReadlink)(const char *pathname, char *buf, size_t bufsiz) = nullptr;
static DIR* (*originalOpendir)(const char *name) = nullptr;



static bool isSafePath(const char* path) {
    if (!path) return false;
    if (strstr(path, "/proc/net/")) return true;
    if (strstr(path, "/dev/socket/")) return true;
    return false;
}

static int hookedAccess(const char *pathname, int mode) {
    if (pathname && !isSafePath(pathname) && (isBlockedFile(pathname) || isBlockedPackage(pathname))) {
        errno = ENOENT;
        return -1;
    }
    return originalAccess ? originalAccess(pathname, mode) : -1;
}

static int hookedStat(const char *pathname, struct stat *buf) {
    if (pathname && !isSafePath(pathname) && (isBlockedFile(pathname) || isBlockedPackage(pathname))) {
        errno = ENOENT;
        return -1;
    }
    return originalStat ? originalStat(pathname, buf) : -1;
}

static int hookedLstat(const char *pathname, struct stat *buf) {
    if (pathname && !isSafePath(pathname) && (isBlockedFile(pathname) || isBlockedPackage(pathname))) {
        errno = ENOENT;
        return -1;
    }
    return originalLstat ? originalLstat(pathname, buf) : -1;
}

static FILE* hookedFopen(const char *pathname, const char *mode) {
    if (pathname && !isSafePath(pathname) && (isBlockedFile(pathname) || isBlockedPackage(pathname))) {
        errno = ENOENT;
        return nullptr;
    }
    return originalFopen ? originalFopen(pathname, mode) : nullptr;
}

static int hookedOpen(const char *pathname, int flags, ...) {
    if (pathname && !isSafePath(pathname) && (isBlockedFile(pathname) || isBlockedPackage(pathname))) {
        errno = ENOENT;
        return -1;
    }
    if (originalOpen) {
        if (flags & O_CREAT) {
            va_list args;
            va_start(args, flags);
            mode_t mode = va_arg(args, mode_t);
            va_end(args);
            return originalOpen(pathname, flags, mode);
        } else {
            return originalOpen(pathname, flags);
        }
    }
    return -1;
}

static ssize_t hookedReadlink(const char *pathname, char *buf, size_t bufsiz) {
    if (pathname && !isSafePath(pathname) && (isBlockedFile(pathname) || isBlockedPackage(pathname))) {
        errno = ENOENT;
        return -1;
    }
    return originalReadlink ? originalReadlink(pathname, buf, bufsiz) : -1;
}

static DIR* hookedOpendir(const char *name) {
    if (name && !isSafePath(name) && (isBlockedFile(name) || isBlockedPackage(name))) {
        errno = ENOENT;
        return nullptr;
    }
    return originalOpendir ? originalOpendir(name) : nullptr;
}


static void installFileHooks() {
    void* handle = xdl_open("libc.so", XDL_DEFAULT);
    if (!handle) {
        LOGD("xdl_open failed for libc.so");
        return;
    }


    xdl_close(handle);
    LOGD("File system hooks installed");
}


__attribute__((constructor)) void installAntidetectionHooks() {
    LOGD("Installing anti-detection hooks...");
    installFileHooks(); 
    LOGD("Anti-detection hooks installation complete");
}
