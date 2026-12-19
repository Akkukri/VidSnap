package com.example.vidsnap.data

import android.content.Context
import android.util.Log
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import java.io.File

/** Dipanggil dari Python (bridge.py) untuk melaporkan progress. Harus public. */
class ProgressCallback(private val block: (String) -> Unit) {
    fun onProgress(json: String) {
        block(json)
    }
}

/** Satu-satunya tempat Kotlin berbicara dengan Python. */
object PythonBridge {
    private lateinit var bridge: PyObject

    /** Menjalankan ffmpeg dengan LD_LIBRARY_PATH yang benar dan mengembalikan outputnya. */
    private fun runFfmpeg(libDir: String, ffmpeg: File, vararg args: String): String {
        return try {
            val pb = ProcessBuilder(listOf(ffmpeg.absolutePath) + args)
            pb.environment()["LD_LIBRARY_PATH"] = libDir
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            out
        } catch (e: Exception) {
            "gagal: ${e.message}"
        }
    }

    fun init(context: Context) {
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(context))
        }
        bridge = Python.getInstance().getModule("bridge")

        // FFmpeg (opsional): taruh binary-nya sebagai app/src/main/jniLibs/<abi>/libffmpeg.so
        val libDir = context.applicationInfo.nativeLibraryDir
        val ffmpeg = File(libDir, "libffmpeg.so")

        // ---- DIAGNOSTIK SEMENTARA (hapus setelah masalah trimming selesai) ----
        if (ffmpeg.exists()) {
            val version = runFfmpeg(libDir, ffmpeg, "-hide_banner", "-version")
            Log.w(
                "VidSnapFFmpeg",
                version.lineSequence().firstOrNull { it.startsWith("configuration:") } ?: "tidak ada baris configuration",
            )

            val protocols = runFfmpeg(libDir, ffmpeg, "-hide_banner", "-protocols")
                .lines().map { it.trim() }
                .filter { it in setOf("http", "https", "tls", "tcp", "file", "crypto") }
            Log.w("VidSnapFFmpeg", "protocols: ${protocols.joinToString(",")}")

            val encoders = runFfmpeg(libDir, ffmpeg, "-hide_banner", "-encoders")
                .lines()
                .filter { it.contains("264") || it.contains(" aac") || it.contains("mp3") || it.contains("mpeg4") }
                .joinToString(" | ") { it.trim() }
            Log.w("VidSnapFFmpeg", "encoders: $encoders")
        }
        // ---- akhir diagnostik ----

        Log.w("VidSnapFFmpeg", "path=${ffmpeg.absolutePath} exists=${ffmpeg.exists()}")
        bridge.callAttr("setup", if (ffmpeg.exists()) ffmpeg.absolutePath else null, null, null)
    }

    fun detectPlatform(url: String): Platform? =
        Platform.fromKey(bridge.callAttr("detect", url)?.toString())

    fun getVideoInfo(url: String): InfoResult {
        val o = JSONObject(bridge.callAttr("info_json", url).toString())
        if (!o.optBoolean("ok")) {
            return InfoResult.Err(o.optString("error", "Gagal mengambil info video."))
        }
        val resArr = o.getJSONArray("resolutions")
        val resolutions = (0 until resArr.length()).map {
            val r = resArr.getJSONObject(it)
            ResolutionOption(
                height = r.getInt("height"),
                label = r.getString("label"),
                sizeAutoText = r.optString("size_auto_text", "-"),
                sizeMuteText = r.optString("size_mute_text", "-"),
            )
        }
        val audArr = o.getJSONArray("audio_options")
        val audios = (0 until audArr.length()).map {
            val a = audArr.getJSONObject(it)
            AudioOption(a.getInt("bitrate"), a.getString("label"), a.optString("size_text", "-"))
        }
        return InfoResult.Ok(
            VideoInfo(
                title = o.optString("title", "Video"),
                thumbnail = o.str("thumbnail"),
                channel = o.str("channel"),
                durationSec = o.optInt("duration", 0),
                durationText = o.optString("duration_text", "00:00:00"),
                viewCount = if (o.isNull("view_count")) null else o.optLong("view_count"),
                resolutions = resolutions,
                audioOptions = audios,
                hasFfmpeg = o.optBoolean("has_ffmpeg", false),
            )
        )
    }

    /** Memblokir sampai selesai: panggil dari thread IO, bukan thread utama. */
    fun download(id: String, item: DownloadItem, outDir: String, cb: ProgressCallback): DownloadResult {
        val raw = bridge.callAttr(
            "download_json",
            id, item.url, item.mode.key, item.height, item.bitrate,
            item.trimStart, item.trimEnd, outDir, cb,
        ).toString()
        val o = JSONObject(raw)
        return DownloadResult(
            ok = o.optBoolean("ok"),
            file = o.str("file"),
            title = o.str("title"),
            sizeText = o.str("size_text"),
            error = o.str("error"),
            cancelled = o.optBoolean("cancelled", false),
            warning = o.str("warning"),
        )
    }

    fun cancel(id: String) {
        bridge.callAttr("cancel", id)
    }
}