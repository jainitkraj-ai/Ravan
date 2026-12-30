# Windows PowerShell setup script for pinned ggml-org/llama.cpp (v1.2.0)
$ErrorActionPreference = "Stop"

$Dest = "app/src/main/cpp/llama.cpp"
$LlamaCppRef = if ($env:LLAMA_CPP_REF) { $env:LLAMA_CPP_REF } else { "v1.2.0" }
$ExpectedCommit = "7b923e60af99239b876f33c192b736623ab573cf"

if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
    Write-Error "git is required to fetch llama.cpp. Install Git for Windows and retry."
    exit 1
}

if (Test-Path (Join-Path $Dest "CMakeLists.txt")) {
    $CurrentCommit = try { (git -C $Dest rev-parse HEAD 2>$null).Trim() } catch { "unknown" }
    if (-not $CurrentCommit) { $CurrentCommit = "unknown" }
    Write-Host "llama.cpp is already present at $Dest (commit: $CurrentCommit)"
    Write-Host "Pinned target ref: $LlamaCppRef ($ExpectedCommit)"
    if ($LlamaCppRef -eq "v1.2.0" -and $CurrentCommit -ne "unknown" -and $CurrentCommit -ne $ExpectedCommit) {
        Write-Warning "Existing commit ($CurrentCommit) does not match pinned $ExpectedCommit. Review API compatibility if build fails."
    }
    exit 0
}

New-Item -ItemType Directory -Force -Path "app/src/main/cpp" | Out-Null
Write-Host "Cloning ggml-org/llama.cpp at pinned ref '$LlamaCppRef' into $Dest..."
git clone --depth 1 --branch $LlamaCppRef https://github.com/ggml-org/llama.cpp.git $Dest
if ($LASTEXITCODE -ne 0) {
    Write-Error "Failed to clone llama.cpp."
    exit $LASTEXITCODE
}

$ClonedCommit = (git -C $Dest rev-parse HEAD).Trim()
Write-Host "Checked out commit: $ClonedCommit"

if ($LlamaCppRef -eq "v1.2.0" -and $ClonedCommit -ne $ExpectedCommit) {
    Write-Error "Tag v1.2.0 resolved to unexpected commit $ClonedCommit (expected $ExpectedCommit). Please review llama.cpp API compatibility before building."
    exit 1
}

Write-Host ""
Write-Host "Done. Next steps in Android Studio:"
Write-Host "  1. SDK Manager -> SDK Tools -> install NDK (Side by side) and CMake"
Write-Host "  2. Sync Gradle (arm64-v8a libllama_ravan.so builds automatically)"
Write-Host "  3. Build & install on an arm64-v8a Android device"
