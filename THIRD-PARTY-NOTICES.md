# Third-party licenses and notices

RepidOcr Android's original code and documentation are AGPL-3.0-only. Third-party
code, models, dictionaries, and build tools retain their own terms. The app's
**Settings → Licenses and terms → Read third-party licenses** catalog includes
the complete bundled legal documents and can be read without network access.

The versioned catalog is
[`app/src/main/assets/licenses/third-party/catalog.json`](app/src/main/assets/licenses/third-party/catalog.json).
It records resolved Maven coordinates, release/debug scope, binary and source
SHA-256 hashes, source locations, and references to deduplicated legal texts in
the adjacent `texts/` directory. Those files are upstream legal material and
retain their original terms; the project license does not replace them.

## Included material

- All 97 resolved release runtime binary dependencies and 3 additional debug
  dependencies, including AndroidX/Compose/CameraX, Kotlin and kotlinx libraries,
  Okio, Guava's ListenableFuture, Auto Value annotations, JetBrains annotations,
  and ONNX Runtime Android 1.22.0. Metadata-only BOMs and dependency constraints
  do not contribute binary code.
- License and NOTICE files extracted from the matching binary and source
  archives, plus unique copyright/license comment blocks from their sources.
  Apache-2.0 is included in full for applicable components. Empty compatibility
  artifacts are identified by their published metadata and license.
- ONNX Runtime 1.22.0's MIT license and complete upstream `ThirdPartyNotices.txt`,
  including notices for its incorporated libraries. This upstream collection
  covers multiple platforms/providers; inclusion does not mean every listed
  component ships in this arm64 Android build.
- Android NDK r27's complete `NOTICE` and `NOTICE.toolchain` collections for
  native headers, libc++, libc++abi, compiler runtime, and related upstream
  components. These collections also cover tools and other target platforms.
- PaddleOCR and RapidOCR license texts for the PP-OCRv5 detector, recognizer, and
  character dictionary. The catalog records pinned SHA-256 hashes of the bundled
  files. The models are RapidAI's ONNX conversions of PaddleOCR's PP-OCRv5
  release, distributed under **Apache License 2.0**; conversion by RapidAI is
  separate from the original PaddleOCR authorship. The full license
  texts preserve their upstream copyright statements.

## Model provenance

Downloads fetch RapidAI's ONNX conversions from Hugging Face and are
pinned by SHA-256; the hashes are recorded in the catalog. License evidence was
checked in December 2026:

- <https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_rec_onnx>
- <https://github.com/PaddlePaddle/PaddleOCR/tree/release/3.0>
- <https://github.com/RapidAI/RapidOCR>

The app does not embed PaddlePaddle's inference runtime or RapidOCR's Python
runtime. It uses ONNX Runtime with the downloaded models and dictionary.

## Maintenance and verification

With Python 3.10+ and the configured Android SDK/NDK installed:

PowerShell:

```powershell
.\gradlew.bat :app:exportLicenseArtifacts
python -X utf8 tools/update-license-notices.py
.\gradlew.bat assembleDebug lintDebug
```

bash:

```bash
./gradlew :app:exportLicenseArtifacts
PYTHONUTF8=1 python tools/update-license-notices.py
./gradlew assembleDebug lintDebug
```

The maintenance script downloads matching source archives and upstream legal
documents; review the resulting diff. Normal application builds read the
versioned catalog and do not download license documents. `verifyLicenseCatalog`
runs before building and rejects missing dependency entries, missing legal
documents, and changed document hashes. Refresh and review the catalog when
changing dependencies, NDK, or models. The catalog covers distributed runtime
material; it is not an inventory of all developer-machine software, test tools,
or CI image packages. Supplying notices does not replace source-distribution
obligations imposed by applicable licenses.

## Repository build tooling

The checked-in Gradle Wrapper is from Gradle 8.14.3 and is Apache-2.0 licensed.
Its embedded license is preserved in `licenses/gradle/`. The downloaded full
Gradle distribution and Android SDK build tools are not bundled in the APK;
their distributions supply their own third-party notices.
