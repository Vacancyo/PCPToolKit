



#include "SandboxNativeCore.h"
#include "Log.h"
#include "IO.h"
#include <jni.h>
#include <jnihook/JNIHook.h>
#include <hook/VMClassLoaderHook.h>
#include <hook/UnixFileSystemHook.h>
#include <hook/FileSystemHook.h>
#include <hook/BinderHook.h>
#include <hook/DexFileHook.h>
#include <hook/RuntimeHook.h>
#include <hook/SpeedHook.h>
#include "utils/HexDump.h"
#include "utils/VirtualSpoof.h"
#include "hidden_api.h"

struct {
    JavaVM *vm;
    jclass nativeCoreClass;
    jmethodID getCallingUidId;
    jmethodID redirectPathString;
    jmethodID redirectPathFile;
    jmethodID loadEmptyDex;
    jmethodID loadEmptyDexL;
    int apiLevel;
} vmEnv;


JNIEnv *getEnv() {
    JNIEnv *env;
    vmEnv.vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    return env;
}

JNIEnv *ensureEnvCreated() {
    JNIEnv *env = getEnv();
    if (env == NULL) {
        vmEnv.vm->AttachCurrentThread(&env, NULL);
    }
    return env;
}

int SandboxNativeCore::getCallingUid(JNIEnv *env, int orig) {
    env = ensureEnvCreated();
    return env->CallStaticIntMethod(vmEnv.nativeCoreClass, vmEnv.getCallingUidId, orig);
}

jstring SandboxNativeCore::redirectPathString(JNIEnv *env, jstring path) {
    env = ensureEnvCreated();
    return (jstring) env->CallStaticObjectMethod(vmEnv.nativeCoreClass, vmEnv.redirectPathString, path);
}

jobject SandboxNativeCore::redirectPathFile(JNIEnv *env, jobject path) {
    env = ensureEnvCreated();
    return env->CallStaticObjectMethod(vmEnv.nativeCoreClass, vmEnv.redirectPathFile, path);
}

jlongArray SandboxNativeCore::loadEmptyDex(JNIEnv *env) {
    env = ensureEnvCreated();
    return (jlongArray) env->CallStaticObjectMethod(vmEnv.nativeCoreClass, vmEnv.loadEmptyDex);
}

int SandboxNativeCore::getApiLevel() {
    return vmEnv.apiLevel;
}

JavaVM *SandboxNativeCore::getJavaVM() {
    return vmEnv.vm;
}

void nativeHook(JNIEnv *env) {
    BaseHook::init(env);
    UnixFileSystemHook::init(env);
    FileSystemHook::init();
    VMClassLoaderHook::init(env);

    BinderHook::init(env);
    DexFileHook::init(env);
}

void hideXposed(JNIEnv *env, jclass clazz) {
    ALOGD("set hideXposed");
    VMClassLoaderHook::hideXposed();
}

void init(JNIEnv *env, jobject clazz, jint apiLevel) {
    ALOGD("NativeCore init.");
    vmEnv.apiLevel = apiLevel;
    vmEnv.nativeCoreClass = (jclass) env->NewGlobalRef(env->FindClass(VMCORE_CLASS));
    vmEnv.getCallingUidId = env->GetStaticMethodID(vmEnv.nativeCoreClass, "getCallingUid", "(I)I");
    vmEnv.redirectPathString = env->GetStaticMethodID(vmEnv.nativeCoreClass, "redirectPath",
                                                      "(Ljava/lang/String;)Ljava/lang/String;");
    vmEnv.redirectPathFile = env->GetStaticMethodID(vmEnv.nativeCoreClass, "redirectPath",
                                                    "(Ljava/io/File;)Ljava/io/File;");
    vmEnv.loadEmptyDex = env->GetStaticMethodID(vmEnv.nativeCoreClass, "loadEmptyDex",
                                                "()[J");

    JNIHook::initJniHook(env, apiLevel);
}

void addIORule(JNIEnv *env, jclass clazz, jstring targetPath,
               jstring relocatePath) {
    ALOGD("set addIORule");
    IO::addRule(env->GetStringUTFChars(targetPath, JNI_FALSE),
                env->GetStringUTFChars(relocatePath, JNI_FALSE));
}

void enableIO(JNIEnv *env, jclass clazz) {
    ALOGD("set enableIO");
    IO::init(env);
    nativeHook(env);
}

bool disableHiddenApi(JNIEnv *env, jclass clazz) {
    ALOGD("set disableHiddenApi");
    if(!disable_hidden_api(env)){
        ALOGD("set disableHiddenApi Fail!!!");
        return false;
    }
    return true;
}

bool disableResourceLoading(JNIEnv *env, jclass clazz) {
    ALOGD("set disableResourceLoading");
    if(!disable_resource_loading()){
        ALOGD("set disableResourceLoading Fail!!!");
        return false;
    }
    return true;
}

void setDeviceSpoof(JNIEnv *env, jclass clazz,
                    jstring manufacturer,
                    jstring brand,
                    jstring model,
                    jstring device,
                    jstring product,
                    jstring fingerprint,
                    jstring serial) {
    const char *cManufacturer = manufacturer ? env->GetStringUTFChars(manufacturer, JNI_FALSE) : nullptr;
    const char *cBrand = brand ? env->GetStringUTFChars(brand, JNI_FALSE) : nullptr;
    const char *cModel = model ? env->GetStringUTFChars(model, JNI_FALSE) : nullptr;
    const char *cDevice = device ? env->GetStringUTFChars(device, JNI_FALSE) : nullptr;
    const char *cProduct = product ? env->GetStringUTFChars(product, JNI_FALSE) : nullptr;
    const char *cFingerprint = fingerprint ? env->GetStringUTFChars(fingerprint, JNI_FALSE) : nullptr;
    const char *cSerial = serial ? env->GetStringUTFChars(serial, JNI_FALSE) : nullptr;

    setDeviceSpoofValues(cManufacturer, cBrand, cModel, cDevice, cProduct, cFingerprint, cSerial);

    if (manufacturer) env->ReleaseStringUTFChars(manufacturer, cManufacturer);
    if (brand) env->ReleaseStringUTFChars(brand, cBrand);
    if (model) env->ReleaseStringUTFChars(model, cModel);
    if (device) env->ReleaseStringUTFChars(device, cDevice);
    if (product) env->ReleaseStringUTFChars(product, cProduct);
    if (fingerprint) env->ReleaseStringUTFChars(fingerprint, cFingerprint);
    if (serial) env->ReleaseStringUTFChars(serial, cSerial);
}

void setGameSpeed(JNIEnv *env, jclass clazz, jfloat speed) {
    SpeedHook::setSpeed(speed);
}

static JNINativeMethod registeredNativeMethods[] = {
        {"disableHiddenApi", "()Z",                               (void *) disableHiddenApi},
        {"disableResourceLoading", "()Z",                         (void *) disableResourceLoading},
        {"hideXposed", "()V",                                     (void *) hideXposed},
        {"addIORule",  "(Ljava/lang/String;Ljava/lang/String;)V", (void *) addIORule},
        {"enableIO",   "()V",                                     (void *) enableIO},
        {"init",       "(I)V",                                    (void *) init},
        {"setGameSpeed", "(F)V",                                  (void *) setGameSpeed},
        {"setDeviceSpoof", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", (void *) setDeviceSpoof},
};

int registerNativeMethods(JNIEnv *env, const char *className,
                          JNINativeMethod *nativeMethods, int numMethods) {
    jclass clazz;
    clazz = env->FindClass(className);
    if (clazz == nullptr) {
        return JNI_FALSE;
    }
    if (env->RegisterNatives(clazz, nativeMethods, numMethods) < 0) {
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

int registerNatives(JNIEnv *env) {
    if (!registerNativeMethods(env, VMCORE_CLASS, registeredNativeMethods,
                               sizeof(registeredNativeMethods) / sizeof(registeredNativeMethods[0])))
        return JNI_FALSE;
    return JNI_TRUE;
}

void registerMethod(JNIEnv *jenv) {
    registerNatives(jenv);
}

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    JNIEnv *env;
    vmEnv.vm = vm;
    if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_EVERSION;
    }
    registerMethod(env);
    return JNI_VERSION_1_6;
}
