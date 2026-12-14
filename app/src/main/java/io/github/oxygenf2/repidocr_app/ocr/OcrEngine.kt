package io.github.oxygenf2.repidocr_app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.OrtSession.SessionOptions
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean

/** Pipeline progress stages, surfaced verbatim to the Recognizing screen. */
// OcrStage lives in Backend.kt alongside the backend enums.

/** Outcome of a finished attempt (empty/failed are first-class states). */
enum class OcrOutcome { DONE, EMPTY, FAILED }

/** Effective backend resolved for one model stage. */
data class StageBackends(val det: OcrBackend, val rec: OcrBackend)

/** Thrown when the user's selected backend cannot be honored at load time. */
class BackendUnavailableException(backend: OcrBackend, cause: Throwable) :
    Exception("Backend $backend unavailable: ${cause.message}", cause)

/**
 * ONNX Runtime engine for PP-OCRv5 det/rec with per-stage execution-provider
 * offload. Native (C++) code handles all pixel pre/post-processing; this class
 * owns session lifecycle, backend probing/fallback, and the serial execution
 * contract (one inference at a time, cancellation checked between stages).
 *
 * Per-line language routing: with the Chinese bundle as base, the Latin
 * recognizer is also loaded and pure-Latin lines (no CJK in the base decode)
  * are re-recognized against the Latin bundle, which produces canonical
  * accented characters the Chinese charset cannot emit. The rerun result wins
 * when it is not empty and nearly as confident. CJK and mixed lines always
 * keep the base result; the Latin bundle cannot emit CJK at all.
 */
class OcrEngine(
    private val context: android.content.Context,
    private val modelStore: ModelStore,
) {

    data class Loaded(val backends: StageBackends, val language: OcrLanguage, val secondary: OcrLanguage? = null)

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val lock = Mutex()
    private val serial = Semaphore(1)

    @Volatile private var detSession: OrtSession? = null
    @Volatile private var recSession: OrtSession? = null
    @Volatile private var rerunSession: OrtSession? = null
    @Volatile private var rerunName: String = ""
    @Volatile var loaded: Loaded? = null
        private set
    @Volatile private var detName: String = ""
    @Volatile private var recName: String = ""
    @Volatile private var currentLanguage: OcrLanguage = OcrLanguage.CHINESE

    val isLoaded: Boolean get() = detSession != null && recSession != null

    /**
     * Loads models and creates sessions honoring the requested per-stage
     * backends and recognition language. Safe to call repeatedly; rebuilds
     * only when requested backends or language change or no sessions exist.
     * [force] rebuilds everything.
     */
    suspend fun ensureLoaded(
        detBackend: OcrBackend,
        recBackend: OcrBackend,
        force: Boolean = false,
        language: OcrLanguage = OcrLanguage.CHINESE,
    ): Loaded =
        withContext(Dispatchers.Default) {
            serial.withPermit {
                lock.withLock {
                    if (isLoaded && !force) {
                        val current = loaded ?: return@withLock ensureLocked(detBackend, recBackend, language)
                        if (current.backends.det == detBackend && current.backends.rec == recBackend &&
                            current.language == language
                        ) return@withLock current
                    }
                    closeSessionsLocked()
                    ensureLocked(detBackend, recBackend, language)
                }
            }
        }

    private fun ensureLocked(detBackend: OcrBackend, recBackend: OcrBackend, language: OcrLanguage): Loaded {
        val bundle = modelStore.load(language)
        if (!Native.initDict(context.assets, bundle.dictAsset, bundle.language.nativeIndex)) {
            // Dictionary may already be loadable from filesDir if assets were stripped;
            // try reading the copied file through the same name is not possible via
            // AssetManager, so surface the failure honestly.
            if (Native.dictSize(bundle.language.nativeIndex) == 0) throw ModelStore.MissingModelsException()
        }
        val detResolved = resolveBackend(bundle.detFile, isDet = true, requested = detBackend)
        val recResolved = resolveBackend(bundle.recFile, isDet = false, requested = recBackend)
        detSession = detResolved.session
        recSession = recResolved.session
        detName = detSession!!.inputNames.first()
        recName = recSession!!.inputNames.first()
        currentLanguage = bundle.language

        // Secondary recognizer for per-line Latin refinement. Only built when
        // the base bundle is Chinese (the Latin bundle cannot decode CJK, so it
        // can never serve as base with a Chinese rerun). Degrades gracefully:
        // a missing Latin bundle keeps single-model behavior.
        var secondary: OcrLanguage? = null
        rerunSession = null
        if (bundle.language == OcrLanguage.CHINESE) {
            try {
                if (Native.initDict(context.assets, ModelStore.LATIN_DICT_ASSET, OcrLanguage.LATIN.nativeIndex) &&
                    Native.dictSize(OcrLanguage.LATIN.nativeIndex) > 0
                ) {
                    val latinFile = modelStore.load(OcrLanguage.LATIN).recFile
                    val rerunResolved = resolveBackend(latinFile, isDet = false, requested = recBackend)
                    rerunSession = rerunResolved.session
                    rerunName = rerunSession!!.inputNames.first()
                    secondary = OcrLanguage.LATIN
                } else {
                    Log.w("repidocr-ocr", "latin dict unavailable; per-line rerun disabled")
                }
            } catch (t: Throwable) {
                Log.w("repidocr-ocr", "latin rerun unavailable: ${t.javaClass.simpleName}")
                rerunSession = null
                secondary = null
            }
        }

        val loaded = Loaded(
            backends = StageBackends(detResolved.backend, recResolved.backend),
            language = bundle.language,
            secondary = secondary,
        )
        this.loaded = loaded
        return loaded
    }

    private data class Resolved(val session: OrtSession, val backend: OcrBackend, val tried: List<Pair<OcrBackend, String>>)

    private fun resolveBackend(modelFile: java.io.File, isDet: Boolean, requested: OcrBackend): Resolved {
        val tried = mutableListOf<Pair<OcrBackend, String>>()
        var lastError: Throwable? = null
        for (candidate in requested.probeOrder) {
            try {
                val session = createSession(modelFile.readBytes(), candidate)
                try {
                    warmUp(session, isDet)
                } catch (t: Throwable) {
                    session.close()
                    throw t
                }
                return Resolved(session, candidate, tried)
            } catch (t: Throwable) {
                tried += candidate to (t.message ?: t.javaClass.simpleName)
                lastError = t
            }
        }
        throw BackendUnavailableException(requested, lastError ?: IllegalStateException("no provider"))
    }

    private fun createSession(modelBytes: ByteArray, backend: OcrBackend): OrtSession {
        val options = SessionOptions().apply {
            when (backend) {
                OcrBackend.NNAPI -> {
                    addNnapi()
                    addCPU(true) // CPU fallback EP for ops NNAPI cannot place.
                }
                OcrBackend.XNNPACK -> {
                    addXnnpack(emptyMap())
                    addCPU(true)
                }
                OcrBackend.CPU, OcrBackend.AUTO -> {
                    setIntraOpNumThreads(java.lang.Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
                    addCPU(true)
                }
            }
        }
        return options.use { env.createSession(modelBytes, it) }
    }

    /** Minimal real run so lazy EP initialization (NNAPI compilation) fails here, not mid-job. */
    private fun warmUp(session: OrtSession, isDet: Boolean) {
        val inputName = session.inputNames.first()
        val shape = if (isDet) longArrayOf(1, 3, 64, 64) else longArrayOf(1, 3, 48, 320)
        val size = shape.drop(1).fold(1L) { a, b -> a * b }.toInt()
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.allocate(size), shape)
        try {
            session.run(mapOf(inputName to tensor)).use { result ->
                result[0]
            }
        } finally {
            tensor.close()
        }
    }

    private fun closeSessionsLocked() {
        try { detSession?.close() } catch (_: Throwable) {}
        try { recSession?.close() } catch (_: Throwable) {}
        try { rerunSession?.close() } catch (_: Throwable) {}
        detSession = null
        recSession = null
        rerunSession = null
        loaded = null
    }

    /**
     * Runs the full pipeline. Serialized by [serial]; [cancelRequested] is
     * checked between stages — an in-flight native/ORT call always finishes.
     */
    suspend fun recognize(
        source: SourceImage,
        onStage: suspend (OcrStage) -> Unit,
        cancelRequested: AtomicBoolean,
    ): Pair<OcrResult, OcrOutcome> = withContext(Dispatchers.Default) {
        serial.withPermit {
            val det = detSession ?: throw ModelStore.MissingModelsException()
            val rec = recSession ?: throw ModelStore.MissingModelsException()

            // ---- Stage 1: prepare (det preprocessing, native) ----
            onStage(OcrStage.PREPARING)
            Log.d("repidocr-ocr", "prepare start ${source.width}x${source.height}")
            Log.d("repidocr-ocr", "prepare done; detector tiles selected during detection")

            // ---- Stage 2: detect ----
            onStage(OcrStage.DETECTING)
            Log.d("repidocr-ocr", "detect start")
            // A long screenshot makes text too small when the whole image is
            // reduced to the detector's 960 px limit. Detect overlapping
            // tiles at a larger effective scale, then map their boxes back to
            // the original image and remove duplicates at tile boundaries.
            val boxes = detectBoxes(source, det, cancelRequested)
            Log.d("repidocr-ocr", "detect done boxes=${boxes.size / 5}")

            // ---- Stage 3: read each line (rec) ----
            onStage(OcrStage.READING)
            val blocks = mutableListOf<OcrBlock>()
            val nBoxes = boxes.size / 5
            val rerun = rerunSession
            val rerunLanguage = if (rerun != null) loaded?.secondary else null
            var rerunCount = 0
            Log.d("repidocr-ocr", "reading start boxes=$nBoxes dict=${Native.dictSize(currentLanguage.nativeIndex)}")
            for (i in 0 until nBoxes) {
                if (cancelRequested.get()) return@withPermit Pair(
                    OcrResult(id = "", sourceName = source.name, origin = source.origin, createdAt = 0L, blocks = emptyList()),
                    OcrOutcome.FAILED,
                )
                val box = boxes.copyOfRange(i * 5, i * 5 + 5)
                val (recTensor, meta) = Native.recPreprocess(source.pixels, source.width, source.height, box)
                var block = runRecognition(rec, recName, recTensor, meta, box, currentLanguage)
                // Per-line routing: pure-Latin lines get a second opinion from
                // the Latin bundle, which emits canonical accented characters. CJK and
                // mixed lines always keep the base result.
                if (rerun != null && rerunLanguage != null && isLatinDominant(block.text)) {
                    if (cancelRequested.get()) return@withPermit Pair(
                        OcrResult(id = "", sourceName = source.name, origin = source.origin, createdAt = 0L, blocks = emptyList()),
                        OcrOutcome.FAILED,
                    )
                    val (rerunTensor, rerunMeta) = Native.recPreprocess(source.pixels, source.width, source.height, box)
                    val rerunBlock = runRecognition(rerun, rerunName, rerunTensor, rerunMeta, box, rerunLanguage)
                    rerunCount++
                    // The rerun wins unless it is empty or clearly less confident.
                    if (rerunBlock.text.isNotEmpty() && rerunBlock.score >= block.score - RERUN_SCORE_TOLERANCE) {
                        block = rerunBlock
                    }
                }
                if (block.text.isNotEmpty()) blocks += block
            }
            Log.d("repidocr-ocr", "reading done boxes=$nBoxes reruns=$rerunCount")

            if (blocks.isEmpty()) {
                return@withPermit Pair(
                    OcrResult(id = "", sourceName = source.name, origin = source.origin, createdAt = 0L, blocks = emptyList()),
                    OcrOutcome.EMPTY,
                )
            }
            val result = OcrResult(
                id = "",
                sourceName = source.name,
                origin = source.origin,
                createdAt = 0L,
                blocks = blocks.sortedBy { it.rect.cy },
                language = currentLanguage,
            )
            Pair(result, OcrOutcome.DONE)
        }
    }

    /**
     * One recognizer pass over a preprocessed line crop. Validates the
     * PaddleOCR charset convention (classes == dict lines + 2) on every run —
     * a mismatch would silently drop characters, so it fails loudly.
     */
    private fun runRecognition(
        rec: OrtSession,
        inputName: String,
        tensor: FloatArray,
        meta: IntArray,
        box: FloatArray,
        language: OcrLanguage,
    ): OcrBlock {
        val dictSize = Native.dictSize(language.nativeIndex)
        val recInput = OnnxTensor.createTensor(env, FloatBuffer.wrap(tensor), longArrayOf(1, 3, 48, 320))
        return recInput.use {
            rec.run(mapOf(inputName to it)).use { out ->
                val value = out[0] as OnnxTensor
                val shape = value.info.shape // [1, T, C]
                val steps = shape[1].toInt()
                val classes = shape[2].toInt()
                check(classes == dictSize + 2) {
                    "Recognizer/dictionary mismatch: lang=${language.code} dict=$dictSize classes=$classes"
                }
                val probs = FloatArray(steps * classes)
                value.floatBuffer.get(probs)
                // Limit decoding to the non-padded time region.
                val resizedW = meta[0]
                val validSteps = if (resizedW in 1..320) {
                    kotlin.math.max(1, (steps * resizedW / 320.0).toInt()).coerceIn(1, steps)
                } else steps
                val scoreOut = FloatArray(1)
                val textBytes = Native.recDecode(probs, steps, classes, validSteps, scoreOut, language.nativeIndex)
                val text = String(textBytes, Charsets.UTF_8).trim()
                Log.d(
                    "repidocr-ocr",
                    "rec rect=${box.contentToString()} lang=${language.code} shape=${shape.contentToString()} validSteps=$validSteps textChars=${text.length} score=${scoreOut[0]}",
                )
                val rect = DetRect(box[0], box[1], box[2], box[3], box[4])
                OcrBlock(text, rect, scoreOut[0], language)
            }
        }
    }

    /**
     * True when the base decode contains no CJK and at least two Latin
     * letters — the validated trigger for a Latin-bundle rerun. The base
     * confidence is deliberately not consulted: the probe showed base scores
     * on Latin lines are as high as on Chinese lines.
     */
    private fun isLatinDominant(text: String): Boolean {
        if (text.isEmpty()) return false
        var latin = 0
        for (ch in text) {
            val c = ch.code
            if (c in 0x4E00..0x9FFF || c in 0x3400..0x4DBF || c in 0xF900..0xFAFF || c in 0x20000..0x2A6DF) return false
            if (c in 0x41..0x5A || c in 0x61..0x7A || c in 0xC0..0x24F || c in 0x1E00..0x1EFF) latin++
        }
        return latin >= 2
    }

    fun close() {
        kotlinx.coroutines.runBlocking {
            lock.withLock { closeSessionsLocked() }
            Native.releaseDict()
        }
    }

    private data class DetectionTile(
        val pixels: IntArray,
        val width: Int,
        val height: Int,
        val offsetX: Int,
        val offsetY: Int,
    )

    private fun detectBoxes(source: SourceImage, det: OrtSession, cancelRequested: AtomicBoolean): FloatArray {
        val regions = detectionTiles(source)
        val all = mutableListOf<DetRect>()
        for ((index, tile) in regions.withIndex()) {
            if (cancelRequested.get()) return floatArrayOf()
            val (detTensor, detDims) = Native.detPreprocess(
                tile.pixels, tile.width, tile.height, DET_LIMIT_SIDE,
            )
            val detW = detDims[0]
            val detH = detDims[1]
            val detInput = OnnxTensor.createTensor(
                env, FloatBuffer.wrap(detTensor), longArrayOf(1, 3, detH.toLong(), detW.toLong()),
            )
            val tileBoxes = try {
                detInput.use {
                    det.run(mapOf(detName to it)).use { out ->
                        val value = out[0] as OnnxTensor
                        val shape = value.info.shape // [1,1,H,W]
                        val pw = shape[3].toInt()
                        val ph = shape[2].toInt()

                        val prob = FloatArray(pw * ph)
                        value.floatBuffer.get(prob)
                        var minProb = Float.POSITIVE_INFINITY
                        var maxProb = Float.NEGATIVE_INFINITY
                        var aboveThreshold = 0
                        for (p in prob) {
                            minProb = minOf(minProb, p)
                            maxProb = maxOf(maxProb, p)
                            if (p > 0.3f) aboveThreshold++
                        }
                        Log.d(
                            "repidocr-ocr",
                            "det tile=$index/${regions.size} offset=${tile.offsetX},${tile.offsetY} " +
                                "input=${tile.width}x${tile.height} output=${shape.contentToString()} " +
                                "range=$minProb..$maxProb above0.3=$aboveThreshold/${prob.size}",
                        )
                        Native.detPostprocess(
                            prob, pw, ph, tile.width, tile.height, detW, detH,
                            DET_BIN_THRESHOLD, DET_BOX_THRESHOLD, 1.5f,
                        )
                    }
                }
            } finally {
                detInput.close()
            }
            var i = 0
            while (i + 4 < tileBoxes.size) {
                all += DetRect(
                    cx = tileBoxes[i] + tile.offsetX,
                    cy = tileBoxes[i + 1] + tile.offsetY,
                    w = tileBoxes[i + 2],
                    h = tileBoxes[i + 3],
                    angle = tileBoxes[i + 4],
                )
                i += 5
            }
        }
        val merged = mergeDetections(all)
        return merged.flatMap { it.toFloatArray().asIterable() }.toFloatArray()
    }

    private fun detectionTiles(source: SourceImage): List<DetectionTile> {
        val longSide = maxOf(source.width, source.height)
        if (longSide <= DET_TILE_TRIGGER) {
            return listOf(DetectionTile(source.pixels, source.width, source.height, 0, 0))
        }

        val tileWidth = minOf(source.width, DET_LIMIT_SIDE)
        val tileHeight = minOf(source.height, DET_LIMIT_SIDE)
        val startsX = tileStarts(source.width, tileWidth)
        val startsY = tileStarts(source.height, tileHeight)
        return startsY.flatMap { y ->
            startsX.map { x ->
                val width = minOf(tileWidth, source.width - x)
                val height = minOf(tileHeight, source.height - y)
                val pixels = IntArray(width * height)
                for (row in 0 until height) {
                    source.pixels.copyInto(
                        pixels, row * width, (y + row) * source.width + x,
                        (y + row) * source.width + x + width,
                    )
                }
                DetectionTile(pixels, width, height, x, y)
            }
        }
    }

    private fun tileStarts(length: Int, tileSize: Int): List<Int> {
        if (length <= tileSize) return listOf(0)
        val step = (tileSize - DET_TILE_OVERLAP).coerceAtLeast(tileSize / 2)
        val result = mutableListOf<Int>()
        var start = 0

        while (true) {
            result += start
            if (start + tileSize >= length) break
            start = minOf(start + step, length - tileSize)
        }
        return result.distinct()
    }

    private fun mergeDetections(boxes: List<DetRect>): List<DetRect> {
        val kept = mutableListOf<DetRect>()
        // Prefer complete lines over fragments clipped by a tile boundary.
        for (box in boxes.sortedByDescending { it.w * it.h }) {
            if (kept.none { sameDetection(it, box) }) kept += box
        }
        return kept.sortedWith(compareBy<DetRect> { it.cy }.thenBy { it.cx })
    }

    private fun sameDetection(a: DetRect, b: DetRect): Boolean {
        val ax0 = a.cx - a.w / 2f
        val ax1 = a.cx + a.w / 2f
        val ay0 = a.cy - a.h / 2f
        val ay1 = a.cy + a.h / 2f
        val bx0 = b.cx - b.w / 2f
        val bx1 = b.cx + b.w / 2f
        val by0 = b.cy - b.h / 2f
        val by1 = b.cy + b.h / 2f
        val intersection = (minOf(ax1, bx1) - maxOf(ax0, bx0)).coerceAtLeast(0f) *
            (minOf(ay1, by1) - maxOf(ay0, by0)).coerceAtLeast(0f)
        val smallerArea = minOf(a.w * a.h, b.w * b.h).coerceAtLeast(1f)
        return intersection / smallerArea > 0.35f
    }

    companion object {
        const val DET_LIMIT_SIDE = 960
        const val DET_TILE_TRIGGER = 1280
        const val DET_TILE_OVERLAP = 192
        const val DET_BIN_THRESHOLD = 0.2f
        const val DET_BOX_THRESHOLD = 0.3f

        /** A rerun replaces the base line unless it scores clearly worse. */
        const val RERUN_SCORE_TOLERANCE = 0.1f
    }
}
