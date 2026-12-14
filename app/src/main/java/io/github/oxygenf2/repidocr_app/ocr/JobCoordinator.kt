package io.github.oxygenf2.repidocr_app.ocr

import android.graphics.Bitmap
import io.github.oxygenf2.repidocr_app.data.HistoryEntry
import io.github.oxygenf2.repidocr_app.data.HistoryRepository
import io.github.oxygenf2.repidocr_app.data.StoredBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Per-item queue states, mirroring the interaction contract. */
enum class JobStatus { WAITING, PREPARING, DETECTING, READING, CANCEL_REQUESTED, DONE, EMPTY, FAILED, CANCELED }

/** Queue controller states. */
enum class QueueMode { IDLE, RUNNING, PAUSE_REQUESTED, PAUSED, FINISHED }

/** UI state of one batch item. */
data class BatchItem(
    val jobId: String,
    val name: String,
    val status: JobStatus,
    val resultId: String? = null,
)

/** One recognition attempt in flight (single flow or a batch item). */
data class ActiveJob(
    val jobId: String,
    val source: SourceImage,
    val kind: Kind,
    var status: JobStatus,
    var saveHistory: Boolean,
    var resultId: String? = null,
) {
    enum class Kind { SINGLE, BATCH }

    /** Cancel is acknowledged between stages; UI shows a distinct pending state. */
    val isActive: Boolean
        get() = status in setOf(JobStatus.PREPARING, JobStatus.DETECTING, JobStatus.READING, JobStatus.CANCEL_REQUESTED)
    val isTerminal: Boolean
        get() = status in setOf(JobStatus.DONE, JobStatus.EMPTY, JobStatus.FAILED, JobStatus.CANCELED)
}

/**
 * Serial recognition coordinator implementing the interaction contract:
 * - one native inference at a time; duplicate submissions are rejected,
 * - cancel enters CANCEL_REQUESTED, is acknowledged between stages and never
 *   publishes or saves a stale result,
 * - pause stops dispatching new work and lets the current item finish,
 * - failed/empty items retry explicitly with a fresh attempt,
 * - history save-policy is snapshotted at submission / queue start.
 */
class JobCoordinator(
    private val scope: CoroutineScope,
    private val engine: OcrEngine,
    private val history: HistoryRepository,
) {

    private val _results = MutableStateFlow<Map<String, OcrResult>>(emptyMap())
    val results: StateFlow<Map<String, OcrResult>> = _results.asStateFlow()

    private val _singleJob = MutableStateFlow<ActiveJob?>(null)
    val singleJob: StateFlow<ActiveJob?> = _singleJob.asStateFlow()

    private val _queue = MutableStateFlow<List<BatchItem>>(emptyList())
    val queue: StateFlow<List<BatchItem>> = _queue.asStateFlow()

    private val _queueMode = MutableStateFlow(QueueMode.IDLE)
    val queueMode: StateFlow<QueueMode> = _queueMode.asStateFlow()

    private val _lastOutcomeMessage = MutableStateFlow<String?>(null)
    val lastOutcomeMessage: StateFlow<String?> = _lastOutcomeMessage.asStateFlow()

    /** One-shot event: a batch item finished successfully and its result can be opened. */
    private val _openResultEvent = MutableStateFlow<String?>(null)
    val openResultEvent: StateFlow<String?> = _openResultEvent.asStateFlow()

    private val jobs = mutableMapOf<String, ActiveJob>()
    private val cancelFlags = mutableMapOf<String, AtomicBoolean>()
    private val queueSources = mutableMapOf<String, SourceImage>()
    private val engineMutex = Mutex()
    private var runJob: Job? = null

    fun consumeOpenResultEvent() { _openResultEvent.value = null }
    fun clearOutcomeMessage() { _lastOutcomeMessage.value = null }

    // ------------------------------------------------------------------ single

    /** Returns false when the engine is busy; caller surfaces the busy message. */
    fun startSingle(source: SourceImage, saveHistory: Boolean): Boolean {
        if (runJob?.isActive == true || _singleJob.value?.status == JobStatus.WAITING ||
            _singleJob.value?.isActive == true || _queueMode.value in setOf(QueueMode.RUNNING, QueueMode.PAUSE_REQUESTED)) return false
        val jobId = "single-" + UUID.randomUUID()
        val job = ActiveJob(jobId, source, ActiveJob.Kind.SINGLE, JobStatus.WAITING, saveHistory)
        synchronized(jobs) { jobs[jobId] = job }
        cancelFlags[jobId] = AtomicBoolean(false)
        // Keep the UI's StateFlow value separate from the mutable worker job.
        // If both references point to `job`, later mutations also change the
        // StateFlow's old value and equality conflation suppresses stage updates.
        _singleJob.value = job.copy()
        runJob = scope.launch { runPipeline(jobId) }
        return true
    }

    fun cancelSingle() {
        val job = _singleJob.value ?: return
        if (!job.isActive && job.status != JobStatus.WAITING) return
        cancelFlags[job.jobId]?.set(true)
        val workerJob = synchronized(jobs) { jobs[job.jobId] } ?: return
        workerJob.status = JobStatus.CANCEL_REQUESTED
        publish(workerJob)
    }

    fun retrySingle(source: SourceImage, saveHistory: Boolean): Boolean =
        startSingle(source, saveHistory)

    fun resetSingle() {
        val job = _singleJob.value
        if (job == null || job.isTerminal) _singleJob.value = null
    }

    // ------------------------------------------------------------------- queue

    fun enqueue(sources: List<SourceImage>) {
        val items = sources.map { s ->
            val jobId = "queue-" + UUID.randomUUID()
            synchronized(jobs) {
                queueSources[jobId] = s
                jobs[jobId] = ActiveJob(jobId, s, ActiveJob.Kind.BATCH, JobStatus.WAITING, saveHistory = true)
            }
            BatchItem(jobId, s.name, JobStatus.WAITING)
        }
        _queue.value = _queue.value + items
        if (_queueMode.value == QueueMode.RUNNING) dispatchNext()
    }

    fun startQueue(saveHistory: Boolean) {
        if (_queueMode.value in setOf(QueueMode.RUNNING, QueueMode.PAUSE_REQUESTED) ||
            _singleJob.value?.isActive == true || _singleJob.value?.status == JobStatus.WAITING) return
        // Snapshot the current policy; mid-queue changes apply on retry/start.
        _queue.value.filter { it.status == JobStatus.WAITING }.forEach { item ->
            jobs[item.jobId]?.saveHistory = saveHistory
        }
        _queueMode.value = QueueMode.RUNNING
        dispatchNext()
    }

    fun pauseQueue() {
        if (_queueMode.value != QueueMode.RUNNING) return
        _queueMode.value =
            if (runJob?.isActive == true || _queue.value.any { isActiveJob(it.jobId) }) QueueMode.PAUSE_REQUESTED else QueueMode.PAUSED
    }

    fun resumeQueue() {
        if (_queueMode.value != QueueMode.PAUSED) return
        _queueMode.value = QueueMode.RUNNING
        dispatchNext()
    }

    fun retryItem(jobId: String) {
        val job = jobs[jobId] ?: return
        if (job.status !in setOf(JobStatus.FAILED, JobStatus.EMPTY, JobStatus.CANCELED)) return
        job.status = JobStatus.WAITING
        job.resultId = null
        cancelFlags[jobId] = AtomicBoolean(false)
        updateQueueItem(jobId) { it.copy(status = JobStatus.WAITING, resultId = null) }
        if (_queueMode.value == QueueMode.FINISHED) _queueMode.value = QueueMode.IDLE
        if (_queueMode.value == QueueMode.RUNNING) dispatchNext()
    }

    /** Only waiting items are removable; an active item needs cancel-then-retry. */
    fun removeWaiting(jobId: String) {
        val job = jobs[jobId] ?: return
        if (job.status != JobStatus.WAITING) return
        _queue.value = _queue.value.filterNot { it.jobId == jobId }
        synchronized(jobs) {
            jobs.remove(jobId)
            queueSources.remove(jobId)
        }
        if (_queue.value.isEmpty() && _queueMode.value != QueueMode.RUNNING) _queueMode.value = QueueMode.IDLE
    }

    // ----------------------------------------------------------------- results

    suspend fun persistCorrection(result: OcrResult, overrideText: String?) {
        val updated = result.copy(override = overrideText)
        _results.value = _results.value + (updated.id to updated)
        if (updated.saved) history.updateOverride(updated.id, overrideText)
    }

    fun markAllUnsaved() {
        _results.value = _results.value.mapValues { (_, v) -> v.copy(saved = false) }
    }

    fun entryFor(result: OcrResult): HistoryEntry = HistoryEntry(
        id = result.id,
        name = result.sourceName,
        origin = result.origin.name,
        createdAt = result.createdAt,
        language = result.language.code,
        blocks = result.blocks.map {
            StoredBlock(it.text, listOf(it.rect.cx, it.rect.cy, it.rect.w, it.rect.h, it.rect.angle), it.score, it.language.code)
        },
        override = result.override,
    )

    /** Source pixels of the job that produced [resultId]; null when unknown. */
    fun sourceForResult(resultId: String): SourceImage? = synchronized(jobs) {
        jobs.values.firstOrNull { it.resultId == resultId }?.source
    }

    // ----------------------------------------------------------------- private

    private fun isActiveJob(jobId: String) = jobs[jobId]?.isActive == true

    private fun publish(job: ActiveJob) {
        // ActiveJob is mutable for the pipeline worker, so always publish a
        // snapshot. StateFlow will otherwise keep the same object reference
        // and Compose will miss intermediate stage transitions.
        if (job.kind == ActiveJob.Kind.SINGLE) {
            _singleJob.value = job.copy()
        }
        updateQueueItem(job.jobId) { it.copy(status = job.status, resultId = job.resultId) }
    }

    private fun updateQueueItem(jobId: String, transform: (BatchItem) -> BatchItem) {
        _queue.value = _queue.value.map { if (it.jobId == jobId) transform(it) else it }
    }

    private fun dispatchNext() {
        if (_queueMode.value != QueueMode.RUNNING) return
        if (_singleJob.value?.isActive == true || runJob?.isActive == true) return
        val next = _queue.value.firstOrNull { it.status == JobStatus.WAITING }
        if (next == null) {
            refreshFinishedLocked()
            return
        }
        runJob = scope.launch { runPipeline(next.jobId) }.also { worker ->
            worker.invokeOnCompletion {
                scope.launch {
                    if (runJob === worker) runJob = null
                    if (_queueMode.value == QueueMode.RUNNING) dispatchNext()
                }
            }
        }
    }

    private fun refreshFinishedLocked() {
        val items = _queue.value
        _queueMode.value =
            if (items.isNotEmpty() && items.all { jobs[it.jobId]?.isTerminal == true }) QueueMode.FINISHED
            else QueueMode.IDLE
    }

    private suspend fun runPipeline(jobId: String) {
        engineMutex.withLock {
            val job = synchronized(jobs) { jobs[jobId] } ?: return
            val cancel = cancelFlags.getOrPut(jobId) { AtomicBoolean(false) }
            job.status = JobStatus.PREPARING
            publish(job)
            try {
                val (blocks, outcome) = engine.recognize(job.source, { stage ->
                    job.status = if (cancel.get()) JobStatus.CANCEL_REQUESTED else when (stage) {
                        OcrStage.PREPARING -> JobStatus.PREPARING
                        OcrStage.DETECTING -> JobStatus.DETECTING
                        OcrStage.READING -> JobStatus.READING
                    }
                    publish(job)
                }, cancel)

                if (cancel.get()) {
                    // Cancellation won the race: never publish or save a result.
                    job.status = JobStatus.CANCELED
                } else when (outcome) {
                    OcrOutcome.DONE -> {
                        val final = blocks.copy(
                            id = "doc-" + UUID.randomUUID(),
                            createdAt = System.currentTimeMillis(),
                        )
                        val saved = if (job.saveHistory) {
                            runCatching {
                                history.add(entryFor(final).copy(sourceWidth = job.source.width, sourceHeight = job.source.height), snapshotBitmap(job.source))
                            }.isSuccess
                        } else false
                        _results.value = _results.value + (final.id to final.copy(saved = saved))
                        job.resultId = final.id
                        job.status = JobStatus.DONE
                    }
                    OcrOutcome.EMPTY -> job.status = JobStatus.EMPTY
                    OcrOutcome.FAILED -> job.status = JobStatus.FAILED
                }
            } catch (t: Throwable) {
                job.status = if (cancel.get()) JobStatus.CANCELED else {
                    _lastOutcomeMessage.value = t.message ?: t.javaClass.simpleName
                    JobStatus.FAILED
                }
            } finally {
                cancelFlags.remove(jobId)
                publish(job)
                if (job.kind == ActiveJob.Kind.SINGLE) {
                    _singleJob.value = job.copy()
                } else {
                    if (_queue.value.all { jobs[it.jobId]?.isTerminal == true }) {
                        _queueMode.value = QueueMode.FINISHED
                    } else if (_queueMode.value == QueueMode.PAUSE_REQUESTED) {
                        _queueMode.value = QueueMode.PAUSED
                    }
                }
            }
        }
    }

    private fun snapshotBitmap(source: SourceImage): Bitmap? = runCatching {
        val bmp = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(source.pixels, 0, source.width, 0, 0, source.width, source.height)
        val maxSide = 320
        val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
        val out = if (scale < 1f) {
            val scaled = Bitmap.createScaledBitmap(
                bmp,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true,
            )
            bmp.recycle()
            scaled
        } else bmp
        out
    }.getOrNull()
}
