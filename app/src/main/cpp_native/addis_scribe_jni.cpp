// JNI bridge for the official Addis Scribe Streaming (nemo-speech-asr 0.2.0)
// arm64-v8a GGUF runtime. Loads the official shared libraries in-process so no
// helper executable is spawned from the app sandbox.
#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <string>

#define LOG_TAG "AddisScribeJni"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct IntOpt {
  size_t size;
  int32_t value;
  int32_t pad;
};

struct PathOpt {
  size_t size;
  const char* path;
};

struct FloatOpt {
  size_t size;
  uint64_t blob;
  float scale;
  int32_t rc;
};

struct BigOpt {
  size_t size;
  uint8_t rest[72];
};

struct TwoFloatOpt {
  size_t size;
  float a;
  float b;
};

struct AsrConfig {
  size_t size;
  const IntOpt* p1;
  const PathOpt* p2;
  const FloatOpt* p3;
  const BigOpt* p4;
  const void* p5;
  const TwoFloatOpt* p6;
  const void* p7;
};

struct RecOpts {
  uint8_t raw[72];
};

using CreateFn = int (*)(const AsrConfig*, void**);
using DestroyFn = void (*)(void*);
using LastErrorFn = const char* (*)();
using OptsDefaultFn = void (*)(RecOpts*);
using StreamingRecognizeFn = int (*)(void*, const RecOpts*, void**);
using StreamPushFn = int (*)(void*, const float*, size_t, int);
using StreamForceEndpointFn = int (*)(void*);
using StreamFinishFn = int (*)(void*);
using StreamNextFn = int (*)(void*, void**);
using StreamCloseFn = int (*)(void*);
using ResultIsFinalFn = int (*)(void*);
using ResultTranscriptFn = const char* (*)(void*);
using ResultDestroyFn = int (*)(void*);
using VersionFn = const char* (*)();

CreateFn g_create = nullptr;
DestroyFn g_destroy = nullptr;
LastErrorFn g_last_error = nullptr;
OptsDefaultFn g_opts_default = nullptr;
StreamingRecognizeFn g_streaming_recognize = nullptr;
StreamPushFn g_stream_push = nullptr;
StreamForceEndpointFn g_force_endpoint = nullptr;
StreamFinishFn g_stream_finish = nullptr;
StreamNextFn g_stream_next = nullptr;
StreamCloseFn g_stream_close = nullptr;
ResultIsFinalFn g_result_is_final = nullptr;
ResultTranscriptFn g_result_transcript = nullptr;
ResultDestroyFn g_result_destroy = nullptr;
VersionFn g_version = nullptr;

std::string g_last_message;

void* g_apiLib = nullptr;

template <typename T>
bool bind(T& out, const char* name) {
  void* sym = g_apiLib ? dlsym(g_apiLib, name) : dlsym(RTLD_DEFAULT, name);
  if (!sym) {
    g_last_message = std::string("Missing symbol: ") + name;
    LOGE("%s", g_last_message.c_str());
    return false;
  }
  out = reinterpret_cast<T>(sym);
  return true;
}

bool ensureApi() {
  if (g_create != nullptr) return true;
  if (dlsym(RTLD_DEFAULT, "nemo_speech_asr_create") == nullptr) {
    // Promote the already-loaded official C API library into the global symbol scope.
    g_apiLib = dlopen("libnemo_speech_asr_c.so", RTLD_NOW | RTLD_GLOBAL);
    if (g_apiLib == nullptr) {
      g_last_message = std::string("Could not resolve libnemo_speech_asr_c.so: ") + dlerror();
      LOGE("%s", g_last_message.c_str());
      return false;
    }
  }
  return bind(g_create, "nemo_speech_asr_create") &&
      bind(g_destroy, "nemo_speech_asr_destroy") &&
      bind(g_last_error, "nemo_speech_asr_last_error") &&
      bind(g_opts_default, "nemo_speech_asr_recognition_options_default") &&
      bind(g_streaming_recognize, "nemo_speech_asr_streaming_recognize") &&
      bind(g_stream_push, "nemo_speech_asr_stream_push_f32") &&
      bind(g_force_endpoint, "nemo_speech_asr_stream_force_endpoint") &&
      bind(g_stream_finish, "nemo_speech_asr_stream_finish") &&
      bind(g_stream_next, "nemo_speech_asr_stream_next") &&
      bind(g_stream_close, "nemo_speech_asr_stream_close") &&
      bind(g_result_is_final, "nemo_speech_asr_result_is_final") &&
      bind(g_result_transcript, "nemo_speech_asr_result_transcript") &&
      bind(g_result_destroy, "nemo_speech_asr_result_destroy") &&
      bind(g_version, "nemo_speech_asr_version");
}

const char* currentError() {
  if (g_last_error != nullptr) {
    const char* err = g_last_error();
    if (err != nullptr && err[0] != '\0') return err;
  }
  return g_last_message.empty() ? "unknown Addis Scribe error" : g_last_message.c_str();
}

jstring jstr(JNIEnv* env, const char* value) {
  return env->NewStringUTF(value ? value : "");
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeRuntimeInfo(JNIEnv* env, jclass) {
  if (!ensureApi()) return jstr(env, currentError());
  const char* version = g_version ? g_version() : "0.2.0";
  return jstr(env, version);
}

JNIEXPORT jlong JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeCreate(
    JNIEnv* env, jclass, jstring jModelPath, jint threads) {
  if (!ensureApi()) return 0;
  const char* modelPath = env->GetStringUTFChars(jModelPath, nullptr);
  if (modelPath == nullptr) return 0;
  std::string path(modelPath);
  env->ReleaseStringUTFChars(jModelPath, modelPath);

  g_last_message.clear();
  setenv("NEMO_SPEECH_ASR_THREADS", std::to_string(threads > 0 ? threads : 4).c_str(), 1);

  // Config layout mirrors the official nemo-speech-asr 0.2.0 mobile runner.
  IntOpt threadsOpt{sizeof(IntOpt), -1, 0};  // -1 -> read NEMO_SPEECH_ASR_THREADS
  PathOpt modelOpt{24, path.c_str()};
  FloatOpt featuresOpt{24, 0x0000000100010101ULL, 1.92f, 1};
  BigOpt bigOpt;
  memset(&bigOpt, 0, sizeof(bigOpt));
  bigOpt.size = 80;
  TwoFloatOpt twoFloatOpt{sizeof(TwoFloatOpt), 0.16f, 1.92f};

  AsrConfig cfg;
  memset(&cfg, 0, sizeof(cfg));
  cfg.size = sizeof(cfg);
  cfg.p1 = &threadsOpt;
  cfg.p2 = &modelOpt;
  cfg.p3 = &featuresOpt;
  cfg.p4 = &bigOpt;
  cfg.p6 = &twoFloatOpt;

  void* asr = nullptr;
  int rc = g_create(&cfg, &asr);
  if (rc != 0 || asr == nullptr) {
    g_last_message = currentError();
    LOGE("nemo_speech_asr_create failed rc=%d: %s", rc, g_last_message.c_str());
    return 0;
  }
  return reinterpret_cast<jlong>(asr);
}

JNIEXPORT void JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeDestroy(JNIEnv*, jclass, jlong handle) {
  if (handle != 0 && g_destroy != nullptr) {
    g_destroy(reinterpret_cast<void*>(handle));
  }
}

JNIEXPORT jlong JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeOpenStream(
    JNIEnv* env, jclass, jlong handle, jstring jLanguage) {
  if (handle == 0 || !ensureApi()) return 0;
  const char* lang = env->GetStringUTFChars(jLanguage, nullptr);
  if (lang == nullptr) return 0;
  std::string language(lang);
  env->ReleaseStringUTFChars(jLanguage, lang);

  RecOpts opts;
  memset(&opts, 0, sizeof(opts));
  g_opts_default(&opts);
  const char* langPtr = language.empty() ? "am-ET" : language.c_str();
  memcpy(opts.raw + 0x10, &langPtr, sizeof(langPtr));

  void* stream = nullptr;
  int rc = g_streaming_recognize(reinterpret_cast<void*>(handle), &opts, &stream);
  if (rc != 0 || stream == nullptr) {
    g_last_message = currentError();
    LOGE("nemo_speech_asr_streaming_recognize failed rc=%d: %s", rc, g_last_message.c_str());
    return 0;
  }
  return reinterpret_cast<jlong>(stream);
}

JNIEXPORT jint JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativePush(
    JNIEnv* env, jclass, jlong streamHandle, jfloatArray jSamples, jint count, jint isFinal) {
  if (streamHandle == 0 || !ensureApi()) return -1;
  if (jSamples == nullptr || count <= 0) return 0;
  jsize length = env->GetArrayLength(jSamples);
  if (count > length) return -1;
  jfloat* data = env->GetFloatArrayElements(jSamples, nullptr);
  if (data == nullptr) return -1;
  int rc = g_stream_push(reinterpret_cast<void*>(streamHandle), data,
                         static_cast<size_t>(count), isFinal ? 1 : 0);
  env->ReleaseFloatArrayElements(jSamples, data, JNI_ABORT);
  if (rc != 0) g_last_message = currentError();
  return rc;
}

JNIEXPORT jint JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeForceEndpoint(
    JNIEnv*, jclass, jlong streamHandle) {
  if (streamHandle == 0 || !ensureApi()) return -1;
  int rc = g_force_endpoint(reinterpret_cast<void*>(streamHandle));
  if (rc != 0) g_last_message = currentError();
  return rc;
}

JNIEXPORT jint JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeFinish(
    JNIEnv*, jclass, jlong streamHandle) {
  if (streamHandle == 0 || !ensureApi()) return -1;
  int rc = g_stream_finish(reinterpret_cast<void*>(streamHandle));
  if (rc != 0) g_last_message = currentError();
  return rc;
}

JNIEXPORT jobjectArray JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeNext(
    JNIEnv* env, jclass, jlong streamHandle) {
  if (streamHandle == 0 || !ensureApi()) return nullptr;
  void* result = nullptr;
  int rc = g_stream_next(reinterpret_cast<void*>(streamHandle), &result);
  if (rc != 0) {
    g_last_message = currentError();
    return nullptr;
  }
  if (result == nullptr) return nullptr;

  const char* text = g_result_transcript ? g_result_transcript(result) : nullptr;
  bool isFinal = g_result_is_final ? (g_result_is_final(result) != 0) : false;
  jstring jText = jstr(env, text);
  jstring jFinal = jstr(env, isFinal ? "1" : "0");
  jclass stringClass = env->FindClass("java/lang/String");
  jobjectArray arr = env->NewObjectArray(2, stringClass, nullptr);
  env->SetObjectArrayElement(arr, 0, jText);
  env->SetObjectArrayElement(arr, 1, jFinal);
  env->DeleteLocalRef(jText);
  env->DeleteLocalRef(jFinal);
  env->DeleteLocalRef(stringClass);
  if (g_result_destroy) g_result_destroy(result);
  return arr;
}

JNIEXPORT void JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeCloseStream(
    JNIEnv*, jclass, jlong streamHandle) {
  if (streamHandle != 0 && g_stream_close != nullptr) {
    g_stream_close(reinterpret_cast<void*>(streamHandle));
  }
}

JNIEXPORT jstring JNICALL
Java_com_example_data_speech_addis_AddisScribeEngine_nativeLastError(JNIEnv* env, jclass) {
  return jstr(env, currentError());
}

}  // extern "C"
