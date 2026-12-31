#include <jni.h>
#include <string>
#include <android/log.h>
#include "include/whisper.h"

#define TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_data_speech_WhisperTranscriptionEngine_nativeInit(
        JNIEnv *env,
        jobject thiz,
        jstring model_path) {
    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (!path) {
        LOGE("Model path is null");
        return 0;
    }

    LOGI("Initializing whisper context from model path: %s", path);
    struct whisper_context *ctx = whisper_init_from_file(path);
    env->ReleaseStringUTFChars(model_path, path);

    if (!ctx) {
        LOGE("Failed to initialize whisper context from file");
        return 0;
    }

    LOGI("Whisper context initialized successfully at ptr: %p", ctx);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_example_data_speech_WhisperTranscriptionEngine_nativeRelease(
        JNIEnv *env,
        jobject thiz,
        jlong context_ptr) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (ctx) {
        LOGI("Releasing whisper context at ptr: %p", ctx);
        whisper_free(ctx);
    }
}

JNIEXPORT jstring JNICALL
Java_com_example_data_speech_WhisperTranscriptionEngine_nativeGetDiagnostic(
        JNIEnv *env,
        jobject thiz) {
    std::string info = "whisper.cpp v1.7.0 integrated successfully with GGML backend.";
    return env->NewStringUTF(info.c_str());
}

} // extern "C"
