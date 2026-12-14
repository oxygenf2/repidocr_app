#!/usr/bin/env bash
# Build unsigned ABI-specific APKs on the GitHub Actions Android toolchain.
set -euo pipefail

: "${GITHUB_REF_TYPE:?This build requires a GitHub tag workflow}"
: "${GITHUB_REF_NAME:?This build requires a Git tag}"
: "${GITHUB_WORKSPACE:?Missing GitHub workspace}"
test "$GITHUB_REF_TYPE" = tag
cd "$GITHUB_WORKSPACE"

export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME or ANDROID_SDK_ROOT}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
sdkmanager --sdk_root="$ANDROID_HOME" \
  'platforms;android-36' 'build-tools;35.0.0' 'cmake;3.22.1' 'ndk;27.0.12077973'

# Always use the project's Gradle Wrapper. GitHub-hosted runners provide Java 21
# through actions/setup-java.
java -version
# Models are RapidAI's PP-OCRv5 ONNX conversions, fetched from a Hugging Face
# mirror and pinned by SHA-256 so builds are reproducible.
bash tools/download-models.sh

# Keep native assertions enabled. This is a host check, not an instrumented device run.
g++ -std=c++17 -Wall -Wextra tools/native-image-test.cpp -o /tmp/repidocr-native-image-test
/tmp/repidocr-native-image-test
bash gradlew --no-daemon --console=plain assembleRelease assembleDebugAndroidTest lintDebug lintRelease

apk_dir=app/build/outputs/apk/release
mkdir -p dist
for abi in arm64-v8a x86_64; do
  source_apk="$apk_dir/app-${abi}-release-unsigned.apk"
  test -s "$source_apk"
  cp "$source_apk" "dist/repidocr-${abi}.apk"
done
(
  cd dist
  sha256sum repidocr-arm64-v8a.apk repidocr-x86_64.apk > SHA256SUMS
)
