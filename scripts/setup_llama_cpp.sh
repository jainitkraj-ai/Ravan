#!/usr/bin/env bash
set -euo pipefail

DEST="app/src/main/cpp/llama.cpp"
# Pinned known-good ggml-org/llama.cpp release tag verified against llama_jni.cpp C APIs
LLAMA_CPP_REF="${LLAMA_CPP_REF:-v1.2.0}"
LLAMA_CPP_EXPECTED_COMMIT="7b923e60af99239b876f33c192b736623ab573cf"

if [ -f "${DEST}/CMakeLists.txt" ]; then
  CURRENT_COMMIT="$(git -C "${DEST}" rev-parse HEAD 2>/dev/null || echo "unknown")"
  echo "llama.cpp is already present at ${DEST} (commit: ${CURRENT_COMMIT})"
  echo "Pinned target ref: ${LLAMA_CPP_REF} (${LLAMA_CPP_EXPECTED_COMMIT})"
  exit 0
fi

mkdir -p "app/src/main/cpp"
echo "Cloning ggml-org/llama.cpp at pinned ref '${LLAMA_CPP_REF}' into ${DEST}..."
git clone --depth 1 --branch "${LLAMA_CPP_REF}" https://github.com/ggml-org/llama.cpp.git "${DEST}"

CLONED_COMMIT="$(git -C "${DEST}" rev-parse HEAD)"
echo "Checked out commit: ${CLONED_COMMIT}"

if [ "${LLAMA_CPP_REF}" = "v1.2.0" ] && [ "${CLONED_COMMIT}" != "${LLAMA_CPP_EXPECTED_COMMIT}" ]; then
  echo "WARNING: Tag v1.2.0 resolved to unexpected commit ${CLONED_COMMIT} (expected ${LLAMA_CPP_EXPECTED_COMMIT})." >&2
  echo "Please review llama.cpp API compatibility before building." >&2
  exit 1
fi

echo ""
echo "Done. Next steps in Android Studio:"
echo "  1. SDK Manager -> SDK Tools -> install NDK (Side by side) and CMake"
echo "  2. Sync Gradle (arm64-v8a libllama_ravan.so builds automatically)"
echo "  3. Build & install on an arm64-v8a Android device"
