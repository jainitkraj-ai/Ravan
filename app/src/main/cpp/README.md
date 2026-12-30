# RAVAN `llama.cpp` ARM64 (`arm64-v8a`) Setup

The pinned `ggml-org/llama.cpp` (`v1.2.0`, commit `7b923e60af99239b876f33c192b736623ab573cf`) source lives at `app/src/main/cpp/llama.cpp/` locally, alongside the tracked CMake build config, JNI bridge (`llama_jni.cpp`), and Kotlin runtime wrapper (`LlamaCppRuntime.kt`).

To keep GitHub pushes fast, `app/src/main/cpp/llama.cpp/` (~200 MB) is listed in `.gitignore`. All bridge code, templates, and Gradle wiring remain tracked in Git.

Because the cloud preview container does not ship Android NDK or CMake, `app/build.gradle.kts` checks for both tools automatically and skips native compilation when either is missing (and logs the exact setup command if `llama.cpp/` is not yet fetched).

## Build `libllama_ravan.so` on your machine

1. Export or clone this project, then fetch the exact pinned `llama.cpp` `v1.2.0` commit (skipped automatically if already present):
   - **macOS / Linux / Git Bash:** `bash scripts/setup_llama_cpp.sh`
   - **Windows (PowerShell):** `powershell -ExecutionPolicy Bypass -File scripts/setup_llama_cpp.ps1`
2. Open the project in **Android Studio**.
3. In **SDK Manager → SDK Tools**, install **NDK (Side by side)** and **CMake**.
4. Sync Gradle and build on an **`arm64-v8a`** Android device. `app/build.gradle.kts` automatically compiles `libllama_ravan.so` with `GGML_NATIVE=OFF`, `GGML_OPENMP=OFF`, and static `llama` linkage (zero network access).
5. To temporarily disable the native build without deleting `llama.cpp`, pass `-PenableLlamaCpp=false`.
6. *If `app/src/main/cpp/llama.cpp/` was already committed before this `.gitignore` update*, run `git rm -r --cached app/src/main/cpp/llama.cpp` once in your local clone before committing (your local files stay untouched).

## API Compatibility & Pinned Version

`llama_jni.cpp` is verified against **`ggml-org/llama.cpp` tag `v1.2.0`** headers (`llama_model_load_from_file`, `load_mode = LLAMA_LOAD_MODE_MMAP`, `llama_init_from_model`, `llama_model_get_vocab`, `llama_memory_clear`, `llama_sampler_chain_*`, and `llama_vocab_is_eog`). ARJUN encryption keys and database paths are never passed into this native library.
