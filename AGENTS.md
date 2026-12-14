# RepidOcr Android — Agent Guide

All documentation and code comments are English. UI copy supports German,
English, French, Japanese, Simplified Chinese, and Traditional Chinese,
listed in locale-code order.
English fallback resources live in `res/values/strings.xml`; add new strings
to every supported locale in the same change.

## Layout

- `README.md` — project overview, setup, validation commands, limitations.
- `LICENSE` — GNU AGPL v3 text; original project code and documentation use AGPL-3.0-only.
- `docs/visual-design-spec.md` — Field Notes visual direction (tokens, screens).
- `docs/interaction-design-spec.md` — interaction contract (authoritative for
  navigation, state machines, copy/export/cancel semantics).
- `docs/implementation-notes.md` — architecture, build, verified/pending.
- `docs/screenshots/` — reviewed device captures and style comparisons.
- `app/src/main/cpp/` — native pre/post-processing (C++17, no OpenCV).
- `app/src/main/java/io/github/oxygenf2/repidocr_app/` — Compose UI, OCR engine, data layer.
- `app/src/androidTest/` — real-model device regressions.
- `tools/native-image-test.cpp` — standalone C++17 pixel/geometry regressions.
- `.github/workflows/release.yml` / `tools/ci/` — tag-only unsigned APK builds and GitHub release.
- `docs/github-release.md` — runner and release setup.

## Build

```powershell
git lfs pull                            # first checkout; fetches screenshots/models
.\gradlew.bat assembleDebug lintDebug
.\gradlew.bat installDebug             # with a device attached
```

OCR models and dictionaries are tracked with Git LFS under
`app/src/main/assets/models/`. `git lfs pull` retrieves them after checkout;
the download scripts remain available for manual refreshes. Do not commit model
payloads as regular Git blobs.
Keep the model README, Gradle Wrapper, and reviewed documentation screenshots
versionable. Do not add broad image/JAR exclusions that hide those files.
Store `docs/screenshots/*.png` and OCR model assets through Git LFS. Keep the
Gradle Wrapper JAR in regular Git. Release tags match versionName
without a leading `v`; increment versionCode for installable app updates. The
canonical version lives in `gradle.properties` (`repidocr.versionName` /
`repidocr.versionCode`) — bump both together and keep
`fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` in
sync.

Build requirements: SDK Platform 36, NDK `27.0.12077973`, CMake `3.22.1`, and
a compatible JDK (verified with JDK 21). The app compiles against API 36, targets
35, and supports API 26+ on arm64-v8a and x86_64. SDK paths, credentials, and
generated APKs must remain untracked.

## Verification

Run checks appropriate to the change. Documentation-only updates do not require
rebuilding the app. For application changes, run `assembleDebug lintDebug`;
OCR/coordinator/storage changes should also run the real-model device suite:

```powershell
.\gradlew.bat assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r io.github.oxygenf2.repidocr_app.test/androidx.test.runner.AndroidJUnitRunner
```

Select a device explicitly with `adb -s <serial>` when needed. Tests must use
isolated storage and must not clear or corrupt user history. Compile and run
`tools/native-image-test.cpp` after native pixel/geometry changes; keep assertions
enabled. Existing private model files override bundled assets, so APK replacement
alone does not prove model files were refreshed. Never clear app data just to
replace a model without authorization.

For visual changes, inspect actual device screenshots in both themes and all supported locales.
Check wrapping, contrast, disabled states, scrolling, fixed actions, and system
insets. Use 48dp minimum touch targets; allow controls to grow with font size and
wrap whole options instead of squeezing labels. Check affected pages at large
font scale and restore any device-wide setting changed during verification.
Save selected captures in `docs/screenshots/`; keep raw dumps/logs in temporary
storage. Published device screenshots must use the English app locale and crop
out the top Android status/notification bar. Redact private metadata in published
copies; keep app bars and recognition content intact. Record redaction bounds,
crop bounds, and any resizing in the screenshot documentation. Raw
captures remain temporary. Record device, date, tested scope, and limitations in implementation notes.
Do not treat one Settings large-font check as full native coverage. Keep README
status consistent with the verified/pending record.

## Constraints

- Preserve the AGPL-3.0-only project license and third-party license notices.
  Downloaded models and dependencies retain their own license terms.
- Inference is offline only; never add INTERNET permission or cloud calls.
- `IOcrEngine`-style isolation: UI never touches ORT/Native directly — go
  through `OcrEngine` / `JobCoordinator`.
- Cancellation is cooperative: cancel flags are checked between pipeline
  stages, tiles, and blocks; a running native call is never interrupted. An
  accepted cancellation prevents result publication and history insertion.
- Multi-backend offload: per-stage execution providers (AUTO/CPU/XNNPACK/NNAPI);
  probing must include a warm-up run so lazy NNAPI init fails during probe.
- Serialize inference and backend replacement. Publish job-state snapshots,
  reject duplicate submissions, and dispatch the next queued item only after
  the previous worker completes. Pause must include submitted work before its
  first stage event; background completion must not force result navigation.
- Pixel buffers use ARGB integers (`0xAARRGGBB`). Resizing into a padded canvas
  must use its destination stride. Keep detector alignment, scale ratios, tile
  offsets, crop sampling, and displayed coordinates consistent. Prefer complete
  lines over tile-edge fragments during deduplication.
- Original OCR blocks are immutable; corrections are stored separately and only
  used for full-text copy/export (JSON exports both).
- History read failures keep the previously loaded list; never fake "empty".
- Never overwrite unreadable history with an empty archive. Persist source
  dimensions so original OCR geometry maps to downscaled history snapshots.
- Diagnostics may log dimensions, counts, shapes, and scores, but not recognized
  text, private source URIs, or image content.
- Confirm before destructive actions (delete record, clear history, discard
  edit draft). Theme/locale changes preserve route, drafts, and job state.
- Respect the Field Notes tokens in `ui/theme/Theme.kt`; keep dark/light parity.

## Commit Message Rules

### Commit Authority

- The main agent may create commits at coherent integration checkpoints when
  the included work has been reviewed and appropriately validated.
- First-level and second-level subagents must not run `git commit`, amend
  commits, or otherwise change repository history unless the user or main agent
  gives explicit, task-specific authorization. By default they leave changes in
  the shared worktree and report paths and focused validation to their parent.
- An authorized subagent commit must remain within its assigned write set and
  must be reported to its parent with the commit hash, included paths, and
  validation results. The main agent retains responsibility for integration
  review and later repository-wide commits.

Default to a single-line subject, one blank line, then a flat change list:

```text
feat: publish job-state snapshots and reject duplicate submissions

- Publish job-state snapshots from JobCoordinator for the Compose UI
- Reject duplicate submissions while a job is queued or running
- Dispatch the next queued item only after the previous worker completes
- Store corrections separately from original OCR blocks in history
- Extend device tests for pause, resume, and cancellation coverage
```

Conventions:

1. Use `<type>: <summary>` on the first line. Prefer `feat`, `fix`,
   `refactor`, `docs`, `test`, and `chore`.
2. Write the summary as a concise English imperative phrase that describes the
   core change. Avoid vague titles.
3. Leave one blank line after the subject, then list key changes with `- `.
4. Keep each list item focused on one clear change. Prefer what changed; mention
   scope or impact only when useful.
5. Keep adjacent list items contiguous without blank lines. Add blank lines
   within the body only when they intentionally separate distinct prose or
   change groups.
6. Keep the list flat. Do not nest bullets.
7. Very small commits may use only the subject line. If a commit crosses modules
   or layers, or includes test additions, include the change list.
8. Unless the user explicitly asks otherwise, do not include unrelated
   background or long process notes.
9. For assistant-authored commits, leave one blank line after the body and
   append a `Co-authored-by: <assistant name> <assistant email>` trailer using
   the current platform or project identity convention.
