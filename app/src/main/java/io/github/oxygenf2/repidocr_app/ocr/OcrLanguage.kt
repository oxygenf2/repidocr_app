package io.github.oxygenf2.repidocr_app.ocr

/**
 * Recognition language family. Selects the bundled recognizer + dictionary
 * bundle in [ModelStore]; the text detector is shared. [code] is the stable
 * identifier stored in history records and JSON exports. [nativeIndex] selects
 * the CTC dictionary slot in the native library.
 */
enum class OcrLanguage(val code: String, val nativeIndex: Int) {
    CHINESE("zh", 0),
    LATIN("latin", 1);

    companion object {
        /** Unknown or earlier-format codes fall back to CHINESE, the CJK-capable base recognizer. */
        fun fromCode(code: String?): OcrLanguage =
            entries.firstOrNull { it.code == code } ?: CHINESE
    }
}
