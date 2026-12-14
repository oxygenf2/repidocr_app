package io.github.oxygenf2.repidocr_app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class StoredBlock(
    val text: String,
    // Flat rect: cx, cy, w, h, angle in original-image pixels.
    val rect: List<Float>,
    val score: Float,
    // OcrLanguage code (zh | latin) that decoded this line; "zh" is the fallback for rows stored before the language field existed.
    val language: String = "zh",
)

@Serializable
data class HistoryEntry(
    val id: String,
    val name: String,
    val origin: String, // CAMERA | IMPORT
    val createdAt: Long,
    val blocks: List<StoredBlock>,
    val override: String? = null,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    // OcrLanguage code (zh | latin) of the recognizer; "zh" is the fallback for records stored before the language field existed.
    val language: String = "zh",
) {
    val fullText: String get() = override ?: blocks.joinToString("\n\n") { it.text }
}

/** Snapshot bitmap (downscaled) for a history record; null when unavailable. */
class HistoryRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Mutex()
    private val file: File get() = File(context.filesDir, "history.json")
    private val snapshotDir: File get() = File(context.filesDir, "history").apply { mkdirs() }

    companion object {
        const val MAX_RECORDS = 500
    }

    suspend fun loadAll(): List<HistoryEntry> = withContext(Dispatchers.IO) {
        lock.withLock { readList() }
    }

    /** Appends a new record; enforces the most-recent-500 policy after success. */
    suspend fun add(entry: HistoryEntry, sourceSnapshot: Bitmap?) = lock.withLock {
        withContext(Dispatchers.IO) {
            val list = readList()
            val mutable = list.toMutableList()
            mutable.add(0, entry)
            while (mutable.size > MAX_RECORDS) {
                val removed = mutable.removeAt(mutable.size - 1)
                snapshotFile(removed.id).delete()
            }
            if (sourceSnapshot != null) saveSnapshot(entry.id, sourceSnapshot)
            writeList(mutable)
        }
    }

    suspend fun updateOverride(id: String, override: String?): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val list = runCatching { readList() }.getOrElse { return@withContext false }
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@withContext false
            val updated = listOf(list[idx].copy(override = override)) + list.minus(list[idx])
            writeList(updated)
            true
        }
    }

    suspend fun delete(id: String) = lock.withLock {
        withContext(Dispatchers.IO) {
            val list = runCatching { readList() }.getOrElse { return@withContext }
            writeList(list.filterNot { it.id == id })
            snapshotFile(id).delete()
        }
    }

    suspend fun clearAll() = lock.withLock {
        withContext(Dispatchers.IO) {
            file.delete()
            snapshotDir.listFiles()?.forEach { it.delete() }
        }
    }

    fun snapshot(id: String): Bitmap? =
        BitmapFactory.decodeFile(snapshotFile(id).absolutePath)

    private fun snapshotFile(id: String) = File(snapshotDir, "$id.png")

    private fun saveSnapshot(id: String, source: Bitmap) {
        val maxSide = 320
        val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true)
        } else source
        snapshotFile(id).outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 90, it) }
        if (scaled !== source) scaled.recycle()
    }

    private fun readList(): List<HistoryEntry> =
        if (file.exists()) json.decodeFromString(file.readText()) else emptyList()

    private fun writeList(list: List<HistoryEntry>) {
        val tmp = File(context.filesDir, "history.json.tmp")
        tmp.writeText(json.encodeToString(list))
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
