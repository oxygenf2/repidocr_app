# RepidOcr Android — Implementation Notes

Kotlin + C++/JNI + ONNX Runtime · 2026-12-15 · canonical release version lives
in `gradle.properties` (`repidocr.versionName` / `repidocr.versionCode`)

Original project code and documentation are licensed under AGPL-3.0-only;
the complete GNU AGPL v3 text is in the root `LICENSE` file. Third-party
components and downloaded models retain their separate terms. The offline
third-party catalog, source evidence, and refresh workflow are documented in
`THIRD-PARTY-NOTICES.md`.

## Architecture

```
app/src/main/
├── cpp/                                C++17 (CMake, no OpenCV)
│   ├── repidocr_native.cpp             JNI bridge (stateless except dict)
│   ├── image_ops.hpp                   bilinear resize, rotated-rect crop
│   ├── db_postprocess.hpp              mask -> components -> hull -> min-area
│   │                                   rect (rotating calipers) -> unclip
│   └── ctc_decode.hpp                  dict loading + greedy CTC decode
├── java/io/github/oxygenf2/repidocr_app/
│   ├── ocr/
│   │   ├── Native.kt                   JNI surface (det/rec pre-post, decode)
│   │   ├── OcrEngine.kt                ORT sessions, backend probe/fallback,
│   │   │                               serial pipeline, cancel between stages
│   │   ├── JobCoordinator.kt           single flow + batch queue state machine
│   │   ├── ModelStore.kt               assets/filesDir model loading, per-
│   │   │                               language recognizer bundles (ch + latin)
│   │   ├── OcrLanguage.kt              recognition language family (zh/latin)
│   │   └── Backend.kt / Models.kt      enums + result models
│   ├── data/                           DataStore settings, JSON history (500 cap)
│   └── ui/                             Compose UI per Field Notes design
└── res/                                values/ (English fallback) + values-de/,
                                        values-fr/, values-ja/, values-zh/
                                        (zh-Hans), and values-b+zh+Hant/
                                        (zh-Hant) locale directories
```

## Multi-backend offload

- Backends: `AUTO / CPU / XNNPACK / NNAPI` per stage (`detBackend`, `recBackend`
  in settings — detection and recognition can offload independently).
- Execution providers come from `onnxruntime-android` (NNAPI + XNNPACK EPs are
  compiled in). `AUTO` probes NNAPI → XNNPACK → CPU; probing creates the session
  AND runs a warm-up inference so lazy NNAPI compilation fails during probe,
  not mid-job. Failures fall back and the effective backend is surfaced in
  Settings and on Home.
- C++ handles all pixel work; ORT Java API runs the graphs. This split keeps the
  native layer buildable without vendoring the ORT C API.

## Cancellation semantics

`AtomicBoolean` cancel flag checked between stages. An in-flight native/ORT call
always finishes; the coordinator maps `cancelRequested + finished` to `CANCELED`
and never publishes or saves a result in that case (interaction spec section 5).

## Build & run

```powershell
git lfs pull                            # fetch screenshots and OCR models
.\gradlew assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Models are bundled in assets and copied to `filesDir/models` on first launch;
`filesDir/models` wins over assets so files can be replaced without a new APK.

## Recognition languages

Two recognizer bundles ship in assets; the text detector is shared:

- **Chinese (`OcrLanguage.CHINESE` / code `zh`; engine default)** — PP-OCRv5 ch
  mobile recognizer + `ppocrv5_dict.txt` (18,383 entries). Covers
  Simplified/Traditional Chinese, English, Japanese, and pinyin.
- **Latin (`OcrLanguage.LATIN` / code `latin`)** — PP-OCRv5 latin mobile
  recognizer + `ppocrv5_latin_dict.txt` (502 entries). Covers French, German,
  and related Latin-script languages, including characters with accents.

Language selection is engine-level: `OcrEngine.ensureLoaded` takes an
`OcrLanguage` parameter (default `CHINESE`) as the base bundle, and a Settings
UI for it is not implemented yet. The first recognition per load validates the
PaddleOCR charset convention (`classes == dict lines + 2`) and fails loudly
instead of silently dropping characters.

**Per-line Latin routing (automatic).** When the base bundle is Chinese, the
Latin recognizer is loaded as a secondary bundle and every line whose base
decode contains no CJK and at least two Latin letters is re-recognized against
it. The rerun wins when its text is non-empty and its score is within a 0.1
tolerance of the base score; CJK and mixed CJK+Latin lines always keep the
base result (the Latin bundle cannot emit CJK). Rationale: the Chinese charset
lacks some accented characters and substitutes plain Latin sequences for them
(see the verification record), while recognizer confidence does not
discriminate scripts. The routing trigger is script composition, not
confidence. A missing Latin bundle degrades gracefully to single-model
behavior. Reverse routing (Latin base → Chinese rerun for CJK lines) is not
implemented: the Latin bundle decodes Chinese lines to empty text, which
cannot be classified by composition.

## Verification record (2026-12-13)

Build and analysis:
- `assembleDebug`, `assembleDebugAndroidTest`, and `lintDebug` succeed with
  NDK 27 / arm64-v8a. Lint reports dependency/target SDK freshness warnings,
  but no errors.
- Standalone C++ regression executable passed on the phone for strided right
  padding, capped rotated-crop sampling, and detector coordinate mapping.
- No `INTERNET` permission is declared; model inference remains on-device.

Real device: an arm64 test device, Android 16, display 1080×2412:
- PP-OCRv5 recognition passed using explicit CPU, XNNPACK, NNAPI, and AUTO
  providers. AUTO resolved to NNAPI on this device. A long test image mixing
  Latin and CJK lines produced four expected lines, including a short padded
  line and text in the bottom detector tile.
- Instrumentation suite passed: both actual-model/provider recognition and
  queue/history coverage (`OK (2 tests)`). Queue coverage includes pause and
  resume, empty outcome and retry, no forced navigation on batch completion,
  duplicate single-job rejection, cancellation with no history write, immutable
  original blocks under correction, source-dimension persistence, and
  propagation of corrupted-history read/write errors.

Latin recognizer checks (same test device):
- `latin_PP-OCRv5_rec_mobile.onnx` (7.5 MB) + `ppocrv5_latin_dict.txt` (502
  entries) bundled; SHA-256 pinned in the license catalog.
- `latinRecognizerBundle` passed (`OK (3 tests)` overall): rendered
  Latin-script sample lines (including accented characters) recognized through
  the Latin bundle on CPU; `OcrResult.language` reported `latin`; the
  dict/classes validation accepted 502 + 2 = 504 classes.
- Rendered-font sample only; real-scene Latin-script photo accuracy is
  untested. Recognition-bundle selection is not exposed in Settings.

Mixed-script routing probe (`mixedScriptRoutingProbe`, same device):
- One 917×2048 image with five rendered lines (three Latin-script lines, one
  with accented characters, one CJK line, one mixed CJK+Latin line) recognized
  by both bundles; det boxes are identical across runs, blocks paired by line
  position.
- The Chinese bundle reads the Latin-script lines with high confidence
  (0.966–1.000, comparable to the Latin bundle's 0.980–1.000). Its error mode
  is substitution, not omission: some accented characters become plain Latin
  sequences (line length 19 vs the canonical 18), while other accents decode
  canonically.
- The Latin bundle decodes Chinese lines to empty text (filtered out) and
  drops CJK characters from mixed lines (18 vs 20 chars); it never emits CJK.
- Consequence: recognizer confidence is NOT a reliable routing signal;
  script composition of the Chinese-bundle output is (no CJK + Latin-letter
  majority → candidate for a Latin re-run). A per-line dual-run design would
  fix the accented-character substitutions on pure-Latin lines; mixed
  CJK+Latin lines must keep the Chinese result.

Per-line routing checks (same test device):
- Native CTC dictionaries use two slots indexed by `OcrLanguage.nativeIndex`
  (`initDict`/`dictSize`/`recDecode` take the language index). Both rec bundles
  share the detector; the secondary (Latin) session builds only when the base
  bundle is Chinese and degrades gracefully when unavailable.
- `perLineLatinRouting` passed: pure-Latin lines carry
  `OcrLanguage.LATIN` with canonical diacritics; Chinese and mixed lines keep
  the base result and `OcrLanguage.CHINESE`; document language stays `zh`.
- Full suite `OK (4 tests)` in 13 s (CPU/XNNPACK/NNAPI/AUTO all build det +
  both recognizers; `AUTO` resolved to NNAPI). A full-suite run immediately
  after a fresh APK install can take 771 s due to one-off NNAPI compilation
  caching for the secondary recognition bundle; reruns complete in seconds.
  Revisit if slow loads reproduce on a fresh install.
- Remaining limitation: inside mixed CJK+Latin lines, base substitutions for
  accented characters still apply by design.
- UI smoke test passed for Photo Picker single-image import → review →
  recognition → result; detector outlines covered all visible test lines.
- Batch screen single-image import staged a Waiting item; explicit Start
  reached Done and kept the user on the queue; Open Result worked.
- Restarting the installed APK loaded existing history on Home. Opening the
  most recent record kept outlines aligned on the downscaled snapshot. Tapping
  its first region copied the full original line, verified by pasting into the
  editor.
  System Back prompted before discarding the changed draft; the test draft was
  discarded without changing the saved record.
- Light theme, English locale, Settings navigation, camera preview, shutter,
  and capture flow were exercised. Camera preview was dark in the observed
  setup; this does not establish camera text accuracy.
- TXT/JSON export chooser opened. File write completion was not verified because
  the device's file manager displayed a first-run policy prompt; Back canceled
  safely and retained the result.

UI localization checks (same test device):
- The interface supports German, English, French, Japanese, Simplified Chinese,
  and Traditional Chinese, plus Follow device. Language choices persist through
  AppCompat locale mapping and Android 13+ `localeConfig` declarations.
- Settings language switching was exercised on-device for four locales
  (Traditional Chinese, French, German, and Japanese), chosen to cover distinct
  scripts and label lengths. The seven language controls wrapped into two rows
  at the default font scale; localized headings, backend controls, and long
  explanatory text remained readable.
- The longest-label locale (German) was additionally checked at 2× font scale
  as a wrapping stress case. Controls wrapped and the page remained
  scrollable; the device font scale was restored to 1.0 and the app language
  to its previous setting after verification.
- Resource-key parity was checked for the German, French, Japanese, Simplified
  Chinese, and Traditional Chinese files; the only omitted key is the
  intentionally non-translated `app_name`.
- This is Settings-focused locale coverage. Full workflow, accessibility, and
  large-font coverage in every locale remain pending.

Settings presentation (same test device):
- Explicit locale choices follow locale-code order after Follow device:
  German, English, French, Japanese, Simplified Chinese, and Traditional Chinese.
- English Settings captures cover Paper and Graphite themes and 2× font scale,
  including the scrolled state.
- Restored the device font scale to 1.0 after capture.

Still pending: a legible real-scene camera accuracy sample, permission-denial
recovery, export provider write completion, full-text clipboard readback,
TalkBack, process death/background behavior, and 2× font scaling coverage across
the full app. The Settings and Licenses and terms / Third-party licenses screens
were checked at 2×; this is not a full-app accessibility review. The Latin
recognizer bundle still needs a real-scene accuracy sample and a Settings
control for the recognition language.

## F-Droid package rename (2026-12-15)

The application ID and namespace are `io.github.oxygenf2.repidocr_app` for
F-Droid publication. Scope:

- Kotlin sources, `androidTest`, namespace/applicationId, and the ProGuard JNI
  keep rule moved to the new package.
- JNI entry points use the mangled form
  `Java_io_github_oxygenf2_repidocr_1app_ocr_Native_*`; the underscore in the
  `repidocr_app` package segment is escaped as `_1` per JNI name-mangling
  rules.
- `tools/download-models.sh` provides Linux bash usage equivalent to
  `tools/download-models.ps1`; GitHub release CI verifies or downloads the
  same SHA-256-pinned assets before building. OCR models and dictionaries are
  tracked with Git LFS alongside the reviewed screenshots.
- Fastlane store metadata lives under `fastlane/metadata/android/en-US/`
  (title, descriptions, changelogs keyed by `versionCode`; `en-US` is
  fdroidserver's fallback locale and the metadata directory must be a locale
  code, not the application ID); keep it in sync with future `versionCode`
  bumps. Three English phone screenshots are copied from the reviewed device
  captures in `docs/screenshots/` to `images/phoneScreenshots/`; their
  documented 1080×2232 crops remove the system status bar and bottom system
  gesture-navigation area. Published copies redact test timestamps and source
  filenames as documented in `docs/screenshots/README.md`. A standalone store
  icon is not included.
- Missing-model guidance in strings and `ModelStore` mentions both download
  scripts across all locales.

Verification (2026-12-15): `assembleDebug`, `assembleDebugAndroidTest`, and
`lintDebug` succeed. On a fresh arm64 device (Android 16), install and the full
instrumentation suite passed (`OK (4 tests)`), confirming the renamed JNI
symbols resolve at runtime and real-model recognition, Latin routing, and
queue/history coverage still work. F-Droid metadata completeness and the
actual F-Droid buildserver run remain pending external submission.

## Known v1 simplifications

- History persistence is JSON-file based (cap 500) rather than Room; snapshots
  are downscaled PNGs in `filesDir/history/`.
- No orientation classifier (PP-LCNet textline cls) — upright text assumed.
- Table tab always shows the localized "no table" state (no table reconstruction).
- Batch keeps downscaled pixel buffers in memory (≤2048 px side per image).

## OCR input regression and fixes

A known-content 917×2048 test image exposed a native destination-stride error.
Detection resized to a 917-pixel row but subsequently read it as a 928-pixel
aligned row; recognition similarly wrote short lines with a packed stride into
a width-320 canvas. Both paths corrupted the model input before inference.

Detection resizes the complete tile to aligned network dimensions so the
postprocessor's source/network ratios agree. Recognition passes an explicit
destination stride and preserves the gray padding. Capped crop dimensions
sample the entire rectangle. Long images use overlapping 960-pixel tiles
(192-pixel overlap), eight-connected masks, and area-prioritized deduplication
so a complete line wins over a fragment clipped by a tile edge.

A known-content test image returned all eight expected lines (two scripts,
mixed-script lines, and a bottom digit row). Observed NNAPI inference was
approximately 1.2 seconds from prepare to last decoded block; this excludes
model loading and is a single-sample observation, not a benchmark. Diagnostic
logs retain counts, shapes, coordinates, and scores without recognized text.

Queue terminal states publish snapshots and schedule the next item after
the prior worker completes. Pause accounts for submitted workers before their
first stage event. Backend replacement shares the inference semaphore, and
theme/language/history changes do not trigger backend reloads. History read
failures propagate rather than masquerading as an empty archive or overwriting
unreadable records. History entries retain source dimensions for overlays
on downscaled snapshots.

Re-run device tests:

```powershell
.\gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r io.github.oxygenf2.repidocr_app.test/androidx.test.runner.AndroidJUnitRunner
```

The instrumentation suite uses an isolated cache directory for its history
fixtures and leaves the user's history intact. `tools/native-image-test.cpp`
can be built with a C++17 compiler for the native pixel regressions.

## Visual polish (2026-12-13)

Device screenshots exposed squeezed NNAPI labels, oversized control line
heights, an enabled-looking disabled Apply button, and clipped Home history.
Settings uses wrapping option groups with 48dp minimum touch targets,
localized detection/recognition headings, short provider labels, and explicit
control line heights. Theme labels remain compact across translations. Disabled
buttons use a muted fill and label; shared action buttons can grow with text.
Home content scrolls above the fixed navigation, uses a shorter illustration,
and normalizes whitespace in history summaries. Result headings and status
badges wrap as whole elements; long app-bar filenames use an ellipsis.

The APK with these changes passed `assembleDebug lintDebug` and was installed
on the test device.
Settings was reviewed in Paper/Graphite with localized interface text in
multiple scripts. At system font scale 2.0, backend options wrapped as whole
controls and the Apply button
remained reachable by scrolling. The Licenses and terms and Third-party licenses
pages also retained readable wrapping and navigation at 2×. System font scale
was restored to 1.0, theme to System, and app language to its previous setting.
Home's two recent entries were reachable above the fixed bottom navigation.
Published device captures and the device gallery are in `docs/screenshots/`.
The published set uses English with the top 120-pixel Android status
bar and bottom 60-pixel gesture area removed (1080×2412 input, 1080×2232 output).
See `docs/screenshots/README.md` for redaction bounds, crop bounds, gallery scaling,
and capture scope. Documentation and source comments are English; all supported
locale resources and OCR test data are maintained together.
