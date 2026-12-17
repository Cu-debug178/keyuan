#include "mln/style/layers/custom_layer_host.hpp"

#include <android/log.h>
#include <jni.h>
#include <cmath>

namespace {

// The headers alongside this file come from MapLibre Native android-v13.8.0.
// Update them with the Android dependency because CustomLayer takes a C++ host.
class KaiyuanLayer final : public mln::style::CustomLayerHost {
public:
    KaiyuanLayer(JNIEnv* env, jobject renderer) {
        env->GetJavaVM(&vm);
        target = env->NewGlobalRef(renderer);
        auto type = env->GetObjectClass(renderer);
        draw = env->GetMethodID(type, "draw", "([FD)V");
        release = env->GetMethodID(type, "release", "(Z)V");
        env->DeleteLocalRef(type);
        auto localMatrix = env->NewFloatArray(16);
        matrix = static_cast<jfloatArray>(env->NewGlobalRef(localMatrix));
        env->DeleteLocalRef(localMatrix);
    }

    ~KaiyuanLayer() override {
        withEnv([&](JNIEnv* env) {
            env->DeleteGlobalRef(matrix);
            env->DeleteGlobalRef(target);
        });
    }

    bool valid() const { return target && draw && release && matrix; }

    void initialize(const mln::style::CustomLayerInitParameters&) override {}
    void deinitialize() override { reset(true); }
    void contextLost() override { reset(false); }

    void render(const mln::style::CustomLayerRenderParameters& parameters) override {
        // GLB coordinates are east/up/south in meters. MapLibre Native's input
        // is east/south in world pixels, with altitude in meters.
        constexpr double pi = 3.141592653589793;
        constexpr double latitude = 34.6032 * pi / 180;
        constexpr double longitude = 112.4152;
        const double world = 512 * std::exp2(parameters.zoom);
        const double x = world * (longitude + 180) / 360;
        const double y = world * (0.5 - std::asinh(std::tan(latitude)) / (2 * pi));
        const double pixelsPerMeter = world / (2 * pi * 6378137 * std::cos(latitude));
        const auto& projection = parameters.nearClippedProjectionMatrix;

        // Multiply in double precision before uploading the local matrix. The
        // Mercator origin at campus zoom levels is tens of millions of pixels.
        jfloat transformed[16];
        for (int row = 0; row < 4; ++row) {
            transformed[row] = static_cast<float>(projection[row] * pixelsPerMeter);
            transformed[4 + row] = static_cast<float>(projection[8 + row]);
            transformed[8 + row] = static_cast<float>(projection[4 + row] * pixelsPerMeter);
            transformed[12 + row] = static_cast<float>(
                projection[row] * x + projection[4 + row] * y + projection[12 + row]);
        }
        withEnv([&](JNIEnv* env) {
            env->SetFloatArrayRegion(matrix, 0, 16, transformed);
            if (!env->ExceptionCheck()) {
                env->CallVoidMethod(target, draw, matrix, parameters.zoom);
            }
        });
    }

private:
    template <class Task>
    void withEnv(Task task) {
        JNIEnv* env = nullptr;
        const jint status = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
        if (status == JNI_EDETACHED && vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
        if (!env) return;
        task(env);
        if (env->ExceptionCheck()) {
            __android_log_write(ANDROID_LOG_ERROR, "KaiyuanModelLayer", "Renderer callback threw");
            env->ExceptionDescribe();
            env->ExceptionClear();
        }
        if (status == JNI_EDETACHED) vm->DetachCurrentThread();
    }

    void reset(bool contextActive) {
        withEnv([&](JNIEnv* env) {
            env->CallVoidMethod(target, release, static_cast<jboolean>(contextActive));
        });
    }

    JavaVM* vm = nullptr;
    jobject target = nullptr;
    jfloatArray matrix = nullptr;
    jmethodID draw = nullptr;
    jmethodID release = nullptr;
};

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_cn_edu_haust_campusassistant_ui_screen_home_KaiyuanLayerBridge_createHost(
    JNIEnv* env, jobject, jobject renderer) {
    auto* host = new KaiyuanLayer(env, renderer);
    if (host->valid()) return reinterpret_cast<jlong>(host);
    delete host;
    return 0;
}
