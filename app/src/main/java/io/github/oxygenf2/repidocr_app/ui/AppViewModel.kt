package io.github.oxygenf2.repidocr_app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.oxygenf2.repidocr_app.AppGraph
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.RepidOcrApp
import io.github.oxygenf2.repidocr_app.data.AppLanguage
import io.github.oxygenf2.repidocr_app.data.AppSettings
import io.github.oxygenf2.repidocr_app.data.HistoryEntry
import io.github.oxygenf2.repidocr_app.data.HistoryRepository
import io.github.oxygenf2.repidocr_app.data.StoredBlock
import io.github.oxygenf2.repidocr_app.data.ThemeMode
import io.github.oxygenf2.repidocr_app.ocr.ActiveJob
import io.github.oxygenf2.repidocr_app.ocr.BatchItem
import io.github.oxygenf2.repidocr_app.ocr.DetRect
import io.github.oxygenf2.repidocr_app.ocr.JobStatus
import io.github.oxygenf2.repidocr_app.ocr.ModelStore
import io.github.oxygenf2.repidocr_app.ocr.OcrBackend
import io.github.oxygenf2.repidocr_app.ocr.OcrBlock
import io.github.oxygenf2.repidocr_app.ocr.OcrResult
import io.github.oxygenf2.repidocr_app.ocr.QueueMode
import io.github.oxygenf2.repidocr_app.ocr.SourceImage
import io.github.oxygenf2.repidocr_app.ocr.StageBackends
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Engine availability surfaced on Home / Settings. */
sealed interface EngineState {
    data object Loading : EngineState
    data class Ready(val backends: StageBackends) : EngineState
    data class Error(val missingModels: Boolean, val detail: String?) : EngineState
}

/** A result opened for inspection: blocks + optional display bitmap. */
data class OpenedResult(val result: OcrResult, val image: Bitmap?, val sourceWidth: Int = 0, val sourceHeight: Int = 0)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val graph: AppGraph = (application as RepidOcrApp).graph
    private val context get() = getApplication<Application>()

    // ---------------------------------------------------------------- settings

    val settings: StateFlow<AppSettings> = graph.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    // ------------------------------------------------------------------ engine

    private val _engineState = MutableStateFlow<EngineState>(EngineState.Loading)
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    init {
        // (Re)load whenever backend preferences change; ensureLoaded dedupes.
        viewModelScope.launch {
            settings.map { it.detBackend to it.recBackend }.distinctUntilChanged().collectLatest { (det, rec) ->
                _engineState.value = EngineState.Loading
                try {
                    val loaded = graph.engine.ensureLoaded(det, rec)
                    _engineState.value = EngineState.Ready(loaded.backends)
                } catch (e: ModelStore.MissingModelsException) {
                    _engineState.value = EngineState.Error(missingModels = true, detail = null)
                } catch (t: Throwable) {
                    _engineState.value = EngineState.Error(missingModels = false, detail = t.message)
                }
            }
        }
    }

    fun applyBackends(det: OcrBackend, rec: OcrBackend) {
        viewModelScope.launch { graph.settings.setBackends(det, rec) }
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { graph.settings.setTheme(mode) }

    fun setLanguage(language: AppLanguage) = viewModelScope.launch { graph.settings.setLanguage(language) }

    fun setSaveHistory(enabled: Boolean) = viewModelScope.launch { graph.settings.setSaveHistory(enabled) }

    // ------------------------------------------------------------------- jobs

    val singleJob: StateFlow<ActiveJob?> = graph.jobs.singleJob
    val queue: StateFlow<List<BatchItem>> = graph.jobs.queue
    val queueMode: StateFlow<QueueMode> = graph.jobs.queueMode
    val results = graph.jobs.results

    private val _toastRes = MutableStateFlow<Int?>(null)
    val toastRes: StateFlow<Int?> = _toastRes.asStateFlow()
    fun consumeToast() { _toastRes.value = null }

    /** Show a toast by string resource (result-level feedback). */
    fun toast(res: Int) { _toastRes.value = res }

    /** Increments when batch items were added; Batch screen reacts by navigating. */
    private val _batchAddedTick = MutableStateFlow(0)
    val batchAddedTick: StateFlow<Int> = _batchAddedTick.asStateFlow()

    val openResultEvent: StateFlow<String?> get() = graph.jobs.openResultEvent
    fun consumeOpenResultEvent() = graph.jobs.consumeOpenResultEvent()

    private var busyMessageRes: Int = 0

    fun busyToastRes(): Int {
        val res = busyMessageRes
        return res
    }

    // -------------------------------------------------------- capture/review

    data class ReviewUi(
        val display: SourceImage,
        val rotationQuarter: Int,
        val cropped: Boolean,
    )

    private var reviewBase: SourceImage? = null
    private var reviewRotationQuarter = 0
    private var reviewCropped = false

    private val _review = MutableStateFlow<ReviewUi?>(null)
    val review: StateFlow<ReviewUi?> = _review.asStateFlow()

    /** Entry point after shutter release. Downscales for pipeline memory safety. */
    fun onCaptured(bitmap: Bitmap, onReady: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val scaled = downscale(bitmap, MAX_CAPTURE_SIDE)
            val name = "capture-" + timestamp() + ".jpg"
            val source = bitmapToSource(scaled, name, io.github.oxygenf2.repidocr_app.ocr.SourceOrigin.CAMERA)
            reviewBase = source
            reviewRotationQuarter = 0
            reviewCropped = false
            withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                _review.value = ReviewUi(source, 0, false)
                onReady()
            }
        }
    }

    fun onPicked(uris: List<Uri>, forBatch: Boolean = false, onSingleReady: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val sources = uris.mapNotNull { decodeUriToSource(it) }
            when {
                sources.isEmpty() -> withContext(Dispatchers.Main.immediate) {
                    _toastRes.value = R.string.gallery_import_failed
                }
                sources.size == 1 && !forBatch -> {
                    reviewBase = sources[0]
                    reviewRotationQuarter = 0
                    reviewCropped = false
                    withContext(Dispatchers.Main.immediate) {
                        _review.value = ReviewUi(sources[0], 0, false)
                        onSingleReady()
                    }
                }
                else -> {
                    graph.jobs.enqueue(sources)
                    _batchAddedTick.value += 1
                }
            }
        }
    }

    fun rotateReview() {
        if (_review.value == null) return
        reviewRotationQuarter = (reviewRotationQuarter + 1) % 4
        recomputeReview()
    }

    fun toggleReviewCrop() {
        if (_review.value == null) return
        reviewCropped = !reviewCropped
        recomputeReview()
    }

    fun resetReview() {
        reviewBase = null
        _review.value = null
    }

    private fun recomputeReview() {
        val base = reviewBase ?: return
        var current = base
        if (reviewRotationQuarter != 0) current = rotateSource(current, reviewRotationQuarter)
        if (reviewCropped) current = centerCrop(current, CENTER_CROP_RATIO)
        _review.value = ReviewUi(current, reviewRotationQuarter, reviewCropped)
    }

    /** Starts the single-flow recognition; returns false when the engine is busy. */
    fun recognize(): Boolean {
        val source = _review.value?.display ?: return false
        val started = graph.jobs.startSingle(source, settings.value.saveHistory)
        if (!started) {
            busyMessageRes = io.github.oxygenf2.repidocr_app.R.string.outcome_busy
            _toastRes.value = io.github.oxygenf2.repidocr_app.R.string.outcome_busy
        }
        return started
    }

    fun cancelSingle() = graph.jobs.cancelSingle()

    fun startQueue(saveHistory: Boolean) = graph.jobs.startQueue(saveHistory)
    fun pauseQueue() = graph.jobs.pauseQueue()
    fun resumeQueue() = graph.jobs.resumeQueue()
    fun retryItem(jobId: String) = graph.jobs.retryItem(jobId)
    fun removeWaiting(jobId: String) = graph.jobs.removeWaiting(jobId)

    fun retrySingle(): Boolean {
        val source = _review.value?.display ?: return false
        return graph.jobs.retrySingle(source, settings.value.saveHistory).also { if (!it) {
            busyMessageRes = io.github.oxygenf2.repidocr_app.R.string.outcome_busy
            _toastRes.value = io.github.oxygenf2.repidocr_app.R.string.outcome_busy
        } }
    }

    // ----------------------------------------------------------------- results

    data class HistoryUi(
        val entries: List<HistoryEntry> = emptyList(),
        val error: Boolean = false,
    )

    private val _history = MutableStateFlow(HistoryUi())
    val history: StateFlow<HistoryUi> = _history.asStateFlow()

    private val _opened = MutableStateFlow<OpenedResult?>(null)
    val opened: StateFlow<OpenedResult?> = _opened.asStateFlow()

    fun loadHistory() {
        viewModelScope.launch {
            val previous = _history.value.entries
            try {
                _history.value = HistoryUi(graph.history.loadAll())
            } catch (t: Throwable) {
                // Read failure keeps the previously loaded list; never fake "empty".
                _history.value = HistoryUi(previous, error = true)
            }
        }
    }

    fun retryHistoryRead() {
        viewModelScope.launch {
            try {
                _history.value = HistoryUi(graph.history.loadAll())
            } catch (t: Throwable) {
                _history.value = _history.value.copy(error = true)
            }
        }
    }

    fun clearHistoryState() {
        _history.value = HistoryUi(emptyList())
    }

    /** Opens an in-memory result produced by a job (single flow or batch). */
    fun openJobResult(resultId: String) {
        val result = results.value[resultId] ?: return
        val source = graph.jobs.sourceForResult(resultId)
        _opened.value = OpenedResult(result, source?.let { bitmapFrom(it) }, source?.width ?: 0, source?.height ?: 0)
    }

    /** Opens a persisted history record; image comes from the stored snapshot. */
    fun openHistoryEntry(entry: HistoryEntry) {
        val result = OcrResult(
            id = entry.id,
            sourceName = entry.name,
            origin = if (entry.origin == "CAMERA") io.github.oxygenf2.repidocr_app.ocr.SourceOrigin.CAMERA else io.github.oxygenf2.repidocr_app.ocr.SourceOrigin.IMPORT,
            createdAt = entry.createdAt,
            blocks = entry.blocks.map {
                OcrBlock(
                    it.text,
                    DetRect(it.rect[0], it.rect[1], it.rect[2], it.rect[3], it.rect[4]),
                    it.score,
                    io.github.oxygenf2.repidocr_app.ocr.OcrLanguage.fromCode(it.language),
                )
            },
            override = entry.override,
            saved = true,
            language = io.github.oxygenf2.repidocr_app.ocr.OcrLanguage.fromCode(entry.language),
        )
        _opened.value = OpenedResult(result, graph.history.snapshot(entry.id), entry.sourceWidth, entry.sourceHeight)
    }

    fun closeOpened() { _opened.value = null }

    // Small display cache for history snapshots (list thumbnails).
    private val thumbCache = object : android.util.LruCache<String, Bitmap>(32) {
        override fun sizeOf(key: String, value: Bitmap) = 1
    }

    fun thumbnailFor(entryId: String): Bitmap? {
        thumbCache.get(entryId)?.let { return it }
        val bmp = graph.history.snapshot(entryId) ?: return null
        val scaled = Bitmap.createScaledBitmap(bmp, 96, (96f * bmp.height / bmp.width).toInt().coerceAtLeast(1), true)
        if (scaled !== bmp) bmp.recycle()
        thumbCache.put(entryId, scaled)
        return scaled
    }

    fun saveCorrection(overrideText: String?) {
        val openedResult = _opened.value?.result ?: return
        viewModelScope.launch {
            graph.jobs.persistCorrection(openedResult, overrideText)
            _opened.value = _opened.value?.copy(result = openedResult.copy(override = overrideText))
            _toastRes.value = io.github.oxygenf2.repidocr_app.R.string.edit_saved
        }
    }

    fun deleteOpenedRecord() {
        val openedResult = _opened.value?.result ?: return
        viewModelScope.launch {
            graph.history.delete(openedResult.id)
            // The in-memory result stays inspectable as Session only.
            _opened.value = _opened.value?.copy(result = openedResult.copy(saved = false))
            loadHistory()
            _toastRes.value = io.github.oxygenf2.repidocr_app.R.string.history_updated
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            graph.history.clearAll()
            graph.jobs.markAllUnsaved()
            _opened.value?.let { o ->
                if (o.result.saved) _opened.value = o.copy(result = o.result.copy(saved = false))
            }
            loadHistory()
            _toastRes.value = io.github.oxygenf2.repidocr_app.R.string.history_updated
        }
    }

    // ------------------------------------------------------------ copy/export

    fun copyToClipboard(text: String): Boolean {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        return try {
            cm.setPrimaryClip(ClipData.newPlainText("RepidOcr", text))
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun exportTo(uri: Uri, json: Boolean): Boolean {
        val result = _opened.value?.result ?: return false
        return try {
            val payload = if (json) {
                kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(
                    ExportPayload(
                        schemaVersion = 2,
                        source = ExportSource(name = result.sourceName, origin = result.origin.name),
                        language = result.language.code,
                        blocks = result.blocks.map { ExportBlock(text = it.text, rect = listOf(it.rect.cx, it.rect.cy, it.rect.w, it.rect.h, it.rect.angle), score = it.score, language = it.language.code) },
                        correction = result.override,
                    ),
                )
            } else {
                result.fullText
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return false
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun updateOpenedSavedFlag(entryId: String, saved: Boolean) {
        _opened.value?.let { o ->
            if (o.result.id == entryId) _opened.value = o.copy(result = o.result.copy(saved = saved))
        }
    }

    // ---------------------------------------------------------------- helpers

    @kotlinx.serialization.Serializable
    private data class ExportPayload(
        val schemaVersion: Int,
        val source: ExportSource,
        // OcrLanguage code (zh | latin) of the recognizer that produced the blocks.
        val language: String,
        val blocks: List<ExportBlock>,
        val correction: String?,
    )

    @kotlinx.serialization.Serializable
    private data class ExportSource(val name: String, val origin: String)

    @kotlinx.serialization.Serializable
    private data class ExportBlock(val text: String, val rect: List<Float>, val score: Float, val language: String)

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    private suspend fun decodeUriToSource(uri: Uri): SourceImage? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_PICK_SIDE)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null
            val scaled = downscale(bitmap, MAX_CAPTURE_SIDE)
            if (scaled !== bitmap) bitmap.recycle()
            bitmapToSource(scaled, displayNameOf(uri) ?: "import-${timestamp()}.jpg", io.github.oxygenf2.repidocr_app.ocr.SourceOrigin.IMPORT)
        }.getOrNull()
    }

    private fun displayNameOf(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun calculateInSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        var largest = maxOf(width, height)
        while (largest / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    companion object {
        private const val MAX_CAPTURE_SIDE = 2048
        private const val MAX_PICK_SIDE = 1280
        private const val CENTER_CROP_RATIO = 0.8f

        /** Pixel-level helpers shared with review transforms. */

        fun bitmapToSource(bitmap: Bitmap, name: String, origin: io.github.oxygenf2.repidocr_app.ocr.SourceOrigin): SourceImage {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return SourceImage(
                uid = name + "-" + System.nanoTime(),
                name = name,
                origin = origin,
                pixels = pixels,
                width = bitmap.width,
                height = bitmap.height,
            )
        }

        fun bitmapFrom(source: SourceImage): Bitmap =
            Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
                setPixels(source.pixels, 0, source.width, 0, 0, source.width, source.height)
            }

        fun downscale(bitmap: Bitmap, maxSide: Int): Bitmap {
            val largest = maxOf(bitmap.width, bitmap.height)
            if (largest <= maxSide) return bitmap
            val scale = maxSide.toFloat() / largest
            return Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }

        /** 90°-step rotation over the pixel buffer (quarter turns, CCW like Matrix.postRotate). */
        fun rotateSource(source: SourceImage, quarterTurns: Int): SourceImage {
            val q = ((quarterTurns % 4) + 4) % 4
            if (q == 0) return source
            val w = source.width
            val h = source.height
            val src = source.pixels
            val outW = if (q % 2 == 1) h else w
            val outH = if (q % 2 == 1) w else h
            val out = IntArray(src.size)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val v = src[y * w + x]
                    val nx: Int
                    val ny: Int
                    when (q) {
                        1 -> { nx = h - 1 - y; ny = x }        // 90° CW
                        2 -> { nx = w - 1 - x; ny = h - 1 - y } // 180°
                        else -> { nx = y; ny = w - 1 - x }      // 270° CW
                    }
                    out[ny * outW + nx] = v
                }
            }
            return source.copy(pixels = out, width = outW, height = outH)
        }

        fun centerCrop(source: SourceImage, ratio: Float): SourceImage {
            val cropW = (source.width * ratio).toInt()
            val cropH = (source.height * ratio).toInt()
            val x0 = (source.width - cropW) / 2
            val y0 = (source.height - cropH) / 2
            val out = IntArray(cropW * cropH)
            for (y in 0 until cropH) {
                System.arraycopy(source.pixels, (y0 + y) * source.width + x0, out, y * cropW, cropW)
            }
            return source.copy(pixels = out, width = cropW, height = cropH)
        }
    }
}
