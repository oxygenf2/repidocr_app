package io.github.oxygenf2.repidocr_app.ocr

/** A text line found by detection, in original-image pixel coordinates. */
data class DetRect(val cx: Float, val cy: Float, val w: Float, val h: Float, val angle: Float) {
    fun toFloatArray() = floatArrayOf(cx, cy, w, h, angle)
}

/** One recognized text block: original OCR text + geometry + confidence. */
data class OcrBlock(
    val text: String,
    val rect: DetRect,
    val score: Float,
    /** Language bundle that decoded this line (differs per line under routing). */
    val language: OcrLanguage = OcrLanguage.CHINESE,
)

/** Origin of a source image; drives history filtering. */
enum class SourceOrigin { CAMERA, IMPORT }

/**
 * A recognized document. Original OCR blocks are immutable; a manual
 * correction is stored separately and only used for full-text operations.
 */
data class OcrResult(
    val id: String,
    val sourceName: String,
    val origin: SourceOrigin,
    val createdAt: Long,
    val blocks: List<OcrBlock>,
    val override: String? = null,
    val saved: Boolean = false,
    /** Language bundle used by the recognizer that produced the blocks. */
    val language: OcrLanguage = OcrLanguage.CHINESE,
) {
    val fullText: String get() = override ?: blocks.joinToString("\n\n") { it.text }
    val charCount: Int get() = fullText.length
}

/** A source image entering the pipeline (already rotation-normalized). */
data class SourceImage(
    val uid: String,
    val name: String,
    val origin: SourceOrigin,
    val pixels: IntArray,
    val width: Int,
    val height: Int,
) {
    override fun equals(other: Any?) = other is SourceImage && other.uid == uid
    override fun hashCode() = uid.hashCode()
}
