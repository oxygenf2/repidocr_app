package io.github.oxygenf2.repidocr_app

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oxygenf2.repidocr_app.data.HistoryRepository
import io.github.oxygenf2.repidocr_app.ocr.*
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Real bundled-model/device checks; test history lives in an isolated folder. */
@RunWith(AndroidJUnit4::class)
class OcrDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun source(blank: Boolean = false): SourceImage {
        val bitmap = Bitmap.createBitmap(917, 2048, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        if (!blank) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 44f }
            val canvas = Canvas(bitmap)
            listOf("Hello World 12345", "\u79bb\u7ebf\u6587\u5b57\u8bc6\u522b\u6d4b\u8bd5", "Short", "END 9876543210")
                .zip(listOf(100f, 740f, 950f, 1880f)).forEach { (text, y) -> canvas.drawText(text, 45f, y, paint) }
        }
        return AppViewModel.bitmapToSource(bitmap, "device-regression.png", SourceOrigin.IMPORT).also { bitmap.recycle() }
    }

    @Test fun actualModelsAcrossProviders() = runBlocking {
        val engine = OcrEngine(context, ModelStore(context))
        try {
            for (provider in listOf(OcrBackend.CPU, OcrBackend.XNNPACK, OcrBackend.NNAPI, OcrBackend.AUTO)) {
                val loaded = try {
                    engine.ensureLoaded(provider, provider, force = true)
                } catch (e: BackendUnavailableException) {
                    // Explicit unavailable accelerators are a supported outcome.
                    assertTrue(provider == OcrBackend.NNAPI || provider == OcrBackend.XNNPACK)
                    android.util.Log.i("repidocr-test", "$provider unavailable: ${e.message}")
                    continue
                }
                val (result, outcome) = engine.recognize(source(), {}, AtomicBoolean(false))
                assertEquals("$provider outcome", OcrOutcome.DONE, outcome)
                assertEquals("$provider line count", 4, result.blocks.size)
                assertTrue("$provider English", result.fullText.contains("Hello World 12345"))
                assertTrue("$provider Chinese", result.fullText.contains("\u79bb\u7ebf\u6587\u5b57\u8bc6\u522b\u6d4b\u8bd5"))
                assertTrue("$provider padded short line", result.fullText.contains("Short"))
                assertTrue("$provider bottom tile", result.fullText.contains("END 9876543210"))
                assertTrue(result.blocks.last().rect.cy > 1800)
                android.util.Log.i("repidocr-test", "$provider effective=${loaded.backends}; four lines passed")
            }
        } finally { engine.close() }
    }

    @Test fun latinRecognizerBundle() = runBlocking {
        val engine = OcrEngine(context, ModelStore(context))
        try {
            val loaded = engine.ensureLoaded(OcrBackend.CPU, OcrBackend.CPU, force = true, language = OcrLanguage.LATIN)
            assertEquals(OcrLanguage.LATIN, loaded.language)
            val bitmap = Bitmap.createBitmap(917, 2048, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 44f }
            val canvas = Canvas(bitmap)
            listOf("Bonjour le monde 12345", "\u00dcber gro\u00dfe Stra\u00dfen")
                .zip(listOf(220f, 740f)).forEach { (text, y) -> canvas.drawText(text, 45f, y, paint) }
            val (result, outcome) = engine.recognize(
                AppViewModel.bitmapToSource(bitmap, "latin-regression.png", SourceOrigin.IMPORT),
                {}, AtomicBoolean(false),
            )
            bitmap.recycle()
            assertEquals("latin outcome", OcrOutcome.DONE, outcome)
            assertTrue("French line", result.fullText.contains("Bonjour"))
            assertTrue("German umlaut and sharp-s", result.fullText.contains("Stra\u00dfen"))
            android.util.Log.i("repidocr-test", "latin bundle: ${result.blocks.size} lines passed")
            assertEquals("latin language metadata", OcrLanguage.LATIN, result.language)
        } finally { engine.close() }
    }

    /**
     * Per-line Latin routing: with the Chinese bundle as base, pure-Latin
     * lines are re-recognized against the Latin bundle (canonical accented letters)
     * while CJK and mixed lines keep the base result. Verifies the routing
     * behavior, per-block language tags, and the secondary bundle presence.
     */
    @Test fun perLineLatinRouting() = runBlocking {
        val engine = OcrEngine(context, ModelStore(context))
        try {
            val loaded = engine.ensureLoaded(OcrBackend.CPU, OcrBackend.CPU, force = true)
            assertEquals("secondary bundle", OcrLanguage.LATIN, loaded.secondary)

            val bitmap = Bitmap.createBitmap(917, 2048, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 44f }
            val canvas = Canvas(bitmap)
            listOf(
                "Bonjour le monde 12345", // French basic
                "Na\u00efve c\u0153ur \u00e0 Paris", // chars the Chinese dict cannot emit
                "\u00dcber gro\u00dfe Stra\u00dfen", // German
                "\u79bb\u7ebf\u6587\u5b57\u8bc6\u522b\u6d4b\u8bd5", // Chinese
                "\u4e2d\u6587 mixed with English", // CJK + Latin line
            ).zip(listOf(150f, 480f, 810f, 1140f, 1470f))
                .forEach { (text, y) -> canvas.drawText(text, 45f, y, paint) }
            val img = AppViewModel.bitmapToSource(bitmap, "latin-routing.png", SourceOrigin.IMPORT)
            bitmap.recycle()

            val (result, outcome) = engine.recognize(img, {}, AtomicBoolean(false))
            assertEquals(OcrOutcome.DONE, outcome)

            fun blockContaining(fragment: String) =
                result.blocks.firstOrNull { it.text.contains(fragment) }

            // Pure-Latin lines took the Latin rerun: canonical diacritics.
            assertEquals(OcrLanguage.LATIN, blockContaining("c\u0153ur")?.language)
            assertEquals(OcrLanguage.LATIN, blockContaining("Stra\u00dfen")?.language)
            // CJK and mixed lines keep the base result.
            val chinese = blockContaining("\u79bb\u7ebf\u6587\u5b57\u8bc6\u522b\u6d4b\u8bd5")
            assertEquals(OcrLanguage.CHINESE, chinese?.language)
            val mixed = blockContaining("mixed")
            assertEquals(OcrLanguage.CHINESE, mixed?.language)
            assertTrue("mixed line keeps CJK", mixed?.text?.contains("\u4e2d\u6587") == true)
            // The document-level language stays the base bundle.
            assertEquals(OcrLanguage.CHINESE, result.language)
        } finally { engine.close() }
    }

    @Test fun queuePauseResumeEmptyRetryCancelAndHistory() = runBlocking {
        val folder = File(context.cacheDir, "ocr-test-${System.nanoTime()}").apply { mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = folder }
        val history = HistoryRepository(isolated)
        val engine = OcrEngine(context, ModelStore(context))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val jobs = JobCoordinator(scope, engine, history)
        suspend fun awaitCondition(test: () -> Boolean) = withTimeout(30_000) { while (!test()) delay(20) }
        try {
            engine.ensureLoaded(OcrBackend.CPU, OcrBackend.CPU)
            val text = source()
            withContext(Dispatchers.Main) {
                jobs.enqueue(listOf(text, source(blank = true), text))
                jobs.startQueue(saveHistory = true)
                jobs.pauseQueue()
            }
            awaitCondition { jobs.queueMode.value == QueueMode.PAUSED && jobs.queue.value.first().status == JobStatus.DONE }
            assertEquals(listOf(JobStatus.DONE, JobStatus.WAITING, JobStatus.WAITING), jobs.queue.value.map { it.status })
            withContext(Dispatchers.Main) { jobs.resumeQueue() }
            awaitCondition { jobs.queueMode.value == QueueMode.FINISHED }
            assertEquals(listOf(JobStatus.DONE, JobStatus.EMPTY, JobStatus.DONE), jobs.queue.value.map { it.status })
            assertNull("Batch completion must not force navigation", jobs.openResultEvent.value)
            assertEquals(2, history.loadAll().size)
            assertTrue(history.loadAll().all { it.sourceWidth == 917 && it.sourceHeight == 2048 })
            val retryId = jobs.queue.value[1].jobId
            withContext(Dispatchers.Main) {
                jobs.retryItem(retryId)
                jobs.startQueue(saveHistory = false)
            }
            awaitCondition { jobs.queueMode.value == QueueMode.FINISHED }
            assertEquals(JobStatus.EMPTY, jobs.queue.value[1].status)
            withContext(Dispatchers.Main) {
                assertTrue(jobs.startSingle(text, saveHistory = true))
                assertFalse("Duplicate submit rejected", jobs.startSingle(text, saveHistory = true))
                jobs.cancelSingle()
            }
            awaitCondition { jobs.singleJob.value?.status == JobStatus.CANCELED }
            assertEquals("Canceled job must not save", 2, history.loadAll().size)
            val original = history.loadAll().first()
            assertTrue(history.updateOverride(original.id, "Corrected text"))
            val corrected = history.loadAll().first()
            assertEquals("Corrected text", corrected.fullText)
            assertEquals(original.blocks, corrected.blocks)
            File(folder, "history.json").writeText("invalid JSON")
            assertTrue("Read failures propagate", runCatching { history.loadAll() }.isFailure)
            assertTrue("Failed reads cannot overwrite history", runCatching { history.add(original, null) }.isFailure)
            assertEquals("invalid JSON", File(folder, "history.json").readText())
        } finally {
            scope.cancel()
            engine.close()
            folder.deleteRecursively()
        }
    }
}
