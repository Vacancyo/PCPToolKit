#include <sys/system_properties.h>
#include <cstring>
#include <mutex>
#include <string>
#include "./xdl.h"
#include <android/log.h>
#include <dlfcn.h>
#include "Dobby/dobby.h"
#include "VirtualSpoof.h"


#define LOG_TAG "VirtualSpoof"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

static int (*originalSystemPropertyGet)(const char *name, char *value) = nullptr;
static std::mutex spoofMutex;
static std::string spoofedManufacturer = "Google";
static std::string spoofedBrand = "google";
static std::string spoofedModel = "Pixel 6";
static std::string spoofedDevice = "oriole";
static std::string spoofedProduct = "oriole";
static std::string spoofedFingerprint = "google/oriole/oriole:12/SP1A.210812.015/7679548:user/release-keys";
static std::string spoofedSerial = "1A2B3C4D5E6F";

static int copySpoofedValue(const std::string &source, char *value) {
    strcpy(value, source.c_str());
    return static_cast<int>(source.size());
}

void setDeviceSpoofValues(
        const char *manufacturer,
        const char *brand,
        const char *model,
        const char *device,
        const char *product,
        const char *fingerprint,
        const char *serial) {
    std::lock_guard<std::mutex> lock(spoofMutex);
    if (manufacturer != nullptr) spoofedManufacturer = manufacturer;
    if (brand != nullptr) spoofedBrand = brand;
    if (model != nullptr) spoofedModel = model;
    if (device != nullptr) spoofedDevice = device;
    if (product != nullptr) spoofedProduct = product;
    if (fingerprint != nullptr) spoofedFingerprint = fingerprint;
    if (serial != nullptr) spoofedSerial = serial;
    LOGD("[spoof] Updated profile: %s %s", spoofedManufacturer.c_str(), spoofedModel.c_str());
}


int hookedSystemPropertyGet(const char *name, char *value) {
    std::lock_guard<std::mutex> lock(spoofMutex);
    if (strcmp(name, "ro.product.model") == 0) {
        return copySpoofedValue(spoofedModel, value);
    }
    if (strcmp(name, "ro.product.brand") == 0) {
        return copySpoofedValue(spoofedBrand, value);
    }
    if (strcmp(name, "ro.product.manufacturer") == 0) {
        return copySpoofedValue(spoofedManufacturer, value);
    }
    if (strcmp(name, "ro.product.device") == 0) {
        return copySpoofedValue(spoofedDevice, value);
    }
    if (strcmp(name, "ro.product.name") == 0) {
        return copySpoofedValue(spoofedProduct, value);
    }
    if (strcmp(name, "ro.build.fingerprint") == 0) {
        return copySpoofedValue(spoofedFingerprint, value);
    }
    if (strcmp(name, "ro.serialno") == 0) {
        return copySpoofedValue(spoofedSerial, value);
    }
    if (originalSystemPropertyGet) {
        return originalSystemPropertyGet(name, value);
    }
    value[0] = '\0';
    return 0;
}

void installPropertyGetHook() {
    void* handle = xdl_open("libc.so", XDL_DEFAULT);
    void* target = xdl_dsym(handle, "__system_property_get", nullptr);
    if (target) {
        if (DobbyHook(target, (void*)hookedSystemPropertyGet, (void**)&originalSystemPropertyGet) == 0) {
            LOGD("Spoof installed successfully");
        } else {
            LOGD("Spoof hook failed");
        }
        xdl_close(handle);
    } else{
        xdl_close(handle);
    }

}


__attribute__((constructor)) void initVirtualSpoof()
{
    installPropertyGetHook();
    LOGD("VirtualSpoof: __system_property_get hook loaded");
}
