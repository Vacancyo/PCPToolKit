#include "FileSystemHook.h"
#include "Dobby/dobby.h"
#include "Log.h"
#include "IO.h"
#include "xdl.h"

#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

typedef int (*OpenFn)(const char *pathname, int flags, ...);
typedef FILE *(*FopenFn)(const char *pathname, const char *mode);
typedef FILE *(*FreopenFn)(const char *pathname, const char *mode, FILE *stream);
typedef int (*StatFn)(const char *pathname, struct stat *statbuf);
typedef DIR *(*OpendirFn)(const char *name);
typedef int (*MkdirFn)(const char *pathname, mode_t mode);
typedef int (*UnlinkFn)(const char *pathname);
typedef int (*RemoveFn)(const char *pathname);
typedef int (*RenameFn)(const char *oldpath, const char *newpath);
typedef ssize_t (*ReadlinkFn)(const char *pathname, char *buf, size_t bufsiz);
typedef int (*ChmodFn)(const char *pathname, mode_t mode);
typedef int (*AccessFn)(const char *pathname, int mode);

static OpenFn originalOpen = nullptr;
static OpenFn originalOpen64 = nullptr;
static FopenFn originalFopen = nullptr;
static FreopenFn originalFreopen = nullptr;
static StatFn originalStat = nullptr;
static StatFn originalLstat = nullptr;
static OpendirFn originalOpendir = nullptr;
static MkdirFn originalMkdir = nullptr;
static UnlinkFn originalUnlink = nullptr;
static RemoveFn originalRemove = nullptr;
static RenameFn originalRename = nullptr;
static ReadlinkFn originalReadlink = nullptr;
static ChmodFn originalChmod = nullptr;
static AccessFn originalAccess = nullptr;

static bool isBlockedPath(const char *pathname) {
    return pathname != nullptr &&
           (strstr(pathname, "resource-cache") ||
            strstr(pathname, "@idmap") ||
            strstr(pathname, ".frro") ||
            strstr(pathname, "systemui") ||
            strstr(pathname, "data@resource-cache@"));
}

static const char *redirectPath(const char *pathname) {
    if (pathname == nullptr) {
        return nullptr;
    }
    const char *redirected = IO::redirectPath(pathname);
    if (redirected != nullptr && redirected != pathname) {
        ALOGD("FileSystemHook: redirect %s -> %s", pathname, redirected);
    }
    return redirected;
}

static void releaseRedirectedPath(const char *original, const char *redirected) {
    if (redirected != nullptr && redirected != original) {
        free(const_cast<char *>(redirected));
    }
}

static bool openNeedsMode(int flags) {
    if ((flags & O_CREAT) != 0) {
        return true;
    }
#ifdef O_TMPFILE
    if ((flags & O_TMPFILE) == O_TMPFILE) {
        return true;
    }
#endif
    return false;
}

int hookedOpen(const char *pathname, int flags, ...) {
    if (originalOpen == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }

    va_list args;
    va_start(args, flags);
    mode_t mode = 0;
    if (openNeedsMode(flags)) {
        mode = va_arg(args, mode_t);
    }
    va_end(args);

    const char *redirected = redirectPath(pathname);
    int result = openNeedsMode(flags)
                 ? originalOpen(redirected, flags, mode)
                 : originalOpen(redirected, flags);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedOpen64(const char *pathname, int flags, ...) {
    if (originalOpen64 == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }

    va_list args;
    va_start(args, flags);
    mode_t mode = 0;
    if (openNeedsMode(flags)) {
        mode = va_arg(args, mode_t);
    }
    va_end(args);

    const char *redirected = redirectPath(pathname);
    int result = openNeedsMode(flags)
                 ? originalOpen64(redirected, flags, mode)
                 : originalOpen64(redirected, flags);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

FILE *hookedFopen(const char *pathname, const char *mode) {
    if (originalFopen == nullptr) {
        errno = ENOSYS;
        return nullptr;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return nullptr;
    }
    const char *redirected = redirectPath(pathname);
    FILE *result = originalFopen(redirected, mode);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

FILE *hookedFreopen(const char *pathname, const char *mode, FILE *stream) {
    if (originalFreopen == nullptr) {
        errno = ENOSYS;
        return nullptr;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return nullptr;
    }
    const char *redirected = redirectPath(pathname);
    FILE *result = originalFreopen(redirected, mode, stream);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedStat(const char *pathname, struct stat *statbuf) {
    if (originalStat == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalStat(redirected, statbuf);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedLstat(const char *pathname, struct stat *statbuf) {
    if (originalLstat == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalLstat(redirected, statbuf);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

DIR *hookedOpendir(const char *name) {
    if (originalOpendir == nullptr) {
        errno = ENOSYS;
        return nullptr;
    }
    if (isBlockedPath(name)) {
        errno = ENOENT;
        return nullptr;
    }
    const char *redirected = redirectPath(name);
    DIR *result = originalOpendir(redirected);
    releaseRedirectedPath(name, redirected);
    return result;
}

int hookedMkdir(const char *pathname, mode_t mode) {
    if (originalMkdir == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalMkdir(redirected, mode);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedUnlink(const char *pathname) {
    if (originalUnlink == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalUnlink(redirected);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedRemove(const char *pathname) {
    if (originalRemove == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalRemove(redirected);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedRename(const char *oldpath, const char *newpath) {
    if (originalRename == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(oldpath) || isBlockedPath(newpath)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirectedOld = redirectPath(oldpath);
    const char *redirectedNew = redirectPath(newpath);
    int result = originalRename(redirectedOld, redirectedNew);
    releaseRedirectedPath(oldpath, redirectedOld);
    releaseRedirectedPath(newpath, redirectedNew);
    return result;
}

ssize_t hookedReadlink(const char *pathname, char *buf, size_t bufsiz) {
    if (originalReadlink == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    ssize_t result = originalReadlink(redirected, buf, bufsiz);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedChmod(const char *pathname, mode_t mode) {
    if (originalChmod == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalChmod(redirected, mode);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

int hookedAccess(const char *pathname, int mode) {
    if (originalAccess == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    if (isBlockedPath(pathname)) {
        errno = ENOENT;
        return -1;
    }
    const char *redirected = redirectPath(pathname);
    int result = originalAccess(redirected, mode);
    releaseRedirectedPath(pathname, redirected);
    return result;
}

static bool hookSymbol(void *handle,
                       const char *name,
                       void *replacement,
                       void **origin) {
    void *target = xdl_sym(handle, name, nullptr);
    if (target == nullptr) {
        ALOGE("FileSystemHook: Symbol %s not found", name);
        return false;
    }
    if (DobbyHook(target, replacement, origin) != 0) {
        ALOGE("FileSystemHook: Failed to hook %s", name);
        return false;
    }
    ALOGD("FileSystemHook: Hooked %s at %p", name, target);
    return true;
}

void FileSystemHook::init() {
    ALOGD("FileSystemHook: Initializing file system hooks");

    void *handle = xdl_open("libc.so", XDL_DEFAULT);
    if (handle == nullptr) {
        ALOGE("FileSystemHook: Failed to open libc.so");
        return;
    }

    void *openTarget = xdl_sym(handle, "open", nullptr);
    void *open64Target = xdl_sym(handle, "open64", nullptr);
    if (openTarget != nullptr) {
        if (DobbyHook(openTarget, (void *) hookedOpen, (void **) &originalOpen) == 0) {
            ALOGD("FileSystemHook: Hooked open at %p", openTarget);
        } else {
            ALOGE("FileSystemHook: Failed to hook open");
        }
    }
    if (open64Target != nullptr && open64Target != openTarget) {
        if (DobbyHook(open64Target, (void *) hookedOpen64, (void **) &originalOpen64) == 0) {
            ALOGD("FileSystemHook: Hooked open64 at %p", open64Target);
        } else {
            ALOGE("FileSystemHook: Failed to hook open64");
        }
    } else if (open64Target != nullptr) {
        originalOpen64 = originalOpen;
    }

    hookSymbol(handle, "fopen", (void *) hookedFopen, (void **) &originalFopen);
    hookSymbol(handle, "freopen", (void *) hookedFreopen, (void **) &originalFreopen);
    hookSymbol(handle, "stat", (void *) hookedStat, (void **) &originalStat);
    hookSymbol(handle, "lstat", (void *) hookedLstat, (void **) &originalLstat);
    hookSymbol(handle, "opendir", (void *) hookedOpendir, (void **) &originalOpendir);
    hookSymbol(handle, "mkdir", (void *) hookedMkdir, (void **) &originalMkdir);
    hookSymbol(handle, "unlink", (void *) hookedUnlink, (void **) &originalUnlink);
    hookSymbol(handle, "remove", (void *) hookedRemove, (void **) &originalRemove);
    hookSymbol(handle, "rename", (void *) hookedRename, (void **) &originalRename);
    hookSymbol(handle, "readlink", (void *) hookedReadlink, (void **) &originalReadlink);
    hookSymbol(handle, "chmod", (void *) hookedChmod, (void **) &originalChmod);
    hookSymbol(handle, "access", (void *) hookedAccess, (void **) &originalAccess);

    xdl_close(handle);
}
