# RepidOcr Android — OCR models

The `.onnx` models and dictionaries in this folder are tracked with Git LFS.
Run `git lfs pull` after checkout to retrieve them. For a manual refresh, use
`tools/download-models.ps1` on Windows or `tools/download-models.sh` on Linux.
Both scripts fetch the SHA-256-pinned files from the documented source.

| File | Source (RapidAI RapidOCR ONNX conversions) | Size |
|---|---|---|
| `ch_PP-OCRv5_det_mobile.onnx` | `onnx/PP-OCRv5/det/` | ~4.8 MB |
| `ch_PP-OCRv5_rec_mobile.onnx` | `onnx/PP-OCRv5/rec/` | ~16.6 MB |
| `ppocrv5_dict.txt` | `paddle/PP-OCRv5/rec/ch_PP-OCRv5_rec_mobile/` | ~74 KB |
| `latin_PP-OCRv5_rec_mobile.onnx` | `onnx/PP-OCRv5/rec/` | ~7.5 MB |
| `ppocrv5_latin_dict.txt` | `paddle/PP-OCRv5/rec/latin_PP-OCRv5_rec_mobile/` | ~1.6 KB |

The recognizers share one text detector. The Latin model covers French, German,
and related Latin-script languages, including accented characters. The model
named `ch_PP-OCRv5_rec_mobile.onnx` covers Simplified and Traditional Chinese,
English, Japanese, and pinyin. It is the pipeline's base recognizer because the
Latin model cannot emit CJK characters. Pure-Latin lines are re-read with the
Latin model to improve diacritics; CJK and mixed lines retain the base result.
Recognition-bundle selection is not exposed in Settings. Real-scene accuracy
has not been established for every covered language.
The download scripts fetch RapidAI's ONNX conversions from the documented
Hugging Face source, pinned by SHA-256, so manual refreshes are reproducible.

The hosting repository declares Apache License 2.0. The bundled license catalog
includes PaddleOCR and RapidOCR's full licenses, the download sources, and the
pinned SHA-256 hashes of the bundled files. See the root
`THIRD-PARTY-NOTICES.md` and
`../licenses/third-party/catalog.json`. Updated model files require a fresh
provenance check and catalog review.
