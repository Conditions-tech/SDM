// SDM's bridge to whisper.cpp (M18d, ADR-0027). Kotlin hands over 16 kHz mono audio and gets
// back the spoken text with times. Everything here runs on the caller's (background) thread.
#include <jni.h>
#include <sched.h>
#include <fstream>
#include <string>
#include <thread>
#include <vector>
#include "whisper.h"

namespace {

struct Callbacks {
    JNIEnv *env;
    jobject listener;
    jmethodID onProgress;
    jmethodID isCancelled;
    jmethodID onText;
};

void progress(whisper_context *, whisper_state *, int percent, void *data) {
    auto *cb = static_cast<Callbacks *>(data);
    cb->env->CallVoidMethod(cb->listener, cb->onProgress, percent);
}

bool abort(void *data) {
    auto *cb = static_cast<Callbacks *>(data);
    return cb->env->CallBooleanMethod(cb->listener, cb->isCancelled);
}

// Tabs and line breaks separate the fields of the result, so they never appear inside text.
std::string clean(const char *text) {
    std::string out(text ? text : "");
    for (char &c : out) {
        if (c == '\t' || c == '\n' || c == '\r') c = ' ';
    }
    return out;
}

// Segments from..end as "startMs\tendMs\ttext\n" lines (whisper.cpp counts hundredths of a second).
std::string lines(whisper_context *ctx, int from) {
    std::string out;
    int segments = whisper_full_n_segments(ctx);
    for (int i = from < 0 ? 0 : from; i < segments; ++i) {
        out += std::to_string(whisper_full_get_segment_t0(ctx, i) * 10) + "\t";
        out += std::to_string(whisper_full_get_segment_t1(ctx, i) * 10) + "\t";
        out += clean(whisper_full_get_segment_text(ctx, i)) + "\n";
    }
    return out;
}

jbyteArray bytes(JNIEnv *env, const std::string &text) {
    auto size = static_cast<jsize>(text.size());
    jbyteArray result = env->NewByteArray(size);
    if (result != nullptr) env->SetByteArrayRegion(result, 0, size, reinterpret_cast<const jbyte *>(text.data()));
    return result;
}

void heard(whisper_context *ctx, whisper_state *, int added, void *data) {
    auto *cb = static_cast<Callbacks *>(data);
    if (cb->env->ExceptionCheck()) return;
    jbyteArray text = bytes(cb->env, lines(ctx, whisper_full_n_segments(ctx) - added));
    if (text == nullptr) return;
    cb->env->CallVoidMethod(cb->listener, cb->onText, text);
    cb->env->DeleteLocalRef(text);
}

// Keeps whisper.cpp on the phone's fast cores: its threads wait for each other, so a slow core
// holds all of them back (a song: 43 s on 6 mixed cores, 33 s on the 4 fast ones, 2026-12-19).
class FastCores {
public:
    FastCores() {
        if (sched_getaffinity(0, sizeof(before), &before) != 0) return;
        long slowest = 0;
        long speed[CPU_SETSIZE] = {};
        for (int cpu = 0; cpu < CPU_SETSIZE; ++cpu) {
            if (!CPU_ISSET(cpu, &before)) continue;
            std::ifstream file("/sys/devices/system/cpu/cpu" + std::to_string(cpu) + "/cpufreq/cpuinfo_max_freq");
            if (!(file >> speed[cpu])) return;
            if (slowest == 0 || speed[cpu] < slowest) slowest = speed[cpu];
        }
        cpu_set_t fast;
        CPU_ZERO(&fast);
        int found = 0;
        for (int cpu = 0; cpu < CPU_SETSIZE; ++cpu) {
            if (speed[cpu] > slowest) { CPU_SET(cpu, &fast); ++found; }
        }
        // Threads started from this one stay on the same cores.
        if (found >= 3 && sched_setaffinity(0, sizeof(fast), &fast) == 0) count = found;
    }
    ~FastCores() {
        if (count > 0) sched_setaffinity(0, sizeof(before), &before);
    }
    int count = 0;  // 0: not known or not allowed, nothing changed

private:
    cpu_set_t before{};
};

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_conditionstech_sdm_player_WhisperNative_load(JNIEnv *env, jobject, jstring path) {
    const char *model = env->GetStringUTFChars(path, nullptr);
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(model, params);
    env->ReleaseStringUTFChars(path, model);
    return reinterpret_cast<jlong>(ctx);  // 0 when the model could not be read
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_conditionstech_sdm_player_WhisperNative_free(JNIEnv *, jobject, jlong handle) {
    if (handle != 0) whisper_free(reinterpret_cast<whisper_context *>(handle));
}

// The language being sung or spoken ("bn"), or "" if unknown. Listens from half a minute in:
// songs often start with music only.
extern "C" JNIEXPORT jstring JNICALL
Java_io_github_conditionstech_sdm_player_WhisperNative_detect(
        JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint threads) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr) return env->NewStringUTF("");
    const int window = 30 * WHISPER_SAMPLE_RATE;
    int count = env->GetArrayLength(samples);
    int from = count > 2 * window ? window : (count > window ? count - window : 0);
    int size = count - from < window ? count - from : window;
    std::vector<float> pcm(size);
    env->GetFloatArrayRegion(samples, from, size, pcm.data());
    FastCores fast;
    int use = fast.count > 0 ? fast.count : threads;
    int language = -1;
    if (whisper_pcm_to_mel(ctx, pcm.data(), size, use) == 0) language = whisper_lang_auto_detect(ctx, 0, use, nullptr);
    return env->NewStringUTF(language >= 0 ? whisper_lang_str(language) : "");
}

// Returns "startMs\tendMs\ttext\n" lines, the detected language first ("lang\t<code>\n"), or
// null if whisper.cpp failed or was cancelled.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_conditionstech_sdm_player_WhisperNative_transcribe(
        JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint threads, jboolean translate,
        jstring language, jint maxLineChars, jobject listener) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr) return nullptr;

    jclass type = env->GetObjectClass(listener);
    Callbacks cb{env, listener, env->GetMethodID(type, "onProgress", "(I)V"),
                 env->GetMethodID(type, "isCancelled", "()Z"),
                 env->GetMethodID(type, "onText", "([B)V")};

    const char *spoken = env->GetStringUTFChars(language, nullptr);
    std::string code(spoken);  // whisper.cpp keeps the pointer while it runs
    env->ReleaseStringUTFChars(language, spoken);
    if (whisper_lang_id(code.c_str()) < 0) code = "auto";

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    FastCores fast;
    params.n_threads = fast.count > 0 ? fast.count : threads;
    params.translate = translate;
    params.language = code.c_str();
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    if (maxLineChars > 0) {  // song lyrics: short lines that break between words
        params.token_timestamps = true;
        params.max_len = maxLineChars;
        params.split_on_word = true;
        // One try: on singing, the five retries took minutes and wrote random words.
        params.temperature_inc = 0.0f;
    }
    params.suppress_nst = true;  // no "[music]" or "(applause)"-style tokens
    params.new_segment_callback = heard;
    params.new_segment_callback_user_data = &cb;
    params.progress_callback = progress;
    params.progress_callback_user_data = &cb;
    params.abort_callback = abort;
    params.abort_callback_user_data = &cb;

    jsize count = env->GetArrayLength(samples);
    jfloat *pcm = env->GetFloatArrayElements(samples, nullptr);
    int status = whisper_full(ctx, params, pcm, count);
    env->ReleaseFloatArrayElements(samples, pcm, JNI_ABORT);
    if (status != 0 || env->ExceptionCheck()) return nullptr;

    std::string out = "lang\t";
    out += whisper_lang_str(whisper_full_lang_id(ctx));
    out += "\n";
    return bytes(env, out + lines(ctx, 0));
}
