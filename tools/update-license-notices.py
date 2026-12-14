"""Refresh the offline notice catalog after exportLicenseArtifacts (Python 3.10+).

Network access is confined to this maintenance tool; the app reads bundled files.
Upstream legal documents are preserved verbatim, deduplicated by SHA-256.
"""
import concurrent.futures
import base64
import hashlib
import io
import json
import os
import re
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / "app/src/main/assets/licenses/third-party"
CACHE = ROOT / "app/build/license-sources"
NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def fetch(url):
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=90) as response:
                return response.read()
        except Exception:
            if attempt == 2:
                raise


def document(data):
    digest = hashlib.sha256(data).hexdigest()
    path = "texts/" + digest + ".txt"
    (DEST / path).parent.mkdir(parents=True, exist_ok=True)
    (DEST / path).write_bytes(data)
    return path


def embedded_notices(data, prefix=""):
    result = []
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        for name in sorted(archive.namelist()):
            if name.endswith("/"):
                continue
            base = name.rsplit("/", 1)[-1]
            if re.search(r"(^|[-_.])(licen[sc]e|notice|copyright|copying)([-_.]|$)", base, re.I):
                result.append((prefix + name, archive.read(name)))
            elif name == "classes.jar" or name.startswith("libs/") and name.endswith(".jar"):
                result += embedded_notices(archive.read(name), prefix + name + "!/")
    return result


def pom_licenses(pom):
    licenses = [{"name": n.findtext("m:name", "", NS), "url": n.findtext("m:url", "", NS)}
                for n in pom.findall("m:licenses/m:license", NS)]
    if licenses:
        return licenses
    parent = pom.find("m:parent", NS)
    if parent is not None:
        group = parent.findtext("m:groupId", "", NS)
        name = parent.findtext("m:artifactId", "", NS)
        version = parent.findtext("m:version", "", NS)
        url = "https://repo.maven.apache.org/maven2/" + group.replace(".", "/") + f"/{name}/{version}/{name}-{version}.pom"
        return pom_licenses(ET.fromstring(fetch(url)))
    return []


def artifact(row):
    coordinate = row["coordinate"]
    group, name, version = coordinate.split(":")
    binary = Path(row["file"])
    # Gradle stores the POM beside, rather than inside, the binary hash folder.
    poms = list(binary.parent.parent.glob("*/*.pom"))
    base = ("https://dl.google.com/dl/android/maven2/" if group.startswith("androidx.")
            else "https://repo.maven.apache.org/maven2/")
    stem = base + group.replace(".", "/") + f"/{name}/{version}/{name}-{version}"
    pom = ET.fromstring(poms[0].read_bytes() if poms else fetch(stem + ".pom"))
    licenses = pom_licenses(pom)
    if not licenses:
        raise RuntimeError("Missing POM license: " + coordinate)
    url = stem + "-sources.jar"
    cached = CACHE / (coordinate.replace(":", "_") + ".jar")
    if not cached.exists():
        cached.write_bytes(fetch(url))
    source = cached.read_bytes()
    notices = embedded_notices(binary.read_bytes()) + embedded_notices(source, "sources!/")
    # Preserve unique copyright/license headers from the matching source release,
    # including vendored code that may have a different license from its POM.
    headers = set()
    with zipfile.ZipFile(io.BytesIO(source)) as archive:
        for file in sorted(archive.namelist()):
            if not file.endswith((".java", ".kt", ".cpp", ".h")):
                continue
            text = archive.read(file).decode("utf-8-sig", errors="replace")
            for match in re.finditer(r"/\*.*?\*/|(?m:^//[^\n]*(?:\n//[^\n]*)*)", text, re.S):
                header = match.group(0)
                if re.search(r"copyright|licensed under|redistribution and use", header, re.I):
                    headers.add(header)
    if headers:
        notices.append(("Source copyright and license comments (unique verbatim blocks)",
                        "\n\n".join(sorted(headers)).encode("utf-8")))
    if not notices:
        notices.append(("Published artifact metadata", (
            coordinate + "\n\nPublished license: " + ", ".join(lic["name"] for lic in licenses)
            + "\nSource archive: " + url
            + "\nThis source archive contains no separate license or copyright notices.\n"
        ).encode("utf-8")))
    return {
        "id": coordinate, "name": coordinate, "licenses": licenses,
        "source": url, "sourceSha256": hashlib.sha256(source).hexdigest(),
        "artifactSha256": hashlib.sha256(binary.read_bytes()).hexdigest(),
        "documents": [{"name": name, "path": document(data)} for name, data in notices],
    }


def upstream(identity, name, license_name, urls):
    return {"id": identity, "name": name, "scope": "bundled",
            "licenses": [{"name": license_name}], "source": urls[0],
            "documents": [{"name": url.rsplit("/", 1)[-1], "path": document(fetch(url))} for url in urls]}


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    CACHE.mkdir(parents=True, exist_ok=True)
    rows = json.loads((ROOT / "app/build/reports/licenses/artifacts.json").read_text())
    unique = {r["coordinate"]: r for r in rows}
    entries = []
    errors = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        jobs = {pool.submit(artifact, row): key for key, row in unique.items()}
        for job in concurrent.futures.as_completed(jobs):
            try:
                entries.append(job.result())
            except Exception as error:
                errors.append(f"{jobs[job]}: {error}")
    if errors:
        raise RuntimeError("\n".join(sorted(errors)))
    for entry in entries:
        entry["scope"] = "release, debug" if any(r["coordinate"] == entry["id"] and r["variant"] == "release" for r in rows) else "debug only"
    entries += [
        upstream("onnxruntime-upstream", "ONNX Runtime 1.22.0: license and third-party notices", "MIT and upstream third-party terms", [
            "https://raw.githubusercontent.com/microsoft/onnxruntime/v1.22.0/LICENSE",
            "https://raw.githubusercontent.com/microsoft/onnxruntime/v1.22.0/ThirdPartyNotices.txt"]),
        upstream("paddleocr", "PaddleOCR PP-OCRv5: models and dictionary", "Apache-2.0", [
            "https://raw.githubusercontent.com/PaddlePaddle/PaddleOCR/release/3.0/LICENSE"]),
        upstream("rapidocr", "RapidAI / RapidOCR: model conversion and hosting", "Apache-2.0", [
            "https://raw.githubusercontent.com/RapidAI/RapidOCR/main/LICENSE"]),
    ]
    for coordinate, title, url in [
        ("androidx.camera:camera-core:1.4.1", "libyuv BSD license (native image processing)",
         "https://chromium.googlesource.com/libyuv/libyuv/+/refs/heads/main/LICENSE?format=TEXT"),
        ("androidx.graphics:graphics-path:1.0.1", "Skia BSD license (native path operations)",
         "https://skia.googlesource.com/skia/+/refs/heads/main/LICENSE?format=TEXT"),
    ]:
        entry = next(e for e in entries if e["id"] == coordinate)
        entry["documents"].append({"name": title, "source": url,
                                   "path": document(base64.b64decode(fetch(url)))})
    ort = next(e for e in entries if e["id"] == "com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    ort["documents"] += next(e for e in entries if e["id"] == "onnxruntime-upstream")["documents"]
    # Some source JARs (notably coroutines) omit their repository-level license.
    # Attach the matching upstream license to every artifact in that family.
    for prefix, url in [
        ("org.jetbrains.kotlinx:kotlinx-coroutines-", "https://raw.githubusercontent.com/Kotlin/kotlinx.coroutines/1.9.0/LICENSE.txt"),
        ("org.jetbrains.kotlinx:kotlinx-serialization-", "https://raw.githubusercontent.com/Kotlin/kotlinx.serialization/v1.7.3/LICENSE.txt"),
        ("org.jetbrains.kotlin:kotlin-stdlib:", "https://raw.githubusercontent.com/JetBrains/kotlin/v2.2.20/license/LICENSE.txt"),
    ]:
        path = document(fetch(url))
        for entry in entries:
            if entry["id"].startswith(prefix):
                entry["documents"].append({"name": "Upstream repository license", "path": path, "source": url})
    kotlin = next(e for e in entries if e["id"] == "org.jetbrains.kotlin:kotlin-stdlib:2.2.20")
    for name in ["COPYRIGHT.txt", "third_party/gwt_license.txt", "third_party/guava_license.txt",
                 "third_party/threetenbp_license.txt", "third_party/boost_LICENSE.txt"]:
        url = "https://raw.githubusercontent.com/JetBrains/kotlin/v2.2.20/license/" + name
        kotlin["documents"].append({"name": "Kotlin stdlib: " + name, "source": url,
                                    "path": document(fetch(url))})
    sdk_path = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk_path:
        local = ROOT / "local.properties"
        if local.exists():
            match = re.search(r"(?m)^sdk.dir=(.+)$", local.read_text())
            if match:
                sdk_path = match.group(1).replace("\\:", ":").replace("\\\\", "\\")
    if not sdk_path:
        raise RuntimeError("Set ANDROID_HOME to locate the NDK notice collections")
    ndk = Path(sdk_path) / "ndk/27.0.12077973"
    # NDK notice collections are supplied intact. They cover more than the
    # arm64 libc++ runtime and headers used by this application.
    entries.append({"id": "android-ndk", "name": "Android NDK r27: libc++, runtime and header notices",
                    "scope": "bundled", "licenses": [{"name": "LLVM / Apache-2.0 with LLVM exceptions and upstream terms"}],
                    "source": "https://android.googlesource.com/platform/ndk/+/ndk-r27/",
                    "documents": [{"name": name, "path": document((ndk / name).read_bytes())}
                                  for name in ["NOTICE", "NOTICE.toolchain"]]})
    apache = fetch("https://www.apache.org/licenses/LICENSE-2.0.txt")
    apache_path = document(apache)
    for entry in entries:
        if any("apache" in lic["name"].lower() for lic in entry["licenses"]):
            entry["documents"].append({"name": "Apache License 2.0 (complete text)", "path": apache_path})
    # Verify bundled model files against the pinned SHA-256 hashes recorded at
    # review time (files are RapidAI's ONNX conversions of PaddleOCR models).
    pinned_models = [
        ("ch_PP-OCRv5_det_mobile.onnx", "ch_PP-OCRv5_mobile_det.onnx",
         "4d97c44a20d30a81aad087d6a396b08f786c4635742afc391f6621f5c6ae78ae"),
        ("ch_PP-OCRv5_rec_mobile.onnx", "ch_PP-OCRv5_rec_mobile_infer.onnx",
         "5825fc7ebf84ae7a412be049820b4d86d77620f204a041697b0494669b1742c5"),
        ("ppocrv5_dict.txt", "ppocrv5_dict.txt",
         "d1979e9f794c464c0d2e0b70a7fe14dd978e9dc644c0e71f14158cdf8342af1b"),
        ("latin_PP-OCRv5_rec_mobile.onnx", "latin_PP-OCRv5_rec_mobile_infer.onnx",
         "b20bd37c168a570f583afbc8cd7925603890efbcdc000a59e22c269d160b5f5a"),
        ("ppocrv5_latin_dict.txt", "ppocrv5_latin_dict.txt",
         "3c0a8a79b612653c25f765271714f71281e4e955962c153e272b7b8c1d2b13ff"),
    ]
    # Retain a live license check on the official upstream publication.
    upstream = json.loads(fetch("https://huggingface.co/api/models/PaddlePaddle/PP-OCRv5_mobile_rec_onnx"))
    if "license:apache-2.0" not in upstream.get("tags", []):
        raise RuntimeError("Upstream model license changed; review before updating")
    model_files = []
    for local, remote, expected in pinned_models:
        data = (ROOT / "app/src/main/assets/models" / local).read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        if digest != expected:
            raise RuntimeError("Bundled model differs from the pinned review snapshot: " + local)
        model_files.append({"file": local, "sha256": digest,
                            "source": "https://huggingface.co/ogkalu/ppocr-v5-onnx/resolve/main/" + remote})
    catalog = {"reviewed": "2026-12-13", "artifacts": sorted(entries, key=lambda e: e["id"]),
               "models": model_files,
               "modelLicenseEvidence": {"url": "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_rec_onnx", "license": "Apache License 2.0"}}
    (DEST / "catalog.json").write_text(json.dumps(catalog, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    referenced = {d["path"] for e in entries for d in e["documents"]}
    for file in (DEST / "texts").glob("*.txt"):
        if file.relative_to(DEST).as_posix() not in referenced:
            file.unlink()
    print(f"Catalog: {len(unique)} Maven artifacts, {len(entries)-len(unique)} upstream collections, {len(referenced)} legal texts")


if __name__ == "__main__":
    main()
