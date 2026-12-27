#!/usr/bin/env bash
set -euo pipefail

DEST="app/src/main/cpp/llama.cpp"

if [ -f "${DEST}/CMakeLists.txt" ]; then
  echo "llama.cpp is already present at ${DEST}"
  exit 0
fi

mkdir -p "app/src/main/cpp"
echo "Cloning ggml-org/llama.cpp (shallow) into ${DEST}..."
git clone --depth 1 https://github.com/ggml-org/llama.cpp.git "${DEST}"

echo ""
echo "Done. Next steps in Android Studio:"
echo "  1. SDK Manager -> SDK Tools -> install NDK (Side by side) and CMake"
echo "  2. Sync Gradle (arm64-v8a libllama_ravan.so builds automatically)"
echo "  3. Build & install on an arm64-v8a Android device"
