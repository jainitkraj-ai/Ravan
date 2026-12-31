#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <cerrno>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

namespace {

constexpr const char* kLogTag = "RavanLlamaJNI";
constexpr int32_t kBatchSize = 256;

std::mutex g_mutex;
std::mutex g_log_mutex;
std::atomic<bool> g_backend_initialized{false};
std::string g_last_error;
llama_model* g_model = nullptr;
llama_context* g_ctx = nullptr;
int32_t g_n_ctx = 2048;

void set_last_error(const std::string& msg) {
    std::lock_guard<std::mutex> log_lock(g_log_mutex);
    if (!msg.empty()) {
        g_last_error = msg;
        if (g_last_error.size() > 360) {
            g_last_error.resize(360);
        }
    }
}

void clear_last_error() {
    std::lock_guard<std::mutex> log_lock(g_log_mutex);
    g_last_error.clear();
}

void ravan_llama_log_callback(enum ggml_log_level level, const char* text, void* /*user_data*/) {
    if (text == nullptr) return;
    int prio = ANDROID_LOG_INFO;
    if (level == GGML_LOG_LEVEL_ERROR) {
        prio = ANDROID_LOG_ERROR;
        std::string msg(text);
        while (!msg.empty() && (msg.back() == '\n' || msg.back() == '\r')) msg.pop_back();
        if (!msg.empty()) set_last_error(msg);
    } else if (level == GGML_LOG_LEVEL_WARN) {
        prio = ANDROID_LOG_WARN;
    } else if (level == GGML_LOG_LEVEL_DEBUG) {
        prio = ANDROID_LOG_DEBUG;
    }
    __android_log_print(prio, kLogTag, "%s", text);
}

void ensure_backend_locked() {
    if (!g_backend_initialized.load(std::memory_order_acquire)) {
        llama_log_set(ravan_llama_log_callback, nullptr);
        llama_backend_init();
        g_backend_initialized.store(true, std::memory_order_release);
        __android_log_print(ANDROID_LOG_INFO, kLogTag, "llama.cpp backend initialized");
    }
}

void unload_locked() {
    if (g_ctx != nullptr) {
        llama_free(g_ctx);
        g_ctx = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

// Converts raw UTF-8 std::string into a Java String safely (handles emojis & Devanagari).
jstring to_jstring_utf8(JNIEnv* env, const std::string& text) {
    jclass string_cls = env->FindClass("java/lang/String");
    if (string_cls == nullptr) return env->NewStringUTF("");
    jmethodID ctor = env->GetMethodID(string_cls, "<init>", "([BLjava/lang/String;)V");
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(text.size()));
    if (bytes == nullptr) return env->NewStringUTF("");
    if (!text.empty()) {
        env->SetByteArrayRegion(
            bytes,
            0,
            static_cast<jsize>(text.size()),
            reinterpret_cast<const jbyte*>(text.data())
        );
    }
    jstring charset = env->NewStringUTF("UTF-8");
    jstring result = static_cast<jstring>(env->NewObject(string_cls, ctor, bytes, charset));
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(string_cls);
    return result;
}

// Converts a Java String into standard UTF-8 bytes (preserves 4-byte emoji & Devanagari,
// unlike GetStringUTFChars which emits Modified UTF-8).
std::string from_jstring_utf8(JNIEnv* env, jstring input) {
    if (input == nullptr) return "";
    jclass string_cls = env->FindClass("java/lang/String");
    if (string_cls == nullptr) return "";
    jmethodID get_bytes = env->GetMethodID(string_cls, "getBytes", "(Ljava/lang/String;)[B");
    jstring charset = env->NewStringUTF("UTF-8");
    jbyteArray bytes = nullptr;
    if (get_bytes != nullptr && charset != nullptr) {
        bytes = static_cast<jbyteArray>(env->CallObjectMethod(input, get_bytes, charset));
    }
    std::string out;
    if (!env->ExceptionCheck() && bytes != nullptr) {
        const jsize len = env->GetArrayLength(bytes);
        if (len > 0) {
            out.resize(static_cast<size_t>(len));
            env->GetByteArrayRegion(bytes, 0, len, reinterpret_cast<jbyte*>(&out[0]));
        }
    } else if (env->ExceptionCheck()) {
        env->ExceptionClear();
    }
    if (bytes != nullptr) env->DeleteLocalRef(bytes);
    if (charset != nullptr) env->DeleteLocalRef(charset);
    env->DeleteLocalRef(string_cls);
    return out;
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_LlamaCppRuntime_nativeGetBackendInfo(JNIEnv* env, jobject /*thiz*/) {
#if defined(__aarch64__)
    const char* abi = "arm64-v8a";
#elif defined(__x86_64__)
    const char* abi = "x86_64";
#else
    const char* abi = "unknown-abi";
#endif
    std::string info = std::string("llama.cpp native (") + abi + ") • ready";
    return to_jstring_utf8(env, info);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_LlamaCppRuntime_nativeGetLastError(JNIEnv* env, jobject /*thiz*/) {
    std::lock_guard<std::mutex> log_lock(g_log_mutex);
    return to_jstring_utf8(env, g_last_error);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_core_LlamaCppRuntime_nativeLoadModel(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring model_path,
    jint n_ctx,
    jint n_threads,
    jboolean use_mmap
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    ensure_backend_locked();
    clear_last_error();
    unload_locked();

    const std::string path = from_jstring_utf8(env, model_path);
    if (path.empty()) {
        set_last_error("Model path is empty");
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Model path is empty");
        return JNI_FALSE;
    }

    llama_model_params mparams = llama_model_default_params();
    mparams.load_mode = (use_mmap == JNI_TRUE) ? LLAMA_LOAD_MODE_MMAP : LLAMA_LOAD_MODE_NONE;

    errno = 0;
    g_model = llama_model_load_from_file(path.c_str(), mparams);
    if (g_model == nullptr) {
        const int err = errno;
        std::string current_err;
        {
            std::lock_guard<std::mutex> log_lock(g_log_mutex);
            current_err = g_last_error;
        }
        if (current_err.empty()) {
            std::string fallback = "llama_model_load_from_file failed for " + path;
            if (err != 0) fallback += " (errno=" + std::to_string(err) + ": " + std::strerror(err) + ")";
            set_last_error(fallback);
        }
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to load GGUF model from %s (errno=%d)", path.c_str(), err);
        return JNI_FALSE;
    }

    g_n_ctx = std::clamp<int32_t>(n_ctx, 512, 8192);
    const int32_t threads = std::clamp<int32_t>(n_threads, 1, 8);

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(g_n_ctx);
    cparams.n_batch = static_cast<uint32_t>(kBatchSize);
    cparams.n_threads = threads;
    cparams.n_threads_batch = threads;

    g_ctx = llama_init_from_model(g_model, cparams);
    if (g_ctx == nullptr) {
        std::string current_err;
        {
            std::lock_guard<std::mutex> log_lock(g_log_mutex);
            current_err = g_last_error;
        }
        if (current_err.empty()) {
            set_last_error("llama_init_from_model failed (n_ctx=" + std::to_string(g_n_ctx) + ")");
        }
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to create llama_context");
        unload_locked();
        return JNI_FALSE;
    }

    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "Loaded GGUF model (n_ctx=%d, threads=%d, mmap=%d)",
        g_n_ctx,
        threads,
        mparams.load_mode == LLAMA_LOAD_MODE_MMAP ? 1 : 0
    );
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_LlamaCppRuntime_nativeGenerate(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring prompt_jstr,
    jint max_tokens
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_model == nullptr || g_ctx == nullptr) {
        return to_jstring_utf8(env, "");
    }

    const std::string prompt = from_jstring_utf8(env, prompt_jstr);
    if (prompt.empty()) {
        return to_jstring_utf8(env, "");
    }

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    if (vocab == nullptr) {
        return to_jstring_utf8(env, "");
    }

    llama_memory_clear(llama_get_memory(g_ctx), true);

    const int32_t max_prompt_tokens = std::max<int32_t>(128, g_n_ctx - 64);
    std::vector<llama_token> prompt_tokens(static_cast<size_t>(prompt.size()) + 16);
    int32_t n_prompt = llama_tokenize(
        vocab,
        prompt.c_str(),
        static_cast<int32_t>(prompt.size()),
        prompt_tokens.data(),
        static_cast<int32_t>(prompt_tokens.size()),
        true,
        true
    );
    if (n_prompt < 0) {
        prompt_tokens.resize(static_cast<size_t>(-n_prompt));
        n_prompt = llama_tokenize(
            vocab,
            prompt.c_str(),
            static_cast<int32_t>(prompt.size()),
            prompt_tokens.data(),
            static_cast<int32_t>(prompt_tokens.size()),
            true,
            true
        );
    }
    if (n_prompt <= 0) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Tokenization failed");
        return to_jstring_utf8(env, "");
    }
    if (n_prompt > max_prompt_tokens) {
        // Keep the newest end of the prompt when RAG packets are long
        const int32_t drop = n_prompt - max_prompt_tokens;
        prompt_tokens.erase(prompt_tokens.begin(), prompt_tokens.begin() + drop);
        n_prompt = max_prompt_tokens;
    }
    prompt_tokens.resize(static_cast<size_t>(n_prompt));

    llama_batch batch{};
    for (int32_t offset = 0; offset < n_prompt; offset += kBatchSize) {
        const int32_t chunk_len = std::min<int32_t>(kBatchSize, n_prompt - offset);
        batch = llama_batch_get_one(prompt_tokens.data() + offset, chunk_len);
        if (llama_decode(g_ctx, batch) != 0) {
            __android_log_print(
                ANDROID_LOG_ERROR,
                kLogTag,
                "llama_decode failed on prompt chunk at offset %d (len=%d)",
                offset,
                chunk_len
            );
            return to_jstring_utf8(env, "");
        }
    }

    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* sampler = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.65f));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.90f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    const int32_t budget = std::clamp<int32_t>(max_tokens, 32, std::max(32, g_n_ctx - n_prompt - 4));
    std::string output;
    output.reserve(static_cast<size_t>(budget) * 4);
    char piece_buf[256];

    for (int32_t i = 0; i < budget; ++i) {
        const llama_token next = llama_sampler_sample(sampler, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, next)) {
            break;
        }
        const int32_t n_piece = llama_token_to_piece(vocab, next, piece_buf, sizeof(piece_buf), 0, true);
        if (n_piece > 0) {
            output.append(piece_buf, static_cast<size_t>(n_piece));
        }

        llama_token tok = next;
        batch = llama_batch_get_one(&tok, 1);
        if (llama_decode(g_ctx, batch) != 0) {
            break;
        }
    }

    llama_sampler_free(sampler);
    return to_jstring_utf8(env, output);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_core_LlamaCppRuntime_nativeUnloadModel(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_locked();
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "Unloaded GGUF model");
}
