# RAVAN `llama.cpp` ARM64 (`arm64-v8a`) Setup

The CMake build config, JNI bridge (`llama_jni.cpp`), and Kotlin runtime wrapper (`LlamaCppRuntime.kt`) are already wired.

Because the cloud preview container does not ship Android NDK, CMake, or a C++ compiler, Gradle skips native compilation automatically when `app/src/main/cpp/llama.cpp/CMakeLists.txt` is not present.

## Build `libllama_ravan.so` on your machine

1. Export this project and open it in **Android Studio**.
2. In **SDK Manager → SDK Tools**, install **NDK (Side by side)** and **CMake**.
3. From the project root, run:
   ```bash
   bash scripts/setup_llama_cpp.sh
   ```
4. Sync Gradle and build on an **`arm64-v8a`** Android device. `app/build.gradle.kts` automatically detects `llama.cpp/CMakeLists.txt` and compiles `libllama_ravan.so` with `GGML_NATIVE=OFF`, `GGML_OPENMP=OFF`, `LLAMA_CURL=OFF`, and static `llama` linkage (zero network access).
5. To temporarily disable the native build without deleting `llama.cpp`, pass `-PenableLlamaCpp=false`.

## API Compatibility & Pinned Version

`scripts/setup_llama_cpp.sh` is pinned to **`ggml-org/llama.cpp` tag `v1.2.0`** (commit `7b923e60af99239b876f33c192b736623ab573cf`). Override with `LLAMA_CPP_REF=<tag>` only after verifying API compatibility.

`llama_jni.cpp` targets modern `ggml-org/llama.cpp` C APIs (`llama_model_load_from_file`, `llama_init_from_model`, `llama_model_get_vocab`, `llama_memory_clear`, `llama_sampler_chain_*`, and `llama_vocab_is_eog`), all confirmed present in `v1.2.0`.
