// SDM's bridge to whisper.cpp (M18d, ADR-0027). Kotlin hands over 16 kHz mono audio and gets
// back the spoken text with times. Everything here runs on the caller's (background) thread.
#include <jni.h>
#include <string>
#include <thread>
#include "whisper.h"

namespace {

struct Callbacks {
    JNIEnv *env;
    jobject listener;
    jmethodID onProgress;
    jmethodID isCancelled;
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

// Returns "startMs\tendMs\ttext\n" lines, the detected language first ("lang\t<code>\n"), or
// null if whisper.cpp failed or was cancelled.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_conditionstech_sdm_player_WhisperNative_transcribe(
        JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint threads, jboolean translate,
        jint maxLineChars, jobject listener) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr) return nullptr;

    jclass type = env->GetObjectClass(listener);
    Callbacks cb{env, listener, env->GetMethodID(type, "onProgress", "(I)V"),
                 env->GetMethodID(type, "isCancelled", "()Z")};

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.translate = translate;
    params.language = "auto";
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    if (maxLineChars > 0) {  // song lyrics: short lines that break between words
        params.token_timestamps = true;
        params.max_len = maxLineChars;
        params.split_on_word = true;
    }
    params.suppress_nst = true;  // no "[music]" or "(applause)"-style tokens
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
    int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; ++i) {
        // whisper.cpp counts time in hundredths of a second.
        out += std::to_string(whisper_full_get_segment_t0(ctx, i) * 10) + "\t";
        out += std::to_string(whisper_full_get_segment_t1(ctx, i) * 10) + "\t";
        out += clean(whisper_full_get_segment_text(ctx, i)) + "\n";
    }
    jbyteArray result = env->NewByteArray(static_cast<jsize>(out.size()));
    env->SetByteArrayRegion(result, 0, static_cast<jsize>(out.size()), reinterpret_cast<const jbyte *>(out.data()));
    return result;
}
