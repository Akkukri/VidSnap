package com.example.vidsnap.data

import androidx.annotation.DrawableRes
import com.example.vidsnap.R
import org.json.JSONObject

enum class Platform(val key: String, val label: String, @DrawableRes val logo: Int) {
    YOUTUBE("youtube", "YouTube", R.drawable.logo_youtube),
    FACEBOOK("facebook", "Facebook", R.drawable.logo_facebook),
    INSTAGRAM("instagram", "Instagram", R.drawable.logo_instagram),
    TIKTOK("tiktok", "TikTok", R.drawable.logo_tiktok);

    companion object {
        fun fromKey(key: String?): Platform? = entries.firstOrNull { it.key == key }
    }
}

enum class DownloadMode(val key: String, val label: String, val desc: String) {
    AUTO("auto", "Auto", "Video + audio"),
    AUDIO("audio", "Audio", "Audio only"),
    MUTE("mute", "Mute", "Video only");

    companion object {
        fun fromKey(key: String?): DownloadMode = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

data class ResolutionOption(
    val height: Int,
    val label: String,
    val sizeAutoText: String,
    val sizeMuteText: String,
)

data class AudioOption(val bitrate: Int, val label: String, val sizeText: String)

data class VideoInfo(
    val title: String,
    val thumbnail: String?,
    val channel: String?,
    val durationSec: Int,
    val durationText: String,
    val viewCount: Long?,
    val resolutions: List<ResolutionOption>,
    val audioOptions: List<AudioOption>,
    val hasFfmpeg: Boolean,
)

sealed interface InfoResult {
    data class Ok(val info: VideoInfo) : InfoResult
    data class Err(val message: String) : InfoResult
}

data class DownloadResult(
    val ok: Boolean,
    val file: String? = null,
    val title: String? = null,
    val sizeText: String? = null,
    val error: String? = null,
    val cancelled: Boolean = false,
    val warning: String? = null,
)

enum class Status { QUEUED, DOWNLOADING, PROCESSING, DONE, FAILED }

data class DownloadItem(
    val id: String,
    val url: String,
    val platform: Platform,
    val title: String,
    val mode: DownloadMode,
    val detail: String,
    val thumbnail: String? = null,
    val status: Status = Status.QUEUED,
    val percent: Float = 0f,
    val downloaded: Long = 0L,
    val total: Long? = null,
    val speed: Double? = null,
    val eta: Int? = null,
    val sizeText: String? = null,
    val savedUri: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    // parameter permintaan (dipakai untuk retry)
    val height: Int? = null,
    val bitrate: Int = 192,
    val trimStart: Double? = null,
    val trimEnd: Double? = null,
) {
    val isActive: Boolean
        get() = status == Status.QUEUED || status == Status.DOWNLOADING || status == Status.PROCESSING
}

/* ---------- helper JSON (org.json bawaan Android) ---------- */

fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key)

fun DownloadItem.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("url", url); put("platform", platform.key); put("title", title)
    put("mode", mode.key); put("detail", detail); put("thumbnail", thumbnail ?: JSONObject.NULL)
    put("status", status.name); put("sizeText", sizeText ?: JSONObject.NULL)
    put("savedUri", savedUri ?: JSONObject.NULL); put("error", error ?: JSONObject.NULL)
    put("createdAt", createdAt); put("height", height ?: JSONObject.NULL); put("bitrate", bitrate)
    put("trimStart", trimStart ?: JSONObject.NULL); put("trimEnd", trimEnd ?: JSONObject.NULL)
}

fun downloadItemFromJson(o: JSONObject): DownloadItem = DownloadItem(
    id = o.getString("id"),
    url = o.getString("url"),
    platform = Platform.fromKey(o.getString("platform")) ?: Platform.YOUTUBE,
    title = o.getString("title"),
    mode = DownloadMode.fromKey(o.getString("mode")),
    detail = o.getString("detail"),
    thumbnail = o.str("thumbnail"),
    status = runCatching { Status.valueOf(o.getString("status")) }.getOrDefault(Status.FAILED),
    percent = if (o.optString("status") == Status.DONE.name) 100f else 0f,
    sizeText = o.str("sizeText"),
    savedUri = o.str("savedUri"),
    error = o.str("error"),
    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    height = if (o.isNull("height")) null else o.optInt("height"),
    bitrate = o.optInt("bitrate", 192),
    trimStart = if (o.isNull("trimStart")) null else o.optDouble("trimStart"),
    trimEnd = if (o.isNull("trimEnd")) null else o.optDouble("trimEnd"),
)
