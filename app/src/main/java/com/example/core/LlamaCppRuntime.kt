package com.example.core

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Real JNI bridge to libllama_ravan.so (compiled from app/src/main/cpp/llama_jni.cpp
 * against ggml-org/llama.cpp for arm64-v8a).
 *
 * When libllama_ravan.so is not present in the current APK (such as cloud builds without NDK),
 * [isNativeRuntimeAvailable] stays false and [generate] fails honestly without mocking output.
 */
class LlamaCppRuntime(
    private val context: Context
) : LocalModelRuntime {

    private val mutex = Mutex()
    private var activePfd: ParcelFileDescriptor? = null

    private val _isModelLoaded = MutableStateFlow(false)
    val isModelLoaded: StateFlow<Boolean> = _isModelLoaded.asStateFlow()

    private val _loadedModelLabel = MutableStateFlow("")
    val loadedModelLabel: StateFlow<String> = _loadedModelLabel.asStateFlow()

    override val isNativeRuntimeAvailable: Boolean = nativeLibraryLoaded

    override val runtimeName: String
        get() = if (isNativeRuntimeAvailable) {
            runCatching { nativeGetBackendInfo() }.getOrDefault("llama.cpp native (arm64-v8a)")
        } else {
            "llama.cpp ARM64 (Build in Android Studio)"
        }

    fun recommendedThreadCount(): Int {
        return (Runtime.getRuntime().availableProcessors() - 1).coerceIn(2, 6)
    }

    suspend fun loadModelFromUri(
        uri: Uri,
        modelLabel: String,
        nCtx: Int = 2048,
        nThreads: Int = recommendedThreadCount()
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isNativeRuntimeAvailable) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Native libllama_ravan.so is not bundled in this APK. Run scripts/setup_llama_cpp.sh and build in Android Studio with NDK + CMake."
                )
            )
        }
        mutex.withLock {
            unloadInternal()
            val pfd = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")
            }.getOrNull() ?: return@withContext Result.failure(
                IllegalStateException("Could not open read descriptor for linked .gguf model.")
            )

            // Hold ParcelFileDescriptor open while llama.cpp mmaps /proc/self/fd/<fd>
            val fdPath = "/proc/self/fd/${pfd.fd}"
            val safeCtx = nCtx.coerceIn(512, 4096)
            val safeThreads = nThreads.coerceIn(1, 8)
            val loaded = runCatching {
                nativeLoadModel(fdPath, safeCtx, safeThreads, useMmap = true)
            }.getOrElse { false }

            if (!loaded) {
                runCatching { pfd.close() }
                return@withContext Result.failure(
                    IllegalStateException("llama.cpp failed to load the GGUF model. Try a smaller Q4 quantization or close background apps.")
                )
            }

            activePfd = pfd
            _isModelLoaded.value = true
            _loadedModelLabel.value = modelLabel
            Result.success("Loaded $modelLabel into RAM (ctx=$safeCtx, threads=$safeThreads).")
        }
    }

    override suspend fun generate(
        contextPacket: String,
        userPrompt: String,
        maxTokens: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isNativeRuntimeAvailable) {
            return@withContext Result.failure(
                IllegalStateException("Native llama.cpp library is not bundled in this build yet.")
            )
        }
        mutex.withLock {
            if (!_isModelLoaded.value) {
                return@withContext Result.failure(
                    IllegalStateException("No .gguf model is currently loaded into RAM.")
                )
            }
            val fullPrompt = buildPrompt(contextPacket, userPrompt)
            val reply = runCatching {
                nativeGenerate(fullPrompt, maxTokens.coerceIn(64, 1024))
            }.getOrElse { err ->
                return@withContext Result.failure(err)
            }.trim()

            if (reply.isEmpty()) {
                Result.failure(IllegalStateException("Model returned no text."))
            } else {
                Result.success(reply)
            }
        }
    }

    fun unload() {
        if (!isNativeRuntimeAvailable && activePfd == null) return
        unloadInternal()
    }

    private fun unloadInternal() {
        if (isNativeRuntimeAvailable) {
            runCatching { nativeUnloadModel() }
        }
        activePfd?.let { pfd ->
            runCatching { pfd.close() }
        }
        activePfd = null
        _isModelLoaded.value = false
        _loadedModelLabel.value = ""
    }

    private fun buildPrompt(contextPacket: String, userPrompt: String): String {
        return buildString {
            append("You are RAVAN, a private offline Android assistant. Answer accurately using the provided local context. If a detail is missing, say so plainly.\n\n")
            if (contextPacket.isNotBlank()) {
                append("### Local Context\n")
                append(contextPacket.trim())
                append("\n\n")
            }
            append("### Question\n")
            append(userPrompt.trim())
            append("\n\n### Answer\n")
        }
    }

    private external fun nativeGetBackendInfo(): String
    private external fun nativeLoadModel(
        modelPath: String,
        nCtx: Int,
        nThreads: Int,
        useMmap: Boolean
    ): Boolean
    private external fun nativeGenerate(prompt: String, maxTokens: Int): String
    private external fun nativeUnloadModel()

    companion object {
        val nativeLibraryLoaded: Boolean = runCatching {
            System.loadLibrary("llama_ravan")
            true
        }.getOrDefault(false)
    }
}
