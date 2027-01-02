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
constexpr int32_t kBatchSize = 512;

std::mutex g_mutex;
std::mutex g_log_mutex;
std::atomic<bool> g_backend_initialized{false};
std::atomic<bool> g_cancel_generation{false};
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

// Returns the byte length of the longest valid UTF-8 prefix of [data]
// so streaming chunks never split a multi-byte emoji or Devanagari character.
size_t valid_utf8_prefix_len(const std::string& data) {
    size_t i = 0;
    const size_t n = data.size();
    while (i < n) {
        const unsigned char c = static_cast<unsigned char>(data[i]);
        size_t need = 1;
        if ((c & 0x80) == 0x00) need = 1;
        else if ((c & 0xE0) == 0xC0) need = 2;
        else if ((c & 0xF0) == 0xE0) need = 3;
        else if ((c & 0xF8) == 0xF0) need = 4;
        else return i;
        if (i + need > n) return i;
        for (size_t j = 1; j < need; ++j) {
            if ((static_cast<unsigned char>(data[i + j]) & 0xC0) != 0x80) return i;
        }
        i += need;
    }
    return n;
}

bool contains_stop_marker(const std::string& text, size_t& marker_pos) {
    static const char* kStops[] = {
        "<|im_end|>",
        "<|im_start|>",
        "<|endoftext|>",
        "<|eot_id|>",
        "<end_of_turn>",
        "</s>",
        "\n### Question",
        "\nUser:"
    };
    size_t best = std::string::npos;
    for (const char* stop : kStops) {
        const size_t pos = text.find(stop);
        if (pos != std::string::npos && (best == std::string::npos || pos < best)) {
            best = pos;
        }
    }
    if (best != std::string::npos) {
        marker_pos = best;
        return true;
    }
    return false;
}

llama_sampler* create_tuned_sampler(int32_t n_vocab) {
    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* sampler = llama_sampler_chain_init(sparams);
    // Repeat penalty keeps small 360M-1B models from looping or rambling.
    llama_sampler_chain_add(sampler, llama_sampler_init_penalties(n_vocab, 64, 1.12f, 0.0f, 0.0f));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.90f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.45f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    return sampler;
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

    auto* sampler = create_tuned_sampler(llama_vocab_n_tokens(vocab));
    const int32_t budget = std::clamp<int32_t>(max_tokens, 32, std::max(32, g_n_ctx - n_prompt - 4));
    std::string output;
    output.reserve(static_cast<size_t>(budget) * 4);
    char piece_buf[256];
    g_cancel_generation.store(false, std::memory_order_release);

    for (int32_t i = 0; i < budget; ++i) {
        if (g_cancel_generation.load(std::memory_order_acquire)) break;
        const llama_token next = llama_sampler_sample(sampler, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, next)) {
            break;
        }
        const int32_t n_piece = llama_token_to_piece(vocab, next, piece_buf, sizeof(piece_buf), 0, false);
        if (n_piece > 0) {
            output.append(piece_buf, static_cast<size_t>(n_piece));
            size_t stop_pos = 0;
            if (contains_stop_marker(output, stop_pos)) {
                output.resize(stop_pos);
                break;
            }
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
Java_com_example_core_LlamaCppRuntime_nativeCancelGeneration(JNIEnv* /*env*/, jobject /*thiz*/) {
    g_cancel_generation.store(true, std::memory_order_release);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_LlamaCppRuntime_nativeGenerateStream(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring prompt_jstr,
    jint max_tokens,
    jobject callback
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_model == nullptr || g_ctx == nullptr) {
        set_last_error("No model loaded in RAM");
        return to_jstring_utf8(env, "");
    }

    const std::string prompt = from_jstring_utf8(env, prompt_jstr);
    if (prompt.empty()) {
        return to_jstring_utf8(env, "");
    }

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    if (vocab == nullptr) {
        set_last_error("Model vocab unavailable");
        return to_jstring_utf8(env, "");
    }

    jclass cb_cls = (callback != nullptr) ? env->GetObjectClass(callback) : nullptr;
    jmethodID on_token = (cb_cls != nullptr)
        ? env->GetMethodID(cb_cls, "onToken", "(Ljava/lang/String;)Z")
        : nullptr;

    llama_memory_clear(llama_get_memory(g_ctx), true);
    clear_last_error();
    g_cancel_generation.store(false, std::memory_order_release);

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
        set_last_error("Tokenization failed");
        if (cb_cls != nullptr) env->DeleteLocalRef(cb_cls);
        return to_jstring_utf8(env, "");
    }
    if (n_prompt > max_prompt_tokens) {
        const int32_t drop = n_prompt - max_prompt_tokens;
        prompt_tokens.erase(prompt_tokens.begin(), prompt_tokens.begin() + drop);
        n_prompt = max_prompt_tokens;
    }
    prompt_tokens.resize(static_cast<size_t>(n_prompt));

    llama_batch batch{};
    for (int32_t offset = 0; offset < n_prompt; offset += kBatchSize) {
        if (g_cancel_generation.load(std::memory_order_acquire)) {
            if (cb_cls != nullptr) env->DeleteLocalRef(cb_cls);
            return to_jstring_utf8(env, "");
        }
        const int32_t chunk_len = std::min<int32_t>(kBatchSize, n_prompt - offset);
        batch = llama_batch_get_one(prompt_tokens.data() + offset, chunk_len);
        if (llama_decode(g_ctx, batch) != 0) {
            set_last_error("llama_decode failed during prompt evaluation");
            if (cb_cls != nullptr) env->DeleteLocalRef(cb_cls);
            return to_jstring_utf8(env, "");
        }
    }

    auto* sampler = create_tuned_sampler(llama_vocab_n_tokens(vocab));
    const int32_t budget = std::clamp<int32_t>(max_tokens, 32, std::max(32, g_n_ctx - n_prompt - 4));
    constexpr size_t kHoldbackChars = 16;

    std::string full_output;
    std::string pending;
    full_output.reserve(static_cast<size_t>(budget) * 4);
    char piece_buf[256];
    bool cancelled = false;

    auto emit_chunk = [&](const std::string& chunk) -> bool {
        if (chunk.empty()) return true;
        full_output.append(chunk);
        if (callback == nullptr || on_token == nullptr) return true;
        jstring jchunk = to_jstring_utf8(env, chunk);
        const jboolean keep_going = env->CallBooleanMethod(callback, on_token, jchunk);
        env->DeleteLocalRef(jchunk);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return false;
        }
        return keep_going == JNI_TRUE;
    };

    for (int32_t i = 0; i < budget; ++i) {
        if (g_cancel_generation.load(std::memory_order_acquire)) {
            cancelled = true;
            break;
        }
        const llama_token next = llama_sampler_sample(sampler, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, next)) {
            break;
        }
        const int32_t n_piece = llama_token_to_piece(vocab, next, piece_buf, sizeof(piece_buf), 0, false);
        if (n_piece > 0) {
            pending.append(piece_buf, static_cast<size_t>(n_piece));
            size_t stop_pos = 0;
            if (contains_stop_marker(pending, stop_pos)) {
                const size_t safe_len = valid_utf8_prefix_len(pending.substr(0, stop_pos));
                if (safe_len > 0) emit_chunk(pending.substr(0, safe_len));
                pending.clear();
                break;
            }
            // Flush normal tokens immediately (true zero-delay FCFS). Only hold back from
            // a trailing '<' or '\n' inside the last kHoldbackChars bytes so partial stop
            // tokens (e.g. <|im_end|>, </s>, \nUser:) never flash on screen.
            const size_t valid_len = valid_utf8_prefix_len(pending);
            size_t flush_limit = valid_len;
            if (valid_len > 0) {
                const size_t search_from = (valid_len > kHoldbackChars) ? (valid_len - kHoldbackChars) : 0;
                const size_t lt_pos = pending.find('<', search_from);
                const size_t nl_pos = pending.find('\n', search_from);
                if (lt_pos != std::string::npos && lt_pos < flush_limit) flush_limit = lt_pos;
                if (nl_pos != std::string::npos && nl_pos < flush_limit) flush_limit = nl_pos;
            }
            if (flush_limit > 0) {
                const size_t flush_len = valid_utf8_prefix_len(pending.substr(0, flush_limit));
                if (flush_len > 0) {
                    const std::string chunk = pending.substr(0, flush_len);
                    pending.erase(0, flush_len);
                    if (!emit_chunk(chunk)) {
                        cancelled = true;
                        break;
                    }
                }
            }
        }

        llama_token tok = next;
        batch = llama_batch_get_one(&tok, 1);
        if (llama_decode(g_ctx, batch) != 0) {
            break;
        }
    }

    if (!cancelled && !pending.empty()) {
        size_t stop_pos = 0;
        if (contains_stop_marker(pending, stop_pos)) {
            pending.resize(stop_pos);
        }
        const size_t safe_len = valid_utf8_prefix_len(pending);
        if (safe_len > 0) emit_chunk(pending.substr(0, safe_len));
    }

    llama_sampler_free(sampler);
    if (cb_cls != nullptr) env->DeleteLocalRef(cb_cls);
    return to_jstring_utf8(env, full_output);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_core_LlamaCppRuntime_nativeUnloadModel(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_cancel_generation.store(true, std::memory_order_release);
    unload_locked();
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "Unloaded GGUF model");
}
