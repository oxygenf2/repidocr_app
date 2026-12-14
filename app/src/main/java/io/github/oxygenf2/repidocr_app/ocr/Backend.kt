package io.github.oxygenf2.repidocr_app.ocr

/**
 * Inference offload backends (execution providers), applied per stage so
 * detection and recognition can be offloaded independently.
 *
 * AUTO probes in the order NNAPI -> XNNPACK -> CPU and falls back on the first
 * failure (session creation or warm-up run), per the interaction contract.
 */
enum class OcrBackend { AUTO, CPU, XNNPACK, NNAPI;

    /** Resolution order used by AUTO probing. */
    val probeOrder: List<OcrBackend>
        get() = when (this) {
            AUTO -> listOf(NNAPI, XNNPACK, CPU)
            else -> listOf(this)
        }
}

/** Which pipeline slot a backend preference applies to (det / rec). */
enum class BackendSlot { DET, REC }

/** Pipeline progress stages, surfaced verbatim to the Recognizing screen. */
enum class OcrStage { PREPARING, DETECTING, READING }
