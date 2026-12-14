package io.github.oxygenf2.repidocr_app.ocr

import android.content.Context
import java.io.File

/**
 * Locates OCR model files. Search order:
 *  1. filesDir/models/  (user-provided or future in-app update path)
 *  2. assets/models/    (bundled in the APK)
 *
 * Bundled assets are copied to filesDir once, so later updates can replace
 * files without shipping a new APK. Missing models surface as
 * [ModelStore.MissingModelsException] and must never trigger a silent download.
 *
 * Two recognition bundles ship in assets: Chinese (PP-OCRv5 ch; base recognizer) and
 * Latin (PP-OCRv5 latin; covers French, German, and related scripts). The
 * text detector is shared by both languages.
 */
class ModelStore(private val context: Context) {

    data class ModelBundle(
        val detFile: File,
        val recFile: File,
        val dictFile: File,
        /** Asset path of the dictionary, used by [OcrEngine] to init the CTC dict. */
        val dictAsset: String,
        val language: OcrLanguage,
    )

    class MissingModelsException : Exception(
        "PP-OCRv5 ONNX models are missing. Reinstall the app to restore the bundled models."
    )

    companion object {
        const val DET_ASSET = "models/ch_PP-OCRv5_det_mobile.onnx"
        const val REC_ASSET = "models/ch_PP-OCRv5_rec_mobile.onnx"
        const val DICT_ASSET = "models/ppocrv5_dict.txt"
        const val LATIN_REC_ASSET = "models/latin_PP-OCRv5_rec_mobile.onnx"
        const val LATIN_DICT_ASSET = "models/ppocrv5_latin_dict.txt"
        private const val MODELS_DIR = "models"

        const val DET_FILE_NAME = "ch_PP-OCRv5_det_mobile.onnx"
        const val REC_FILE_NAME = "ch_PP-OCRv5_rec_mobile.onnx"
        const val DICT_FILE_NAME = "ppocrv5_dict.txt"
        const val LATIN_REC_FILE_NAME = "latin_PP-OCRv5_rec_mobile.onnx"
        const val LATIN_DICT_FILE_NAME = "ppocrv5_latin_dict.txt"

        fun recAsset(language: OcrLanguage): String = when (language) {
            OcrLanguage.CHINESE -> REC_ASSET
            OcrLanguage.LATIN -> LATIN_REC_ASSET
        }

        fun recFileName(language: OcrLanguage): String = when (language) {
            OcrLanguage.CHINESE -> REC_FILE_NAME
            OcrLanguage.LATIN -> LATIN_REC_FILE_NAME
        }

        fun dictAsset(language: OcrLanguage): String = when (language) {
            OcrLanguage.CHINESE -> DICT_ASSET
            OcrLanguage.LATIN -> LATIN_DICT_ASSET
        }

        fun dictFileName(language: OcrLanguage): String = when (language) {
            OcrLanguage.CHINESE -> DICT_FILE_NAME
            OcrLanguage.LATIN -> LATIN_DICT_FILE_NAME
        }
    }

    fun modelsDir(): File = File(context.filesDir, MODELS_DIR).apply { mkdirs() }

    /** Checks the base (Chinese) bundle files; optional language bundles gate on use. */
    fun hasLocalModels(): Boolean =
        listOf(DET_FILE_NAME, REC_FILE_NAME, DICT_FILE_NAME).all {
            File(modelsDir(), it).length() > 0
        }

    /** Loads (and copies from assets on first run) the model bundle for [language]. */
    fun load(language: OcrLanguage = OcrLanguage.CHINESE): ModelBundle {
        val dir = modelsDir()
        val det = prepare(DET_ASSET, DET_FILE_NAME, dir)
        val rec = prepare(recAsset(language), recFileName(language), dir)
        val dictAssetPath = dictAsset(language)
        val dict = prepare(dictAssetPath, dictFileName(language), dir)
        return ModelBundle(det, rec, dict, dictAssetPath, language)
    }

    private fun prepare(assetPath: String, fileName: String, dir: File): File {
        val local = File(dir, fileName)
        if (local.length() > 0) return local

        val bytes = try {
            context.assets.open(assetPath).use { it.readBytes() }
        } catch (e: Exception) {
            throw MissingModelsException()
        }
        if (bytes.isEmpty()) throw MissingModelsException()
        val tmp = File(dir, "$fileName.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(local)) {
            tmp.copyTo(local, overwrite = true)
            tmp.delete()
        }
        return local
    }
}
