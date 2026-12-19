package com.example.vidsnap

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vidsnap.data.DownloadMode
import com.example.vidsnap.data.DownloadRepository
import com.example.vidsnap.data.InfoResult
import com.example.vidsnap.data.Platform
import com.example.vidsnap.data.PythonBridge
import com.example.vidsnap.data.Status
import com.example.vidsnap.data.VideoInfo
import com.example.vidsnap.ui.components.SnackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object YouTube : Screen
    data object Downloads : Screen
}

data class YtUiState(
    val url: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val info: VideoInfo? = null,
    val selectedHeight: Int? = null,
    val selectedBitrate: Int = 192,
    val trimOn: Boolean = false,
    val sH: String = "00", val sM: String = "00", val sS: String = "00",
    val eH: String = "00", val eM: String = "00", val eS: String = "00",
)

data class TrimSummary(val text: String, val isError: Boolean)

private fun two(n: Int) = n.toString().padStart(2, '0')
fun hms(sec: Int) = "${two(sec / 3600)}:${two(sec % 3600 / 60)}:${two(sec % 60)}"
fun clipText(sec: Int): String {
    val h = sec / 3600
    val m = sec % 3600 / 60
    val s = sec % 60
    return buildString {
        if (h > 0) append("${h}h ")
        if (m > 0 || h > 0) append("${m}m ")
        append("${s}s")
    }
}

private fun secOf(h: String, m: String, s: String): Int =
    (h.toIntOrNull() ?: 0) * 3600 + (m.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)

private fun clamp59(v: String): String = if ((v.toIntOrNull() ?: 0) > 59) "59" else v

/**
 * Otak aplikasi: menyimpan state semua layar dan memutuskan alur
 * (link YouTube -> halaman YouTube, link FB/IG/TikTok -> langsung download).
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    val repo = DownloadRepository.get(app)

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    private var previous: Screen = Screen.Home

    // ---- Home ----
    var link by mutableStateOf("")
        private set
    var mode by mutableStateOf(DownloadMode.AUTO)
    var linkError by mutableStateOf<String?>(null)
        private set
    var autoItemId by mutableStateOf<String?>(null)
        private set
    var snack by mutableStateOf<SnackInfo?>(null)

    // ---- YouTube ----
    var yt by mutableStateOf(YtUiState())
        private set

    // ---- Downloads ----
    var downloadsTab by mutableIntStateOf(0)
    var historyFilter by mutableStateOf<Platform?>(null)

    /* ============================ Navigasi ============================ */

    fun openDownloads(tab: Int = 0) {
        if (screen != Screen.Downloads) previous = screen
        downloadsTab = tab
        screen = Screen.Downloads
    }

    fun back() {
        when (screen) {
            Screen.Downloads -> screen = previous
            Screen.YouTube -> {
                link = ""
                linkError = null
                screen = Screen.Home
            }
            Screen.Home -> Unit
        }
    }

    /* ============================ Home ============================ */

    fun onLinkChange(newText: String) {
        val old = link
        link = newText
        linkError = null
        // Teks bertambah banyak sekaligus = hasil paste dari keyboard
        if (newText.length - old.length >= 10) handleLink()
    }

    fun onPaste(text: String) {
        link = text.trim()
        linkError = null
        handleLink()
    }

    fun onGo() = handleLink()

    fun clearLink() {
        link = ""
        linkError = null
    }

    /** Mengenali platform lalu menentukan alurnya. */
    fun handleLink() {
        val url = link.trim()
        if (url.isEmpty()) return
        viewModelScope.launch {
            val platform = withContext(Dispatchers.IO) { PythonBridge.detectPlatform(url) }
            when (platform) {
                null -> linkError = "Link tidak didukung. Gunakan link YouTube, Facebook, Instagram, atau TikTok."
                Platform.YOUTUBE -> openYoutube(url)
                else -> startAutoDownload(url, platform)
            }
        }
    }

    private fun startAutoDownload(url: String, platform: Platform) {
        // Cegah download ganda untuk link yang sama saat masih berjalan
        val existing = repo.items.value.firstOrNull { it.url == url && it.isActive }
        if (existing != null) {
            autoItemId = existing.id
            return
        }
        val id = repo.enqueue(
            url = url, platform = platform, mode = mode, title = null, thumbnail = null,
            height = null, bitrate = 192, trim = null, detail = "${mode.label} · ${mode.desc}",
        )
        autoItemId = id
        snack = SnackInfo(
            "Download started",
            "${platform.label} · ${mode.desc} · added to queue",
            "VIEW",
        ) { openDownloads(0) }
    }

    /* ============================ YouTube ============================ */

    private fun openYoutube(url: String) {
        yt = YtUiState(url = url, loading = true)
        screen = Screen.YouTube
        loadInfo(url)
    }

    fun retryInfo() {
        val url = yt.url.trim()
        yt = yt.copy(loading = true, error = null)
        loadInfo(url)
    }

    private fun loadInfo(url: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { PythonBridge.getVideoInfo(url) }
                    .getOrElse { InfoResult.Err(it.message ?: "Terjadi kesalahan.") }
            }
            yt = when (result) {
                is InfoResult.Ok -> {
                    val info = result.info
                    val defaultRes = info.resolutions.firstOrNull { it.height <= 1080 } ?: info.resolutions.firstOrNull()
                    yt.copy(loading = false, error = null, info = info, selectedHeight = defaultRes?.height)
                }
                is InfoResult.Err -> yt.copy(loading = false, error = result.message)
            }
        }
    }

    fun onYtUrlChange(text: String) { yt = yt.copy(url = text) }

    fun onYtGo() {
        link = yt.url.trim()
        handleLink()
    }

    fun setHeight(h: Int) { yt = yt.copy(selectedHeight = h) }
    fun setBitrate(b: Int) { yt = yt.copy(selectedBitrate = b) }

    fun setTrimOn(on: Boolean) {
        val info = yt.info
        var s = yt
        // Saat pertama diaktifkan, isi waktu akhir dengan durasi penuh agar langsung valid
        if (on && info != null && secOf(s.eH, s.eM, s.eS) == 0 && info.durationSec > 0) {
            val d = info.durationSec
            s = s.copy(eH = two(d / 3600), eM = two(d % 3600 / 60), eS = two(d % 60))
        }
        yt = s.copy(trimOn = on)
    }

    fun setStart(h: String, m: String, s: String) { yt = yt.copy(sH = h, sM = clamp59(m), sS = clamp59(s)) }
    fun setEnd(h: String, m: String, s: String) { yt = yt.copy(eH = h, eM = clamp59(m), eS = clamp59(s)) }

    fun trimSummary(): TrimSummary {
        val info = yt.info ?: return TrimSummary("", false)
        if (!yt.trimOn) {
            return TrimSummary("Trim off · full video (${info.durationText}) will be downloaded", false)
        }
        val s = secOf(yt.sH, yt.sM, yt.sS)
        val e = secOf(yt.eH, yt.eM, yt.eS)
        return when {
            e <= s -> TrimSummary("End time must be later than start time", true)
            info.durationSec > 0 && e > info.durationSec ->
                TrimSummary("End time exceeds video length (${info.durationText})", true)
            else -> TrimSummary("Clip: ${hms(s)} to ${hms(e)} · ${clipText(e - s)}", false)
        }
    }

    fun startYoutubeDownload() {
        val info = yt.info ?: return
        if (trimSummary().isError) return
        val audio = mode == DownloadMode.AUDIO
        val trim = if (yt.trimOn) {
            Pair(secOf(yt.sH, yt.sM, yt.sS).toDouble(), secOf(yt.eH, yt.eM, yt.eS).toDouble())
        } else null
        val height = if (audio) null else (yt.selectedHeight ?: info.resolutions.firstOrNull()?.height)
        val detail = buildString {
            if (audio) append("MP3 ${yt.selectedBitrate} kbps") else append("${height}p")
            append(" · ${mode.label}")
            if (trim != null) append(" · Clip ${clipText((trim.second - trim.first).toInt())}")
        }
        repo.enqueue(
            url = yt.url.trim(), platform = Platform.YOUTUBE, mode = mode,
            title = info.title, thumbnail = info.thumbnail, height = height,
            bitrate = yt.selectedBitrate, trim = trim, detail = detail,
        )
        snack = SnackInfo("Download started", "${info.title.take(36)} · added to queue", "VIEW") { openDownloads(0) }
    }

    fun activeCount(): Int = repo.items.value.count { it.status != Status.DONE && it.status != Status.FAILED }
}
