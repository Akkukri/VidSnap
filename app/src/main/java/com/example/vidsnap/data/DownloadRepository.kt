package com.example.vidsnap.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Pusat data download: antrean (In Progress) + riwayat (History).
 * UI hanya membaca [items]; semua perubahan lewat fungsi di sini.
 */
class DownloadRepository private constructor(private val app: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2) // maksimal 2 download berjalan bersamaan
    private val jobs = ConcurrentHashMap<String, Job>()
    private val lastEmit = ConcurrentHashMap<String, Long>()
    private val prefs = app.getSharedPreferences("vidsnap_history", Context.MODE_PRIVATE)

    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    init {
        load()
    }

    fun enqueue(
        url: String,
        platform: Platform,
        mode: DownloadMode,
        title: String?,
        thumbnail: String?,
        height: Int?,
        bitrate: Int,
        trim: Pair<Double, Double>?,
        detail: String,
    ): String {
        val id = UUID.randomUUID().toString()
        val item = DownloadItem(
            id = id,
            url = url,
            platform = platform,
            title = title ?: "${platform.label} link",
            mode = mode,
            detail = detail,
            thumbnail = thumbnail,
            height = height,
            bitrate = bitrate,
            trimStart = trim?.first,
            trimEnd = trim?.second,
        )
        _items.update { it + item }
        start(id)
        return id
    }

    fun retry(id: String) {
        mark(id) {
            it.copy(
                status = Status.QUEUED, percent = 0f, error = null, speed = null, eta = null,
                createdAt = System.currentTimeMillis(),
            )
        }
        persist()
        start(id)
    }

    fun cancel(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (item.status == Status.QUEUED) {
            jobs[id]?.cancel()
            remove(id)
        } else {
            PythonBridge.cancel(id) // hasilnya ditangani di run()
        }
    }

    fun cancelAll() {
        _items.value.filter { it.isActive }.forEach { cancel(it.id) }
    }

    fun deleteFromHistory(id: String, deleteFile: Boolean) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (deleteFile) FileSaver.delete(app, item.savedUri)
        remove(id)
    }

    fun clearHistory() {
        _items.value.filter { !it.isActive }.forEach { /* hanya daftar, file tetap ada */ remove(it.id) }
    }

    /* ------------------------------------------------------------------ */

    private fun start(id: String) {
        jobs[id] = scope.launch {
            gate.withPermit { run(id) }
        }
    }

    private fun run(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        mark(id) { it.copy(status = Status.DOWNLOADING) }

        val tmpDir = File(app.getExternalFilesDir(null) ?: app.filesDir, "tmp").apply { mkdirs() }
        val result = try {
            PythonBridge.download(id, item, tmpDir.absolutePath, ProgressCallback { onProgress(id, it) })
        } catch (e: Exception) {
            DownloadResult(ok = false, error = e.message ?: "Terjadi kesalahan.")
        }

        when {
            result.cancelled -> remove(id)
            result.ok && result.file != null -> {
                val saved = FileSaver.saveToDownloads(app, File(result.file))
                if (saved != null) {
                    mark(id) {
                        it.copy(
                            status = Status.DONE,
                            percent = 100f,
                            title = result.title ?: it.title,
                            sizeText = result.sizeText,
                            savedUri = saved.toString(),
                            detail = if (result.warning != null) it.detail + " · mode cadangan" else it.detail,
                            speed = null, eta = null,
                            createdAt = System.currentTimeMillis(),
                        )
                    }
                } else {
                    mark(id) { it.copy(status = Status.FAILED, error = "Gagal menyimpan ke folder Downloads.") }
                }
            }
            else -> mark(id) { it.copy(status = Status.FAILED, error = result.error ?: "Download gagal.") }
        }
        persist()
        jobs.remove(id)
    }

    private fun onProgress(id: String, json: String) {
        val o = JSONObject(json)
        val status = o.optString("status")
        val now = System.currentTimeMillis()
        if (status == "downloading") {
            if (now - (lastEmit[id] ?: 0L) < 250L) return // batasi frekuensi update UI
            lastEmit[id] = now
        }
        mark(id) { cur ->
            when (status) {
                "downloading" -> cur.copy(
                    status = Status.DOWNLOADING,
                    percent = o.optDouble("percent", 0.0).toFloat(),
                    downloaded = o.optLong("downloaded", 0L),
                    total = if (o.isNull("total")) null else o.optLong("total"),
                    speed = if (o.isNull("speed")) null else o.optDouble("speed"),
                    eta = if (o.isNull("eta")) null else o.optInt("eta"),
                    title = o.str("title")?.takeIf { it.isNotBlank() } ?: cur.title,
                )
                "processing" -> cur.copy(status = Status.PROCESSING, percent = 100f, speed = null, eta = null)
                else -> cur
            }
        }
    }

    private fun mark(id: String, transform: (DownloadItem) -> DownloadItem) {
        _items.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    private fun remove(id: String) {
        _items.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    private fun persist() {
        val arr = JSONArray()
        _items.value
            .filter { it.status == Status.DONE || it.status == Status.FAILED }
            .forEach { arr.put(it.toJson()) }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    private fun load() {
        val raw = prefs.getString("items", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            _items.value = (0 until arr.length()).map { downloadItemFromJson(arr.getJSONObject(it)) }
        }
    }

    companion object {
        @Volatile
        private var instance: DownloadRepository? = null

        fun get(context: Context): DownloadRepository =
            instance ?: synchronized(this) {
                instance ?: DownloadRepository(context.applicationContext).also { instance = it }
            }
    }
}