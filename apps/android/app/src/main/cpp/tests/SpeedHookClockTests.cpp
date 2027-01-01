// Host-only regression test; compile with the stub headers described in docs/STAGE9_HANDOFF.md.
// This translation unit is not linked into the Android application.
#include "hook/SpeedHook.cpp"
#include <cassert>
#include <iostream>
#include <thread>
#include <vector>

extern "C" void *xdl_open(const char *, int) { return nullptr; }
extern "C" void *xdl_sym(void *, const char *, size_t *) { return nullptr; }
extern "C" int xdl_info(void *, int, void *) { return -1; }
extern "C" int DobbyHook(void *, void *, void **) { return -1; }

static std::atomic<int64_t> fakeTime{1800000000000000000LL};
int fakeClock(clockid_t id, timespec *ts) {
    int64_t t = fakeTime.load();
    if (id == CLOCK_MONOTONIC) t -= 1799990000000000000LL;
    if (id == CLOCK_MONOTONIC_RAW) t -= 1799989000000000000LL;
    if (id == CLOCK_BOOTTIME) t -= 1799988000000000000LL;
    ts->tv_sec=t/1000000000LL; ts->tv_nsec=t%1000000000LL;
    return 0;
}
int fakeTod(timeval *tv, struct timezone *) {
    int64_t t=fakeTime.load(); tv->tv_sec=t/1000000000LL; tv->tv_usec=(t%1000000000LL)/1000;
    return 0;
}
int main() {
    originalClockGettime=fakeClock; originalGettimeofday=fakeTod;
    const clockid_t ids[] = {CLOCK_MONOTONIC,CLOCK_MONOTONIC_RAW,CLOCK_BOOTTIME,CLOCK_REALTIME};
    const float speeds[]={1,5,10,0.05f,1,2,0.5f,1};
    for(float speed:speeds) {
        int64_t before[4];
        for(int i=0;i<4;i++) before[i]=scaledNow(ids[i],static_cast<ClockDomain>(i));
        SpeedHook::setSpeed(speed);
        for(int i=0;i<4;i++) assert(scaledNow(ids[i],static_cast<ClockDomain>(i))==before[i]);
        fakeTime.fetch_add(1000000000LL);
        for(int i=0;i<4;i++) {
            auto diff=scaledNow(ids[i],static_cast<ClockDomain>(i))-before[i];
            assert(std::llabs(diff-static_cast<int64_t>(static_cast<double>(speed)*1000000000LL))<=2);
        }
    }
    // Force caller-filter acceptance for this host-only test.
    gameTextStart.store(1); gameTextEnd.store(UINTPTR_MAX);
    SpeedHook::setSpeed(10);
    timespec ts{}; timeval tv{};
    assert(hookedClockGettime(CLOCK_REALTIME, &ts)==0);
    assert(hookedGettimeofday(&tv, nullptr)==0);
    const int64_t ns = static_cast<int64_t>(ts.tv_sec)*1000000000LL+ts.tv_nsec;
    assert(ns == scaledNow(CLOCK_REALTIME, REALTIME));
    assert(static_cast<int64_t>(tv.tv_sec)*1000000000LL+tv.tv_usec*1000LL == ns/1000*1000);
    gameTextStart.store(0); gameTextEnd.store(0);
    assert(hookedClockGettime(CLOCK_REALTIME, &ts)==0);
    assert(static_cast<int64_t>(ts.tv_sec)*1000000000LL+ts.tv_nsec == fakeTime.load());
    SpeedHook::setSpeed(1);
    const auto version=clockVersion.load();
    SpeedHook::setSpeed(1);
    assert(version==clockVersion.load());
    assert(scaleValue(INT64_MAX, {10,0,0})==INT64_MAX);
    assert(scaleValue(0, {1,100,0})==0);
    std::atomic<bool> done{false};
    std::atomic<int> backwards{0};
    std::vector<std::thread> readers;
    for(int i=0;i<4;i++) readers.emplace_back([&,i]{
        int64_t previous=scaledNow(ids[i],static_cast<ClockDomain>(i));
        while(!done.load()){
            auto next=scaledNow(ids[i],static_cast<ClockDomain>(i));
            if(next<previous) backwards++;
            previous=next;
        }
    });
    for(int i=0;i<15000;i++) {
        fakeTime.fetch_add(1000000);
        SpeedHook::setSpeed(speeds[i%8]);
    }
    done.store(true); for(auto &r:readers)r.join();
    assert(backwards==0);
    std::cout<<"PASS: 4 domains, 8 rates, continuity, epoch overflow, duplicate rate, 15000 updates / 4 concurrent readers\n";
}
