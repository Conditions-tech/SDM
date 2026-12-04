# Whisper on the phone (M18d, ADR-0027): whisper.cpp (MIT) built from its v1.9.6 release,
# fetched by exact URL and SHA-256 (never vendored, never a moving branch), plus SDM's own
# small JNI bridge, sdm_whisper.cpp.
cmake_minimum_required(VERSION 3.22)
project(sdm_whisper LANGUAGES C CXX)

# Always optimised, also in debug builds: unoptimised whisper.cpp took 222 s for an 11 s clip.
string(REPLACE "-O0" "" CMAKE_C_FLAGS_DEBUG "${CMAKE_C_FLAGS_DEBUG}")
string(REPLACE "-O0" "" CMAKE_CXX_FLAGS_DEBUG "${CMAKE_CXX_FLAGS_DEBUG}")
add_compile_options(-O3 -DNDEBUG)

include(FetchContent)
FetchContent_Declare(
    whisper
    URL https://github.com/ggml-org/whisper.cpp/archive/refs/tags/v1.9.6.tar.gz
    URL_HASH SHA256=7ab15dc88022d2425ad94dcffd8abbf1b6d7018089b4e48d6b40780738e0b445
    DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(whisper)

# arm64 phones from the last ~7 years have dot-product and half-float instructions; the speed
# test (docs/research/whisper-speed-m18d.md) used them. Older arm64 chips fall back to base
# ARMv8 code paths chosen at run time by ggml's CPU feature checks.
if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_compile_options(ggml-cpu PRIVATE -march=armv8.2-a+dotprod+fp16)
endif()

add_library(sdm_whisper SHARED sdm_whisper.cpp)
target_link_libraries(sdm_whisper PRIVATE whisper log)
target_link_options(sdm_whisper PRIVATE "-Wl,-z,max-page-size=16384")
