#include <stdint.h>
#include <sys/types.h>
#include <string.h>
#include "zygisk.hpp"
#include "bluetooth.inc"

namespace {
void start(JNIEnv *env) {
    jclass loader = env->FindClass("dalvik/system/InMemoryDexClassLoader");
    if (!loader) return;
    jmethodID ctor = env->GetMethodID(loader, "<init>", "(Ljava/nio/ByteBuffer;Ljava/lang/ClassLoader;)V");
    if (!ctor) return;
    auto buffer = env->NewDirectByteBuffer(const_cast<unsigned char *>(dex), sizeof(dex));
    if (!buffer) return;
    auto instance = env->NewObject(loader, ctor, buffer, nullptr);
    if (!instance) return;
    jmethodID load = env->GetMethodID(loader, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    if (!load) return;
    auto name = env->NewStringUTF("io.github.chenmwawa.vivoauxiliary.BluetoothEntry");
    auto entry = static_cast<jclass>(env->CallObjectMethod(instance, load, name));
    if (!entry) return;
    jmethodID init = env->GetStaticMethodID(entry, "start", "()V");
    if (init) env->CallStaticVoidMethod(entry, init);
}

class Auxiliary : public zygisk::ModuleBase {
    zygisk::Api *api;
    JNIEnv *env;
    bool bluetooth = false;
public:
    void onLoad(zygisk::Api *a, JNIEnv *e) override { api = a; env = e; }
    void preAppSpecialize(zygisk::AppSpecializeArgs *args) override {
        if (args->uid == 1002 && args->nice_name) {
            const char *name = env->GetStringUTFChars(args->nice_name, nullptr);
            if (name) {
                bluetooth = strcmp(name, "com.android.bluetooth") == 0;
                env->ReleaseStringUTFChars(args->nice_name, name);
            }
        }
        if (!bluetooth) api->setOption(zygisk::DLCLOSE_MODULE_LIBRARY);
    }
    void postAppSpecialize(const zygisk::AppSpecializeArgs *) override {
        if (!bluetooth) return;
        start(env);
        if (env->ExceptionCheck()) {
            env->ExceptionDescribe();
            env->ExceptionClear();
        }
    }
    void preServerSpecialize(zygisk::ServerSpecializeArgs *) override {
        api->setOption(zygisk::DLCLOSE_MODULE_LIBRARY);
    }
};
}
REGISTER_ZYGISK_MODULE(Auxiliary)
