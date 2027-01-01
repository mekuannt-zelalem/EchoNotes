#include <jni.h>
#include <algorithm>
#include <atomic>
#include <condition_variable>
#include <fstream>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <utility>
#include <android/log.h>
#include "whisper.h"

#define TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {
struct TranscriptionControl {
    std::atomic<bool> cancelled{false};
    std::atomic<int> progress{0};
};

std::mutex active_transcriptions_mutex;
std::condition_variable active_transcriptions_changed;
std::unordered_map<whisper_context *, std::shared_ptr<TranscriptionControl>> active_transcriptions;
std::unordered_set<whisper_context *> pending_cancellations;

void throw_java_exception(JNIEnv *env, const char *type, const std::string &message) {
    jclass exception_class = env->FindClass(type);
    if (exception_class != nullptr) {
        env->ThrowNew(exception_class, message.c_str());
        env->DeleteLocalRef(exception_class);
    }
}

bool should_abort(void *user_data) {
    auto *control = static_cast<TranscriptionControl *>(user_data);
    return control->cancelled.load(std::memory_order_relaxed);
}

void report_progress(whisper_context *, whisper_state *, int progress, void *user_data) {
    auto *control = static_cast<TranscriptionControl *>(user_data);
    control->progress.store(std::clamp(progress, 0, 100), std::memory_order_relaxed);
}

class ActiveTranscription final {
public:
    ActiveTranscription(whisper_context *context, std::shared_ptr<TranscriptionControl> control)
        : context_(context), control_(std::move(control)) {}

    ~ActiveTranscription() {
        {
            std::lock_guard<std::mutex> lock(active_transcriptions_mutex);
            const auto active = active_transcriptions.find(context_);
            if (active != active_transcriptions.end() && active->second == control_) {
                active_transcriptions.erase(active);
            }
        }
        active_transcriptions_changed.notify_all();
    }

private:
    whisper_context *context_;
    std::shared_ptr<TranscriptionControl> control_;
};
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_data_speech_NativeWhisperTranscriptionEngine_nativeInit(
        JNIEnv *env,
        jobject thiz,
        jstring model_path) {
    if (model_path == nullptr) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "Whisper model path is missing.");
        return 0;
    }

    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (!path) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "Whisper model path could not be read.");
        return 0;
    }

    std::ifstream model_file(path, std::ios::binary | std::ios::ate);
    if (!model_file || model_file.tellg() <= 0) {
        const std::string error = "Whisper model is missing, unreadable, or empty: " + std::string(path);
        env->ReleaseStringUTFChars(model_path, path);
        throw_java_exception(env, "java/lang/IllegalArgumentException", error);
        return 0;
    }

    LOGI("Initializing whisper context from model path: %s", path);
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    params.flash_attn = false;
    struct whisper_context *ctx = whisper_init_from_file_with_params(path, params);
    env->ReleaseStringUTFChars(model_path, path);

    if (!ctx) {
        LOGE("Failed to initialize whisper context from file");
        throw_java_exception(
            env,
            "java/lang/IllegalStateException",
            "whisper.cpp could not load this model. Verify it is a supported GGML Whisper model."
        );
        return 0;
    }

    LOGI("Whisper context initialized successfully at ptr: %p", ctx);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_example_data_speech_NativeWhisperTranscriptionEngine_nativeRelease(
        JNIEnv *env,
        jobject thiz,
        jlong context_ptr) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (ctx) {
        {
            std::unique_lock<std::mutex> lock(active_transcriptions_mutex);
            const auto active = active_transcriptions.find(ctx);
            if (active != active_transcriptions.end()) {
                active->second->cancelled.store(true, std::memory_order_relaxed);
                active_transcriptions_changed.wait(lock, [ctx] {
                    return active_transcriptions.find(ctx) == active_transcriptions.end();
                });
            }
            pending_cancellations.erase(ctx);
        }
        LOGI("Releasing whisper context at ptr: %p", ctx);
        whisper_free(ctx);
    }
}

JNIEXPORT jstring JNICALL
Java_com_example_data_speech_NativeWhisperTranscriptionEngine_nativeTranscribe(
        JNIEnv *env,
        jobject thiz,
        jlong context_ptr,
        jfloatArray samples_array,
        jstring language,
        jint thread_count) {
    auto *ctx = reinterpret_cast<whisper_context *>(context_ptr);
    if (ctx == nullptr || samples_array == nullptr) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "Whisper context or audio samples are missing.");
        return nullptr;
    }

    const jsize sample_count = env->GetArrayLength(samples_array);
    if (sample_count <= 0) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "Whisper audio contains no samples.");
        return nullptr;
    }

    jfloat *samples = env->GetFloatArrayElements(samples_array, nullptr);
    if (samples == nullptr) {
        throw_java_exception(env, "java/lang/OutOfMemoryError", "Could not access decoded audio samples.");
        return nullptr;
    }

    std::string language_code;
    const char *language_chars = nullptr;
    bool detect_language = true;
    if (language != nullptr) {
        language_chars = env->GetStringUTFChars(language, nullptr);
        if (language_chars == nullptr) {
            env->ReleaseFloatArrayElements(samples_array, samples, JNI_ABORT);
            throw_java_exception(env, "java/lang/IllegalArgumentException", "Whisper language could not be read.");
            return nullptr;
        }
        language_code = language_chars;
        detect_language = language_code.empty() || language_code == "auto";
        if (!detect_language && whisper_lang_id(language_code.c_str()) < 0) {
            env->ReleaseStringUTFChars(language, language_chars);
            env->ReleaseFloatArrayElements(samples_array, samples, JNI_ABORT);
            throw_java_exception(
                env,
                "java/lang/IllegalArgumentException",
                "Unsupported Whisper language code: " + language_code
            );
            return nullptr;
        }
    }

    auto control = std::make_shared<TranscriptionControl>();
    {
        std::lock_guard<std::mutex> lock(active_transcriptions_mutex);
        if (active_transcriptions.find(ctx) != active_transcriptions.end()) {
            if (language_chars != nullptr) env->ReleaseStringUTFChars(language, language_chars);
            env->ReleaseFloatArrayElements(samples_array, samples, JNI_ABORT);
            throw_java_exception(env, "java/lang/IllegalStateException", "This Whisper model is already transcribing audio.");
            return nullptr;
        }
        if (pending_cancellations.erase(ctx) > 0) {
            control->cancelled.store(true, std::memory_order_relaxed);
        }
        active_transcriptions.emplace(ctx, control);
    }
    ActiveTranscription active_call(ctx, control);

    if (control->cancelled.load(std::memory_order_relaxed)) {
        if (language_chars != nullptr) env->ReleaseStringUTFChars(language, language_chars);
        env->ReleaseFloatArrayElements(samples_array, samples, JNI_ABORT);
        return nullptr;
    }

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = std::clamp(static_cast<int>(thread_count), 1, 4);
    // In whisper.cpp, `detect_language = true` means "detect only and return immediately".
    // Leaving it false with a null language makes whisper_full auto-detect and then transcribe.
    params.language = detect_language ? nullptr : language_code.c_str();
    params.detect_language = false;
    params.translate = false;
    params.no_context = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.progress_callback = report_progress;
    params.progress_callback_user_data = control.get();
    params.abort_callback = should_abort;
    params.abort_callback_user_data = control.get();
    // Whisper's default temperature ladder can re-run decoding up to six times when a
    // low-resource language or noisy clip produces low-confidence tokens. On a 2-thread
    // Galaxy A12 that turns a 30 s chunk into several minutes, so cap fallback at 0.4
    // (the original attempt plus two temperature retries).
    params.temperature_inc = 0.4f;

    const int result = whisper_full(ctx, params, samples, static_cast<int>(sample_count));
    if (result == 0) {
        LOGI("whisper_full finished: samples=%d language=%s",
             sample_count,
             whisper_lang_str(whisper_full_lang_id(ctx)));
    }
    if (language_chars != nullptr) env->ReleaseStringUTFChars(language, language_chars);
    env->ReleaseFloatArrayElements(samples_array, samples, JNI_ABORT);

    if (control->cancelled.load(std::memory_order_relaxed)) {
        return nullptr;
    }
    if (result != 0) {
        throw_java_exception(env, "java/lang/IllegalStateException", "whisper.cpp failed while transcribing the audio chunk.");
        return nullptr;
    }

    std::string text;
    const int segment_count = whisper_full_n_segments(ctx);
    for (int index = 0; index < segment_count; ++index) {
        const char *segment = whisper_full_get_segment_text(ctx, index);
        if (segment != nullptr) text += segment;
    }
    return env->NewStringUTF(text.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_data_speech_NativeWhisperTranscriptionEngine_nativeRequestCancellation(
        JNIEnv *,
        jobject,
        jlong context_ptr) {
    auto *ctx = reinterpret_cast<whisper_context *>(context_ptr);
    std::lock_guard<std::mutex> lock(active_transcriptions_mutex);
    const auto active = active_transcriptions.find(ctx);
    if (active != active_transcriptions.end()) {
        active->second->cancelled.store(true, std::memory_order_relaxed);
    } else {
        // Covers the race where cancellation arrives before nativeTranscribe registers
        // its active control for this context.
        pending_cancellations.insert(ctx);
    }
}

JNIEXPORT jint JNICALL
Java_com_example_data_speech_NativeWhisperTranscriptionEngine_nativeProgress(
        JNIEnv *,
        jobject,
        jlong context_ptr) {
    auto *ctx = reinterpret_cast<whisper_context *>(context_ptr);
    std::lock_guard<std::mutex> lock(active_transcriptions_mutex);
    const auto active = active_transcriptions.find(ctx);
    return active == active_transcriptions.end()
        ? 0
        : active->second->progress.load(std::memory_order_relaxed);
}

JNIEXPORT jstring JNICALL
Java_com_example_data_speech_WhisperTranscriptionEngine_nativeGetDiagnostic(
        JNIEnv *env,
        jobject thiz) {
    std::string info = "whisper.cpp v1.7.0 CPU inference is available.";
    return env->NewStringUTF(info.c_str());
}

} // extern "C"
