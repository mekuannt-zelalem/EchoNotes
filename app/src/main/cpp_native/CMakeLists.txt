cmake_minimum_required(VERSION 3.22.1)
project("echonotes_whisper")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_C_STANDARD 11)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Debug builds must still optimize ggml/whisper: the default debug -O0 makes inference
# unusably slow on ARM devices (C sources do not receive the cppFlags -O3 below).
set(CMAKE_C_FLAGS_DEBUG "${CMAKE_C_FLAGS_DEBUG} -O3")
set(CMAKE_CXX_FLAGS_DEBUG "${CMAKE_CXX_FLAGS_DEBUG} -O3")

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(WHISPER_CCACHE OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_ACCELERATE OFF CACHE BOOL "" FORCE)
set(GGML_METAL OFF CACHE BOOL "" FORCE)
set(GGML_CUDA OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)

add_subdirectory(
    "${CMAKE_CURRENT_LIST_DIR}/../cpp/whisper"
    "${CMAKE_CURRENT_BINARY_DIR}/whisper"
)

add_library(echonotes_whisper SHARED native-lib.cpp)

find_library(log-lib log)

target_link_libraries(
    echonotes_whisper
    PRIVATE
    whisper
    ${log-lib}
    android
)

# Addis Scribe Streaming JNI bridge: resolves the official nemo-speech-asr 0.2.0
# C API at runtime (loaded in-process via System.loadLibrary in AddisScribeEngine).
add_library(echonotes_addis SHARED addis_scribe_jni.cpp)
target_link_libraries(
    echonotes_addis
    PRIVATE
    ${log-lib}
    dl
)
