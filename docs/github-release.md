# GitHub tag releases

`.github/workflows/release.yml` creates a workflow only when a Git tag is
pushed. The build runs on a GitHub-hosted Ubuntu runner, and the release job
publishes unsigned APKs and their checksum to the GitHub Release for that tag.

## Workflow jobs

1. `build` checks out the repository with Git LFS, installs Java 21 and the
   required Android SDK components, downloads the OCR models from the
   documented SHA-256-pinned Hugging Face source, runs native C++17 assertions,
   builds separate unsigned `arm64-v8a` and `x86_64` release APKs plus the
   device-test APK, runs debug/release lint, and creates `SHA256SUMS`.
2. `release` downloads only the successful build artifacts, verifies the
   checksum, and creates or updates the GitHub Release with the APK and checksum.

The workflow uses the repository's Gradle Wrapper. The build script installs
Android SDK Platform 36, Build-Tools 35.0.0, CMake 3.22.1, and NDK
27.0.12077973. The SDK setup action explicitly installs only `platform-tools`
as its additional package, overriding its default `tools platform-tools` list
because the legacy `tools` package is no longer available. Model downloads come
from the documented Hugging Face source, pinned by SHA-256. Device
instrumentation is not available on the hosted runner and is not claimed by
this workflow. The published APKs are unsigned; sign one with your own key
before installing it.

## GitHub configuration

No signing secrets are required. The workflow publishes unsigned APKs. Android
requires APK signing before installation, so users must sign a downloaded APK
with their own key before installing it. `GITHUB_TOKEN` is supplied by Actions
and is granted `contents: write` only for this workflow so the release job can
create or update the tag release.

## Versioning and validation limits

The canonical release version lives in `gradle.properties`: bump
`repidocr.versionName` and `repidocr.versionCode` together before creating the
release tag. The current release tag is `0.1.0-beta.3` (without a leading `v`),
matching `repidocr.versionName`; `repidocr.versionCode` is 4. Follow the same
no-prefix tag convention for future releases. Separate
APK assets target `arm64-v8a` (Android arm64) and `x86_64` (Android x86-64).

Documentation screenshots and OCR model assets use Git LFS. The release
workflow checks out LFS files and verifies or downloads models before building.
A successful workflow does not replace the
real-model device suite documented in the README. The first GitHub tag run
should be checked for runner image changes and release asset availability.
