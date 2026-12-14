# RepidOcr Android

**Good words. Anywhere.**

Capture a page, find its text, and keep the words you need. RepidOcr runs OCR
entirely on your Android device, with text-region overlays, batch processing,
corrections, and local history. Bundled models support Latin and CJK text;
see the [model notes](app/src/main/assets/models/README.md) for language coverage
and recognition behavior.

Built with **Kotlin · Jetpack Compose · C++/JNI · ONNX Runtime · PP-OCRv5**.
The Field Notes interface offers Paper and Graphite themes, localized into
German, English, French, Japanese, Simplified Chinese, and Traditional Chinese
(listed in locale-code order). The app currently supports portrait phones only.

**Version:** see [`gradle.properties`](gradle.properties) (canonical) · **Android:** 8.0+ / API 26+ · **ABI:** arm64-v8a, x86_64 · **License:** [AGPL-3.0-only](LICENSE)

[Screenshots](#screenshots) · [Quick start](#quick-start) ·
[Validation](#validation) · [Status and limitations](#verification-and-limitations) ·
[Development guide](AGENTS.md)

## Screenshots

![RepidOcr device gallery: Graphite and Paper home screens, settings, and OCR result](docs/screenshots/device-gallery.png)

Actual captures from an arm64 test device / Android 16, recorded in December 2026. All
screens use the English app locale; the top Android status/notification bar has
been cropped out. Published copies redact test timestamps and source filenames;
see the capture details for exact bounds. The OCR sample contains English text.

| Home · Graphite | OCR result · Paper | Settings · Graphite |
| --- | --- | --- |
| <img src="docs/screenshots/home-dark-en.png" width="240" alt="English home screen in Graphite theme" /> | <img src="docs/screenshots/result-light-en.png" width="240" alt="English OCR sample with detected text outlines in Paper theme" /> | <img src="docs/screenshots/settings-dark-en.png" width="240" alt="English settings with separate detection and recognition backends" /> |

[Paper home](docs/screenshots/home-light-en.png) ·
[Paper settings](docs/screenshots/settings-light-en.png) ·
[Graphite result](docs/screenshots/result-dark-en.png) ·
[Settings at 2× font](docs/screenshots/settings-font2-en.png) ·
[Capture details](docs/screenshots/README.md)

## Features

- Camera capture and Android Photo Picker import, with review, rotation, and
  a center-crop preset.
- Single-image OCR and a serial batch queue with explicit start, pause, resume,
  and retry. Cancellation is cooperative between pipeline steps.
- Overlapping detection tiles for long images, with text-region overlays and
  original-block copying.
- Full-text corrections stored separately from immutable OCR blocks.
- Local searchable history, capped at 500 records, with downscaled snapshots.
- TXT and JSON export through Android's document picker; JSON includes original
  blocks and the optional correction.
- Independent detection/recognition backends: CPU, XNNPACK, NNAPI, and AUTO.
  AUTO probes NNAPI → XNNPACK → CPU with warm-up inference.

Inference has no cloud dependency and the app declares no `INTERNET` permission.
Building requires downloading dependencies and models. Explicit export/share
destinations are controlled by Android and the user.

## Quick start

Requirements:

- JDK 17 or later compatible with the Android Gradle Plugin; local builds were
  verified with JDK 21.
- Android SDK Platform 36, NDK `27.0.12077973`, CMake `3.22.1`, and platform-tools
  (`adb`). Configure the SDK through `ANDROID_HOME` or untracked `local.properties`.
- Git LFS for the bundled OCR models. A POSIX shell (bash) or PowerShell 7
  (`pwsh`), `curl`, and `sha256sum` are needed only to download or refresh
  models manually (`tools/download-models.ps1` / `tools/download-models.sh`).
- An **arm64-v8a** or **x86_64** Android device running Android 8.0 / API 26 or
  newer. The app targets API 35 and compiles against API 36.

From the project root:

```powershell
git lfs install
git lfs pull
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug
```

On Linux, use `./gradlew` for the same build tasks. To manually download or
refresh the pinned models instead of using the LFS copies, run
`bash tools/download-models.sh`.

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
On other hosts, use `./gradlew` with the same task names.

Documentation screenshots and the five OCR model/dictionary assets are stored
in Git LFS. Install Git LFS before cloning or run `git lfs pull` in an existing
checkout to retrieve them. The Gradle Wrapper JAR remains a regular Git file.

Open the app and wait for the engine-ready status. Choose one image to review
and recognize, or select multiple images to stage a batch. Start the queue
explicitly. Open a result to inspect detected regions, copy text, or edit the
full-text correction. History is saved locally when enabled in Settings.

The model assets in `app/src/main/assets/models/` are tracked with Git LFS.
`tools/download-models.ps1` and `tools/download-models.sh` can also retrieve the
detector, recognizers, and dictionaries from a SHA-256-pinned Hugging Face
mirror of RapidAI's RapidOCR conversions.
The Latin and CJK-capable recognition bundles share one text detector. Their
coverage and routing behavior are described in the model notes.
These files are bundled in the APK and copied to the app's private model
directory on first use. Existing private model files take precedence, so
reinstalling with `-r` alone does not replace them. See the
[model notes](app/src/main/assets/models/README.md).

## Validation

Build, static analysis, and device tests:

```powershell
.\gradlew.bat assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r io.github.oxygenf2.repidocr_app.test/androidx.test.runner.AndroidJUnitRunner
```

With multiple devices connected, add `-s <serial>` to each `adb` command.
The device suite uses real bundled models and an isolated cache directory for
history fixtures. It covers provider recognition, queue progression and pause,
empty retries, duplicate submissions, cancellation, corrections, and corrupted
history handling. Explicit accelerators may report unavailable on other devices;
AUTO falls back to a supported provider.

`tools/native-image-test.cpp` is a standalone C++17 regression test for pixel
stride, crop sampling, and detector coordinate mapping. Compile and run it with
a suitable host compiler or the Android NDK; do not disable its assertions.

## GitHub releases

The [GitHub Actions workflow](.github/workflows/release.yml) runs only for Git
tags on GitHub-hosted runners. It builds unsigned arm64-v8a and x86_64 APKs,
runs native regressions and lint, then publishes both APKs and their checksum
to a GitHub Release. Users must sign an APK before installing it. See the
[GitHub release setup](docs/github-release.md) for the Android toolchain,
versioning, and validation limits.

## Verification and limitations

This is a beta prerelease. Implemented features and verified device behavior are
recorded separately in the [implementation notes](docs/implementation-notes.md).

On the arm64 verification device, CPU, XNNPACK, NNAPI, and AUTO recognition passed.
The device suite passed all four tests. A known-content 917×2048 image returned all
eight expected lines; observed NNAPI inference was approximately 1.2 seconds,
excluding model loading. This is a single observation, not a general benchmark.
UI checks covered import, batch staging/completion, history reopening, region
copy, draft discard protection, theme/locale switching, and Settings at 2× font
scale. The latest style build passed `assembleDebug lintDebug`.

Validation focus areas going forward include clear real-scene camera accuracy,
permission denial recovery, export-provider write completion, full-text
clipboard readback, TalkBack, process death, and background behavior. Settings
large-font checks do not establish large-font coverage of every screen.

Current simplifications: upright text is assumed, table reconstruction is not
implemented, batch sources are held in memory, and history images are thumbnails.
The app does not provide guaranteed background OCR or durable queue recovery.
The app includes an offline third-party license catalog covering resolved release
and debug dependencies, native runtime notices, and OCR models/dictionary. See
[third-party notices and maintenance](THIRD-PARTY-NOTICES.md).

## F-Droid

The application ID is `io.github.oxygenf2.repidocr_app`. Store metadata
(descriptions, changelogs) lives in
`fastlane/metadata/android/en-US/` and is kept in
sync with each `versionCode`. Source builds can retrieve the OCR models with the
SHA-256-pinned download script; GitHub release CI verifies or downloads them
before building, and the F-Droid recipe uses the same script. The app declares
no INTERNET permission and all inference is offline.

## Project guide

- [AGENTS.md](AGENTS.md): development constraints and verification workflow.
- [Implementation notes](docs/implementation-notes.md): architecture, fixes, and
  detailed verified/pending record.
- [Visual specification](docs/visual-design-spec.md): Field Notes tokens and layout.
- [Interaction specification](docs/interaction-design-spec.md): navigation and
  state-machine contract; browser prototype checks are separate from device checks.
- `app/src/main/java/io/github/oxygenf2/repidocr_app/`: Compose UI, OCR coordination, and data.
- `app/src/main/cpp/`: native preprocessing, DB postprocessing, and CTC decoding.
- `app/src/androidTest/`: actual-model device regressions.
- `docs/screenshots/`: reviewed device captures.

## License

RepidOcr Android's original code and documentation are licensed under the
**GNU Affero General Public License, version 3 only** (`AGPL-3.0-only`). See
[LICENSE](LICENSE) for the complete terms, including the warranty disclaimer.

Third-party components, the Gradle Wrapper, and downloaded OCR models retain
their respective licenses and notices. The project license does not replace
those terms. Full notices are bundled under Settings → Licenses and terms,
including ONNX Runtime's upstream third-party collection. See
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) for scope, provenance, and refresh
commands. Supplying notices does not replace applicable source obligations.
