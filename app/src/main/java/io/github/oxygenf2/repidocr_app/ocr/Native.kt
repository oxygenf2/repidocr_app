package io.github.oxygenf2.repidocr_app.ocr

/**
 * JNI bridge to the native pre/post-processing library (repidocr.so).
 * All pixel buffers use Bitmap ARGB_8888 `getPixels` layout (0xAARRGGBB ints).
 *
 * See app/src/main/cpp/ for the implementation:
 *  - detPreprocess:  resize to /32-aligned dimensions, NCHW RGB, ImageNet normalization
 *  - detPostprocess: DB mask -> components -> min-area rect -> unclip -> source coords
 *  - recPreprocess:  rotated-rect crop -> h=48 aspect resize -> width-320 gray pad
 *  - recDecode:      greedy CTC against the per-language PP-OCRv5 dictionary
 */
object Native {

    // [0] = network input width, [1] = network input height (after /32 alignment).
    fun detPreprocess(pixels: IntArray, srcW: Int, srcH: Int, limitSide: Int): Pair<FloatArray, IntArray> {
        val dims = IntArray(2)
        val tensor = detPreprocessNative(pixels, srcW, srcH, limitSide, dims)
        return tensor to dims
    }

    // Returns flat boxes, 5 floats per box: cx, cy, w, h, angle (source pixels).
    fun detPostprocess(
        prob: FloatArray, probW: Int, probH: Int,
        srcW: Int, srcH: Int, detW: Int, detH: Int,
        binThresh: Float, boxThresh: Float, unclipRatio: Float,
    ): FloatArray = detPostprocessNative(prob, probW, probH, srcW, srcH, detW, detH, binThresh, boxThresh, unclipRatio)

    // Returns 1x3x48x320 tensor; meta = [0] resized width, [1] crop width.
    fun recPreprocess(pixels: IntArray, srcW: Int, srcH: Int, box: FloatArray): Pair<FloatArray, IntArray> {
        val meta = IntArray(2)
        val tensor = recPreprocessNative(pixels, srcW, srcH, box, meta)
        return tensor to meta
    }

    fun initDict(assetManager: android.content.res.AssetManager, assetPath: String, languageIndex: Int): Boolean =
        initDictNative(assetManager, assetPath, languageIndex)

    fun dictSize(languageIndex: Int): Int = dictSizeNative(languageIndex)

    // UTF-8 bytes; scoreOut[0] receives mean kept-character confidence.
    fun recDecode(probs: FloatArray, steps: Int, classes: Int, validSteps: Int, scoreOut: FloatArray, languageIndex: Int): ByteArray =
        recDecodeNative(probs, steps, classes, validSteps, scoreOut, languageIndex)

    /** Releases all dictionary slots. */
    fun releaseDict() = releaseDictNative()

    @JvmStatic private external fun detPreprocessNative(pixels: IntArray, srcW: Int, srcH: Int, limitSide: Int, outDims: IntArray): FloatArray
    @JvmStatic private external fun detPostprocessNative(prob: FloatArray, probW: Int, probH: Int, srcW: Int, srcH: Int, detW: Int, detH: Int, binThresh: Float, boxThresh: Float, unclipRatio: Float): FloatArray
    @JvmStatic private external fun recPreprocessNative(pixels: IntArray, srcW: Int, srcH: Int, box: FloatArray, outMeta: IntArray): FloatArray
    @JvmStatic private external fun initDictNative(assetManager: android.content.res.AssetManager, assetPath: String, languageIndex: Int): Boolean
    @JvmStatic private external fun recDecodeNative(probs: FloatArray, steps: Int, classes: Int, validSteps: Int, scoreOut: FloatArray, languageIndex: Int): ByteArray
    @JvmStatic private external fun releaseDictNative()
    @JvmStatic private external fun dictSizeNative(languageIndex: Int): Int

    init {
        System.loadLibrary("repidocr")
    }
}
