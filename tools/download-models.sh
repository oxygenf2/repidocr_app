#!/usr/bin/env bash
# Downloads PP-OCRv5 ONNX models + dictionaries into app assets.
# Run from the repo root:  bash tools/download-models.sh [destination]
# Bash port of tools/download-models.ps1 for Linux hosts. The files are RapidAI's
# PP-OCRv5 ONNX conversions of PaddleOCR models, fetched from the documented
# Hugging Face source and pinned by SHA-256 (see the license catalog).
set -euo pipefail

script_dir="$(cd "$(dirname "$0")" && pwd)"
dest="${1:-$script_dir/../app/src/main/assets/models}"
mkdir -p "$dest"

base=https://huggingface.co/ogkalu/ppocr-v5-onnx/resolve/main

download_model() {
  local source="$1" out="$2" expected="$3"
  local file="$dest/$out" actual
  if [ -f "$file" ] && [ "$(sha256sum "$file" | awk '{print $1}')" = "$expected" ]; then
    echo "OK (cached): $out"
    return
  fi
  echo "Downloading $out ..."
  curl --fail --location --retry 3 --output "$file.part" "$base/$source"
  actual="$(sha256sum "$file.part" | awk '{print $1}')"
  if [ "$actual" != "$expected" ]; then
    echo "SHA-256 mismatch for $out: $actual" >&2
    exit 1
  fi
  mv "$file.part" "$file"
  printf 'OK: %s (%s bytes)\n' "$out" "$(wc -c < "$file" | tr -d ' ')"
}

download_model ch_PP-OCRv5_mobile_det.onnx          ch_PP-OCRv5_det_mobile.onnx  4d97c44a20d30a81aad087d6a396b08f786c4635742afc391f6621f5c6ae78ae
download_model ch_PP-OCRv5_rec_mobile_infer.onnx    ch_PP-OCRv5_rec_mobile.onnx  5825fc7ebf84ae7a412be049820b4d86d77620f204a041697b0494669b1742c5
download_model ppocrv5_dict.txt                     ppocrv5_dict.txt             d1979e9f794c464c0d2e0b70a7fe14dd978e9dc644c0e71f14158cdf8342af1b
# Latin recognition bundle: used for per-line mixed-script routing in release builds.
download_model latin_PP-OCRv5_rec_mobile_infer.onnx latin_PP-OCRv5_rec_mobile.onnx b20bd37c168a570f583afbc8cd7925603890efbcdc000a59e22c269d160b5f5a
download_model ppocrv5_latin_dict.txt               ppocrv5_latin_dict.txt       3c0a8a79b612653c25f765271714f71281e4e955962c153e272b7b8c1d2b13ff

echo "Done. Models are bundled via assets and copied to app storage on first launch."
