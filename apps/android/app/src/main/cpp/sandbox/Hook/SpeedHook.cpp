#include "SpeedHook.h"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <dlfcn.h>
#include <mutex>
#include <limits>
#include <string>
#include <sys/time.h>
#include <time.h>

#include "Dobby/dobby.h"
#include "Log.h"
#include "xdl.h"

namespace {
constexpr const char *TARGET_LIBRARY = "libSrc.so";
constexpr const char *STEADY_CLOCK_SYMBOL =
        "_ZNSt6__ndk16chrono12steady_clock3nowEv";
constexpr const char *SYSTEM_CLOCK_SYMBOL =
        "_ZNSt6__ndk16chrono12system_clock3nowEv";

using ClockGettime = int (*)(clockid_t, timespec *);
using Gettimeofday = int (*)(timeval *, struct timezone *);
using ChronoNow = int64_t (*)();

std::atomic<bool> chronoHooksInstalled{false};
// One version protects the rate and all clock anchors. Every field is atomic:
// a plain-field seqlock would still be a C++ data race.
enum ClockDomain { MONOTONIC, MONOTONIC_RAW, BOOTTIME, REALTIME, DOMAIN_COUNT };
struct ClockAnchor {
    std::atomic<int64_t> raw{0};
    std::atomic<int64_t> value{0};
};
struct ClockSnapshot {
    double speed;
    int64_t raw;
    int64_t value;
};
std::atomic<uint64_t> clockVersion{0};
std::atomic<double> currentGameSpeed{1.0};
ClockAnchor anchors[DOMAIN_COUNT];
std::mutex speedMutex;
ClockGettime originalClockGettime = nullptr;
Gettimeofday originalGettimeofday = nullptr;
std::atomic<uintptr_t> gameTextStart{0};
std::atomic<uintptr_t> gameTextEnd{0};

void cacheGameLibraryRange() {
    if (gameTextStart.load(std::memory_order_acquire) != 0) return;
    void *handle = xdl_open(TARGET_LIBRARY, XDL_DEFAULT);
    if (handle == nullptr) return;

    xdl_info_t info{};
    if (xdl_info(handle, XDL_DI_DLINFO, &info) != 0 ||
        info.dli_fbase == nullptr || info.dlpi_phdr == nullptr) {
        return;
    }

    uintptr_t base = reinterpret_cast<uintptr_t>(info.dli_fbase);
    uintptr_t start = UINTPTR_MAX;
    uintptr_t end = 0;
    for (size_t i = 0; i < info.dlpi_phnum; i++) {
        const ElfW(Phdr) &phdr = info.dlpi_phdr[i];
        if (phdr.p_type != PT_LOAD || (phdr.p_flags & PF_X) == 0) continue;
        uintptr_t segmentStart = base + phdr.p_vaddr;
        uintptr_t segmentEnd = segmentStart + phdr.p_memsz;
        start = std::min(start, segmentStart);
        end = std::max(end, segmentEnd);
    }
    if (start < end) {
        gameTextStart.store(start, std::memory_order_release);
        gameTextEnd.store(end, std::memory_order_release);
    }
}

bool isGameLibraryCaller(void *returnAddress) {
    uintptr_t address = reinterpret_cast<uintptr_t>(returnAddress);
    uintptr_t start = gameTextStart.load(std::memory_order_acquire);
    uintptr_t end = gameTextEnd.load(std::memory_order_acquire);
    return start != 0 && address >= start && address < end;
}

int64_t scaleValue(int64_t raw, const ClockSnapshot &state) {
    if (state.speed == 1.0 && state.raw == state.value) return raw;
    // Subtract before multiplying, including for CLOCK_REALTIME (epoch ns).
    const long double scaled = static_cast<long double>(state.value) +
            (static_cast<long double>(raw) - state.raw) * state.speed;
    if (scaled <= 0) return 0;
    if (scaled >= static_cast<long double>(std::numeric_limits<int64_t>::max())) {
        return std::numeric_limits<int64_t>::max();
    }
    return static_cast<int64_t>(scaled);
}

ClockSnapshot loadClock(ClockDomain domain) {
    return {currentGameSpeed.load(), anchors[domain].raw.load(), anchors[domain].value.load()};
}

bool currentRawNanoseconds(clockid_t clockId, int64_t &raw) {
    timespec value{};
    int result = originalClockGettime != nullptr
            ? originalClockGettime(clockId, &value)
            : clock_gettime(clockId, &value);
    if (result != 0) return false;
    raw = static_cast<int64_t>(value.tv_sec) * 1000000000LL + value.tv_nsec;
    return true;
}

int64_t scaledNow(clockid_t clockId, ClockDomain domain) {
    for (;;) {
        const uint64_t version = clockVersion.load();
        if (version & 1) continue;
        int64_t raw = 0;
        if (!currentRawNanoseconds(clockId, raw)) return 0;
        const ClockSnapshot state = loadClock(domain);
        if (clockVersion.load() == version) return scaleValue(raw, state);
    }
}

int hookedClockGettime(clockid_t clockId, timespec *value) {
    ClockGettime original = originalClockGettime != nullptr ? originalClockGettime : clock_gettime;
    ClockDomain domain;
    if (!isGameLibraryCaller(__builtin_return_address(0)) || value == nullptr) {
        return original(clockId, value);
    }
    switch (clockId) {
        case CLOCK_MONOTONIC: domain = MONOTONIC; break;
        case CLOCK_MONOTONIC_RAW: domain = MONOTONIC_RAW; break;
        case CLOCK_BOOTTIME: domain = BOOTTIME; break;
        case CLOCK_REALTIME:
        case CLOCK_REALTIME_COARSE: domain = REALTIME; break;
        default: return original(clockId, value);
    }
    for (;;) {
        const uint64_t version = clockVersion.load();
        if (version & 1) continue;
        const int result = original(clockId, value);
        if (result != 0) return result;
        const ClockSnapshot state = loadClock(domain);
        if (clockVersion.load() != version) continue;
        const int64_t raw = static_cast<int64_t>(value->tv_sec) * 1000000000LL + value->tv_nsec;
        const int64_t scaled = scaleValue(raw, state);
        value->tv_sec = static_cast<time_t>(scaled / 1000000000LL);
        value->tv_nsec = static_cast<long>(scaled % 1000000000LL);
        return result;
    }
}

int hookedGettimeofday(timeval *value, struct timezone *timezoneValue) {
    if (value == nullptr || !isGameLibraryCaller(__builtin_return_address(0))) {
        return originalGettimeofday != nullptr
                ? originalGettimeofday(value, timezoneValue)
                : gettimeofday(value, timezoneValue);
    }
    for (;;) {
        const uint64_t version = clockVersion.load();
        if (version & 1) continue;
        const int result = originalGettimeofday != nullptr
                ? originalGettimeofday(value, timezoneValue)
                : gettimeofday(value, timezoneValue);
        if (result != 0) return result;
        const ClockSnapshot state = loadClock(REALTIME);
        if (clockVersion.load() != version) continue;
        const int64_t raw = static_cast<int64_t>(value->tv_sec) * 1000000000LL +
                            static_cast<int64_t>(value->tv_usec) * 1000LL;
        const int64_t scaled = scaleValue(raw, state);
        value->tv_sec = static_cast<time_t>(scaled / 1000000000LL);
        value->tv_usec = static_cast<suseconds_t>((scaled % 1000000000LL) / 1000LL);
        return result;
    }
}

int64_t hookedSteadyClockNow() {
    return scaledNow(CLOCK_MONOTONIC, MONOTONIC);
}

int64_t hookedSystemClockNow() {
    return scaledNow(CLOCK_REALTIME, REALTIME);
}

void hookChronoSymbol(
        void *handle,
        const char *symbol,
        void *replacement,
        void **origin
) {
    void *target = xdl_sym(handle, symbol, nullptr);
    if (target == nullptr) {
        ALOGE("SpeedHook: symbol not found: %s", symbol);
        return;
    }
    int result = DobbyHook(target, replacement, origin);
    if (result == 0) {
        ALOGD("SpeedHook: hooked %s at %p", symbol, target);
    } else {
        ALOGE("SpeedHook: failed to hook %s, result=%d", symbol, result);
    }
}
}

void SpeedHook::init(JNIEnv *env) {
    cacheGameLibraryRange();
    void *libc = xdl_open("libc.so", XDL_DEFAULT);
    if (libc == nullptr) {
        ALOGE("SpeedHook: failed to open libc.so");
        return;
    }
    if (originalClockGettime == nullptr) {
        void *target = xdl_sym(libc, "clock_gettime", nullptr);
        if (target == nullptr) {
            ALOGE("SpeedHook: clock_gettime not found");
        } else if (DobbyHook(target, reinterpret_cast<void *>(hookedClockGettime),
                             reinterpret_cast<void **>(&originalClockGettime)) == 0) {
        } else {
            ALOGE("SpeedHook: failed to hook clock_gettime");
        }
    }
    if (originalGettimeofday == nullptr) {
        void *target = xdl_sym(libc, "gettimeofday", nullptr);
        if (target == nullptr) {
            ALOGE("SpeedHook: gettimeofday not found");
        } else if (DobbyHook(target, reinterpret_cast<void *>(hookedGettimeofday),
                             reinterpret_cast<void **>(&originalGettimeofday)) == 0) {
        } else {
            ALOGE("SpeedHook: failed to hook gettimeofday");
        }
    }
    if (gameTextStart.load(std::memory_order_acquire) != 0) {
        onLibraryLoaded(TARGET_LIBRARY);
    }
}

void SpeedHook::onLibraryLoaded(const char *name) {
    if (name == nullptr || std::string(name).find("Src") == std::string::npos) {
        return;
    }
    cacheGameLibraryRange();
    bool expected = false;
    if (!chronoHooksInstalled.compare_exchange_strong(expected, true)) {
        return;
    }
    void *handle = xdl_open(TARGET_LIBRARY, XDL_DEFAULT);
    if (handle == nullptr) {
        chronoHooksInstalled.store(false);
        ALOGE("SpeedHook: failed to open %s", TARGET_LIBRARY);
        return;
    }
    static ChronoNow originalSteadyClockNow = nullptr;
    static ChronoNow originalSystemClockNow = nullptr;
    hookChronoSymbol(
            handle,
            STEADY_CLOCK_SYMBOL,
            reinterpret_cast<void *>(hookedSteadyClockNow),
            reinterpret_cast<void **>(&originalSteadyClockNow)
    );
    hookChronoSymbol(
            handle,
            SYSTEM_CLOCK_SYMBOL,
            reinterpret_cast<void *>(hookedSystemClockNow),
            reinterpret_cast<void **>(&originalSystemClockNow)
    );
}

void SpeedHook::setSpeed(float speed) {
    if (!std::isfinite(speed)) speed = 1.0f;
    double nextSpeed = std::max(0.05, std::min(10.0, static_cast<double>(speed)));
    std::lock_guard<std::mutex> lock(speedMutex);
    cacheGameLibraryRange();
    if (nextSpeed != 1.0 &&
        (originalClockGettime == nullptr || originalGettimeofday == nullptr)) {
        init(nullptr);
    }
    if (currentGameSpeed.load() == nextSpeed) return;

    // Each clock has its own origin (BOOTTIME and MONOTONIC_RAW need not
    // equal MONOTONIC). Readers retry across the short anchor update, including
    // the real-clock samples, so no reader pairs a new rate with an old sample.
    const clockid_t clocks[DOMAIN_COUNT] = {
            CLOCK_MONOTONIC, CLOCK_MONOTONIC_RAW, CLOCK_BOOTTIME, CLOCK_REALTIME
    };
    int64_t raw[DOMAIN_COUNT]{};
    int64_t value[DOMAIN_COUNT]{};
    // Sequentially consistent atomics keep each reader on one complete version.
    clockVersion.fetch_add(1);
    for (int i = 0; i < DOMAIN_COUNT; ++i) {
        if (!currentRawNanoseconds(clocks[i], raw[i])) {
            clockVersion.fetch_add(1);
            ALOGE("SpeedHook: failed to sample clock %d", clocks[i]);
            return;
        }
        value[i] = scaleValue(raw[i], loadClock(static_cast<ClockDomain>(i)));
    }
    for (int i = 0; i < DOMAIN_COUNT; ++i) {
        anchors[i].raw.store(raw[i]);
        anchors[i].value.store(value[i]);
    }
    currentGameSpeed.store(nextSpeed);
    clockVersion.fetch_add(1);
}
