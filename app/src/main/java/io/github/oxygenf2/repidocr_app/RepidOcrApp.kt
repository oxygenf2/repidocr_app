package io.github.oxygenf2.repidocr_app

import android.app.Application
import android.content.Context
import io.github.oxygenf2.repidocr_app.data.HistoryRepository
import io.github.oxygenf2.repidocr_app.data.SettingsRepository
import io.github.oxygenf2.repidocr_app.ocr.JobCoordinator
import io.github.oxygenf2.repidocr_app.ocr.ModelStore
import io.github.oxygenf2.repidocr_app.ocr.OcrEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency graph — small app, no DI framework needed. */
class AppGraph(context: Context, scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) {
    val appScope: CoroutineScope = scope
    val settings: SettingsRepository = SettingsRepository(context)
    val history: HistoryRepository = HistoryRepository(context)
    val engine: OcrEngine = OcrEngine(context, ModelStore(context))
    val jobs: JobCoordinator = JobCoordinator(scope, engine, history)
}

class RepidOcrApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
