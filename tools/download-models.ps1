# Downloads PP-OCRv5 ONNX models + dictionaries into app assets.
# Run from the repo root:  pwsh -File tools/download-models.ps1
# The files are RapidAI's PP-OCRv5 ONNX conversions of PaddleOCR models,
# fetched from the documented Hugging Face source and pinned by SHA-256
# (see the license catalog).
$ErrorActionPreference = "Stop"

$dest = Join-Path $PSScriptRoot "..\app\src\main\assets\models"
New-Item -ItemType Directory -Force -Path $dest | Out-Null

$base = "https://huggingface.co/ogkalu/ppocr-v5-onnx/resolve/main"
$files = @(
    @{ Url = "$base/ch_PP-OCRv5_mobile_det.onnx";          Out = "ch_PP-OCRv5_det_mobile.onnx";   Sha256 = "4d97c44a20d30a81aad087d6a396b08f786c4635742afc391f6621f5c6ae78ae" },
    @{ Url = "$base/ch_PP-OCRv5_rec_mobile_infer.onnx";    Out = "ch_PP-OCRv5_rec_mobile.onnx";   Sha256 = "5825fc7ebf84ae7a412be049820b4d86d77620f204a041697b0494669b1742c5" },
    @{ Url = "$base/ppocrv5_dict.txt";                     Out = "ppocrv5_dict.txt";              Sha256 = "d1979e9f794c464c0d2e0b70a7fe14dd978e9dc644c0e71f14158cdf8342af1b" },
    # Latin recognition bundle: used for per-line mixed-script routing in release builds.
    @{ Url = "$base/latin_PP-OCRv5_rec_mobile_infer.onnx"; Out = "latin_PP-OCRv5_rec_mobile.onnx"; Sha256 = "b20bd37c168a570f583afbc8cd7925603890efbcdc000a59e22c269d160b5f5a" },
    @{ Url = "$base/ppocrv5_latin_dict.txt";               Out = "ppocrv5_latin_dict.txt";        Sha256 = "3c0a8a79b612653c25f765271714f71281e4e955962c153e272b7b8c1d2b13ff" }
)

foreach ($f in $files) {
    $out = Join-Path $dest $f.Out
    if ((Test-Path $out) -and ((Get-FileHash $out -Algorithm SHA256).Hash.ToLower() -eq $f.Sha256)) {
        Write-Host "OK (cached): $($f.Out)"
        continue
    }
    Write-Host "Downloading $($f.Out) ..."
    Invoke-WebRequest -Uri $f.Url -OutFile $out
    $hash = (Get-FileHash $out -Algorithm SHA256).Hash.ToLower()
    if ($hash -ne $f.Sha256) { throw "SHA-256 mismatch for $($f.Out): $hash" }
    Write-Host ("OK: {0} ({1:N0} bytes)" -f $f.Out, (Get-Item $out).Length)
}

Write-Host "Done. Models are bundled via assets and copied to app storage on first launch."
