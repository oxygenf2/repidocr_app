// JNI bridge: Kotlin (OCR pipeline) <-> native pre/post-processing.
// Functions are intentionally stateless except for the CTC dictionary.
#include <jni.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <android/log.h>

#include <cstring>
#include <string>
#include <vector>

#include "ctc_decode.hpp"
#include "db_postprocess.hpp"
#include "image_ops.hpp"

#define LOG_TAG "repidocr-native"
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kDetAlign = 32;     // DBNet stride alignment for input size.
constexpr int kRecHeight = 48;    // PP-OCRv5 rec input height.
constexpr int kRecWidth = 320;    // PP-OCRv5 rec input width.

// CTC dictionaries per recognizer bundle; index matches OcrLanguage.nativeIndex
// (0 = Chinese, 1 = Latin). Per-line routing decodes each crop against the
// dictionary of the model that produced its probabilities.
repidocr::Dict g_dicts[2];

inline repidocr::Dict& dictAt(jint langIndex) {
    return g_dicts[langIndex >= 0 && langIndex < 2 ? langIndex : 0];
}

inline bool validLangIndex(jint langIndex) {
    return langIndex >= 0 && langIndex < 2;
}

inline std::vector<uint32_t> pixelsFromJava(JNIEnv* env, jintArray pixels) {
    const jsize length = env->GetArrayLength(pixels);
    std::vector<uint32_t> out(static_cast<size_t>(length));
    env->GetIntArrayRegion(pixels, 0, length, reinterpret_cast<jint*>(out.data()));
    return out;
}

inline void throwIllegal(JNIEnv* env, const char* message) {
    jclass cls = env->FindClass("java/lang/IllegalArgumentException");
    if (cls != nullptr) env->ThrowNew(cls, message);
}

// Resize the source so the long side fits limitSide, then align both sides.
// The full image fills the aligned dimensions, matching postprocess ratios.
void detTargetSize(int srcW, int srcH, int limitSide, int& detW, int& detH, float& ratio) {
    const int longSide = std::max(srcW, srcH);
    ratio = limitSide > 0 && longSide > limitSide
            ? static_cast<float>(limitSide) / longSide
            : 1.0f;
    detW = std::max(kDetAlign, static_cast<int>(std::ceil(srcW * ratio / kDetAlign)) * kDetAlign);
    detH = std::max(kDetAlign, static_cast<int>(std::ceil(srcH * ratio / kDetAlign)) * kDetAlign);
}

} // namespace

extern "C" {

// JNI symbol names follow the package io.github.oxygenf2.repidocr_app.ocr.Native.
// The underscore in the "repidocr_app" package segment is escaped as "_1" per
// the JNI name-mangling rules; do not "fix" it back to a plain underscore.
JNIEXPORT jfloatArray JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_detPreprocessNative(
        JNIEnv* env, jclass, jintArray jPixels, jint srcW, jint srcH,
        jint limitSide, jintArray jOutDims) {
    if (jPixels == nullptr || srcW <= 0 || srcH <= 0) {
        throwIllegal(env, "detPreprocess: invalid input");
        return nullptr;
    }
    const std::vector<uint32_t> pixels = pixelsFromJava(env, jPixels);
    if (pixels.size() != static_cast<size_t>(srcW) * srcH) {
        throwIllegal(env, "detPreprocess: pixel buffer size mismatch");
        return nullptr;
    }

    int detW = 0, detH = 0;
    float ratio = 1.f;
    detTargetSize(srcW, srcH, limitSide, detW, detH, ratio);

    // Resize to the aligned dimensions, then normalize NCHW.
    std::vector<uint32_t> canvas(static_cast<size_t>(detW) * detH, 0xFF000000u);
    repidocr::resizeArgb(pixels.data(), srcW, srcH, canvas.data(), detW, detH);

    jfloatArray out = env->NewFloatArray(3LL * detH * detW);
    if (out == nullptr) return nullptr;
    std::vector<float> tensor(static_cast<size_t>(detW) * detH * 3);
    // PP-OCRv5 detector uses ImageNet RGB normalization. The recognizer has a
    // separate [-1, 1] normalization in recPreprocess below.
    constexpr float mean[3] = {0.485f, 0.456f, 0.406f};
    constexpr float invStd[3] = {1.f / 0.229f, 1.f / 0.224f, 1.f / 0.225f};
    for (int c = 0; c < 3; ++c) {
        const int shift = 16 - 8 * c;
        float* plane = tensor.data() + static_cast<size_t>(c) * detW * detH;
        for (int y = 0; y < detH; ++y) {
            const uint32_t* row = canvas.data() + static_cast<size_t>(y) * detW;
            float* dst = plane + static_cast<size_t>(y) * detW;
            for (int x = 0; x < detW; ++x) {
                const float pixel = static_cast<float>((row[x] >> shift) & 0xFF) / 255.f;
                dst[x] = (pixel - mean[c]) * invStd[c];
            }
        }
    }
    env->SetFloatArrayRegion(out, 0, static_cast<jsize>(tensor.size()), tensor.data());

    const jint dims[2] = {detW, detH};
    env->SetIntArrayRegion(jOutDims, 0, 2, dims);
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_detPostprocessNative(
        JNIEnv* env, jclass, jfloatArray jProb, jint probW, jint probH,
        jint srcW, jint srcH, jint detW, jint detH,
        jfloat binThresh, jfloat boxThresh, jfloat unclipRatio) {
    if (jProb == nullptr || probW <= 0 || probH <= 0) {
        throwIllegal(env, "detPostprocess: invalid prob map");
        return nullptr;
    }
    const jsize len = env->GetArrayLength(jProb);
    if (len < probW * probH) {
        throwIllegal(env, "detPostprocess: prob buffer smaller than map");
        return nullptr;
    }
    std::vector<float> prob(static_cast<size_t>(probW) * probH);
    env->GetFloatArrayRegion(jProb, 0, probW * probH, prob.data());

    const std::vector<float> boxes = repidocr::dbPostprocess(
            prob.data(), probW, probH, srcW, srcH, detW, detH,
            binThresh, boxThresh, unclipRatio);

    jfloatArray out = env->NewFloatArray(static_cast<jsize>(boxes.size()));
    if (out == nullptr || boxes.empty()) return out;
    env->SetFloatArrayRegion(out, 0, static_cast<jsize>(boxes.size()), boxes.data());
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_recPreprocessNative(
        JNIEnv* env, jclass, jintArray jPixels, jint srcW, jint srcH,
        jfloatArray jBox, jintArray jOutMeta) {
    if (jPixels == nullptr || jBox == nullptr || srcW <= 0 || srcH <= 0) {
        throwIllegal(env, "recPreprocess: invalid input");
        return nullptr;
    }
    jfloat box[5];
    env->GetFloatArrayRegion(jBox, 0, 5, box);
    const std::vector<uint32_t> pixels = pixelsFromJava(env, jPixels);
    if (pixels.size() != static_cast<size_t>(srcW) * srcH) {
        throwIllegal(env, "recPreprocess: pixel buffer size mismatch");
        return nullptr;
    }

    repidocr::RotatedRect rect{box[0], box[1], box[2], box[3], box[4]};
    int cropW = std::max(4, static_cast<int>(std::round(rect.w)));
    int cropH = std::max(4, static_cast<int>(std::round(rect.h)));
    cropW = std::min(cropW, 2048);
    cropH = std::min(cropH, 256);
    std::vector<uint32_t> cropped(static_cast<size_t>(cropW) * cropH, 0xFF000000u);
    repidocr::cropRotatedRect(pixels.data(), srcW, srcH, rect,
                              cropped.data(), cropW, cropH);

    // PP rec preprocessing: resize to height 48 preserving aspect, clamp width
    // to 320, right-pad with the 127.5 gray value (normalizes to 0).
    int resizedW = static_cast<int>(std::round(
            static_cast<float>(cropW) * kRecHeight / cropH));
    resizedW = std::clamp(resizedW, 1, kRecWidth);
    std::vector<uint32_t> resized(static_cast<size_t>(kRecWidth) * kRecHeight, 0xFF7F7F7Fu);
    repidocr::resizeArgb(cropped.data(), cropW, cropH, resized.data(), resizedW, kRecHeight, kRecWidth);

    jfloatArray out = env->NewFloatArray(3LL * kRecHeight * kRecWidth);
    if (out == nullptr) return nullptr;
    std::vector<float> tensor(static_cast<size_t>(kRecWidth) * kRecHeight * 3);
    const float scale = 1.f / 127.5f;
    for (int c = 0; c < 3; ++c) {
        const int shift = 16 - 8 * c;
        float* plane = tensor.data() + static_cast<size_t>(c) * kRecHeight * kRecWidth;
        for (int y = 0; y < kRecHeight; ++y) {
            const uint32_t* row = resized.data() + static_cast<size_t>(y) * kRecWidth;
            float* dst = plane + static_cast<size_t>(y) * kRecWidth;
            for (int x = 0; x < kRecWidth; ++x) {
                dst[x] = (static_cast<float>((row[x] >> shift) & 0xFF) - 127.5f) * scale;
            }
        }
    }
    env->SetFloatArrayRegion(out, 0, static_cast<jsize>(tensor.size()), tensor.data());

    // outMeta: [0] = resized width (for limiting decode steps), [1] = crop width.
    const jint meta[2] = {resizedW, cropW};
    env->SetIntArrayRegion(jOutMeta, 0, 2, meta);
    return out;
}

JNIEXPORT jboolean JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_initDictNative(JNIEnv* env, jclass, jobject jAssetManager,
                                          jstring jAssetPath, jint langIndex) {
    if (jAssetManager == nullptr || jAssetPath == nullptr || !validLangIndex(langIndex)) {
        return JNI_FALSE;
    }
    AAssetManager* mgr = AAssetManager_fromJava(env, jAssetManager);
    if (mgr == nullptr) return JNI_FALSE;
    const char* path = env->GetStringUTFChars(jAssetPath, nullptr);
    if (path == nullptr) return JNI_FALSE;
    const bool ok = dictAt(langIndex).loadFromAsset(mgr, path);
    if (!ok) LOGW("dict load failed: %s", path);
    env->ReleaseStringUTFChars(jAssetPath, path);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_releaseDictNative(JNIEnv*, jclass) {
    for (auto& dict : g_dicts) dict.clear();
}

JNIEXPORT jint JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_dictSizeNative(JNIEnv*, jclass, jint langIndex) {
    if (!validLangIndex(langIndex)) return 0;
    return static_cast<jint>(dictAt(langIndex).size());
}

// Returns UTF-8 text bytes (decoded with String(bytes, UTF_8) on the Kotlin side,
// avoiding NewStringUTF's modified-UTF-8 limitations for rare characters).
// outScore receives the mean confidence of kept characters.
JNIEXPORT jbyteArray JNICALL
Java_io_github_oxygenf2_repidocr_1app_ocr_Native_recDecodeNative(
        JNIEnv* env, jclass, jfloatArray jProbs, jint steps, jint classes,
        jint validSteps, jfloatArray jOutScore, jint langIndex) {
    if (jProbs == nullptr || steps <= 0 || classes <= 0 || !validLangIndex(langIndex)) {
        throwIllegal(env, "recDecode: invalid probs");
        return nullptr;
    }
    std::vector<float> probs(static_cast<size_t>(steps) * classes);
    env->GetFloatArrayRegion(jProbs, 0, steps * classes, probs.data());
    std::string text;
    const float score = dictAt(langIndex).decode(probs.data(), steps, classes, validSteps, text);
    jbyteArray out = env->NewByteArray(static_cast<jsize>(text.size()));
    if (out != nullptr && !text.empty()) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(text.size()),
                                reinterpret_cast<const jbyte*>(text.data()));
    }
    if (jOutScore != nullptr && env->GetArrayLength(jOutScore) > 0) {
        const jfloat s = score;
        env->SetFloatArrayRegion(jOutScore, 0, 1, &s);
    }
    return out;
}

} // extern "C"
