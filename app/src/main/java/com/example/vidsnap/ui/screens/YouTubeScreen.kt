package com.example.vidsnap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.vidsnap.AppViewModel
import com.example.vidsnap.data.DownloadMode
import com.example.vidsnap.data.Platform
import com.example.vidsnap.data.VideoInfo
import com.example.vidsnap.ui.components.DownloadsButton
import com.example.vidsnap.ui.components.GradientButton
import com.example.vidsnap.ui.components.Ico
import com.example.vidsnap.ui.components.LinkBox
import com.example.vidsnap.ui.components.ModeChips
import com.example.vidsnap.ui.components.PlatformLogo
import com.example.vidsnap.ui.components.VText
import com.example.vidsnap.ui.theme.VColors
import com.example.vidsnap.ui.theme.dpx
import com.example.vidsnap.ui.theme.panel
import com.example.vidsnap.ui.theme.spx
import com.example.vidsnap.ui.theme.platformBrush

@Composable
fun YouTubeScreen(vm: AppViewModel) {
    val items by vm.repo.items.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val st = vm.yt
    val info = st.info
    val summary = vm.trimSummary()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // ---- App bar ----
        Row(
            Modifier.fillMaxWidth().height(168.dpx).padding(start = 36.dpx, end = 60.dpx),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(96.dpx).clip(CircleShape).clickable { vm.back() },
                    contentAlignment = Alignment.Center,
                ) { Ico(Icons.AutoMirrored.Filled.ArrowBack, 56) }
                Spacer(Modifier.width(20.dpx))
                PlatformLogo(Platform.YOUTUBE, 76.dpx)
                Spacer(Modifier.width(20.dpx))
                VText("YouTube", 56, weight = FontWeight.Bold)
            }
            DownloadsButton(items.count { it.isActive }) { vm.openDownloads(0) }
        }

        // ---- Isi (bisa di-scroll) ----
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 60.dpx),
            verticalArrangement = Arrangement.spacedBy(32.dpx),
        ) {
            LinkBox(
                value = st.url,
                onValueChange = vm::onYtUrlChange,
                onPaste = {
                    val t = clipboard.getText()?.text
                    if (!t.isNullOrBlank()) vm.onPaste(t)
                },
                onClear = vm::back,
                onGo = vm::onYtGo,
            )
            ModeChips(vm.mode) { vm.mode = it }

            when {
                st.loading -> LoadingCard()
                st.error != null -> ErrorCard(st.error) { vm.retryInfo() }
                info != null -> {
                    if (!info.hasFfmpeg) FfmpegWarning()
                    VideoCard(info)
                    ResolutionPicker(vm, info)
                    TrimCard(vm, info, summary.text, summary.isError)
                }
            }
            Spacer(Modifier.height(8.dpx))
        }

        // ---- Tombol Download (menempel di bawah) ----
        val label = when {
            st.trimOn -> "Download clip"
            vm.mode == DownloadMode.AUDIO -> "Download audio"
            vm.mode == DownloadMode.MUTE -> "Download video only"
            else -> "Download"
        }
        GradientButton(
            text = label,
            icon = Icons.Outlined.FileDownload,
            enabled = info != null && !summary.isError,
            onClick = vm::startYoutubeDownload,
            modifier = Modifier.padding(horizontal = 60.dpx, vertical = 36.dpx),
        )
    }
}

@Composable
private fun LoadingCard() {
    Column(
        Modifier.fillMaxWidth().panel(48).padding(vertical = 80.dpx),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dpx),
    ) {
        CircularProgressIndicator(color = VColors.Primary2, modifier = Modifier.size(80.dpx))
        VText("Mengambil info video…", 38, VColors.Muted)
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().panel(48, VColors.Surface, VColors.Err.copy(alpha = 0.5f), 2).padding(40.dpx),
        verticalArrangement = Arrangement.spacedBy(24.dpx),
    ) {
        VText("Gagal mengambil info video", 42, weight = FontWeight.Bold)
        VText(message, 34, VColors.Err)
        VText("Coba lagi", 40, VColors.Accent, FontWeight.Bold, Modifier.clickable { onRetry() })
    }
}

@Composable
private fun FfmpegWarning() {
    Row(
        Modifier
            .fillMaxWidth()
            .panel(36, Color(0xFFF59E0B).copy(alpha = 0.12f), Color(0xFFF59E0B).copy(alpha = 0.4f), 2)
            .padding(horizontal = 32.dpx, vertical = 28.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(Icons.Outlined.Info, 48, Color(0xFFF59E0B))
        Spacer(Modifier.width(24.dpx))
        VText(
            "FFmpeg belum terpasang: Auto dibatasi ke satu file (± 360p), trimming dan MP3 tidak tersedia.",
            30, VColors.Text,
        )
    }
}

@Composable
private fun VideoCard(info: VideoInfo) {
    Row(Modifier.fillMaxWidth().panel(48).padding(36.dpx)) {
        Box(
            Modifier.size(width = 420.dpx, height = 236.dpx).clip(RoundedCornerShape(28.dpx)).background(platformBrush(Platform.YOUTUBE)),
            contentAlignment = Alignment.Center,
        ) {
            if (info.thumbnail != null) {
                AsyncImage(
                    model = info.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier.size(84.dpx).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) { Ico(Icons.Filled.PlayArrow, 44, Color.White) }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dpx)
                    .clip(RoundedCornerShape(12.dpx))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 16.dpx, vertical = 6.dpx),
            ) { VText(shortDuration(info.durationText), 28, Color.White, FontWeight.Medium) }
        }
        Spacer(Modifier.width(36.dpx))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dpx)) {
            VText(info.title, 40, weight = FontWeight.Bold, maxLines = 3, lineHeight = 48)
            info.channel?.let { VText(it, 34, VColors.Muted, maxLines = 1) }
            info.viewCount?.let { VText("${compactNumber(it)} views", 30, VColors.Muted, maxLines = 1) }
        }
    }
}

private fun shortDuration(hms: String) = if (hms.startsWith("00:")) hms.removePrefix("00:") else hms

private fun compactNumber(n: Long): String = when {
    n >= 1_000_000_000 -> "%.1fB".format(n / 1_000_000_000.0)
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fK".format(n / 1_000.0)
    else -> n.toString()
}

@Composable
private fun ResolutionPicker(vm: AppViewModel, info: VideoInfo) {
    val st = vm.yt
    val audio = vm.mode == DownloadMode.AUDIO
    val mute = vm.mode == DownloadMode.MUTE
    var expanded by remember { mutableStateOf(false) }

    val selRes = info.resolutions.firstOrNull { it.height == st.selectedHeight } ?: info.resolutions.firstOrNull()
    val selAudio = info.audioOptions.firstOrNull { it.bitrate == st.selectedBitrate } ?: info.audioOptions.firstOrNull()

    val valueText: String
    val tag: String
    val estSize: String
    if (audio) {
        valueText = selAudio?.label ?: "-"
        tag = if ((selAudio?.bitrate ?: 0) >= 320) "Best" else if ((selAudio?.bitrate ?: 0) >= 192) "High" else "Standard"
        estSize = selAudio?.sizeText ?: "-"
    } else {
        valueText = if (selRes != null) "${selRes.label} · MP4" else "-"
        val h = selRes?.height ?: 0
        tag = when {
            h >= 2160 -> "4K"
            h >= 1440 -> "2K"
            h >= 1080 -> "Full HD"
            h >= 720 -> "HD"
            else -> "SD"
        }
        estSize = (if (mute) selRes?.sizeMuteText else selRes?.sizeAutoText) ?: "-"
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dpx)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VText(if (audio) "Audio quality" else "Resolution", 38, VColors.Muted, FontWeight.Medium)
            VText(estLabel(estSize), 34, VColors.Accent, FontWeight.Medium)
        }
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(140.dpx)
                    .panel(40)
                    .clickable { expanded = true }
                    .padding(horizontal = 44.dpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(if (audio) Icons.Outlined.MusicNote else Icons.Outlined.Movie, 52, VColors.Primary2)
                Spacer(Modifier.width(22.dpx))
                VText(valueText, 44, weight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(22.dpx))
                Box(Modifier.clip(RoundedCornerShape(20.dpx)).background(VColors.Primary.copy(alpha = 0.2f)).padding(horizontal = 20.dpx, vertical = 8.dpx)) {
                    VText(tag, 28, VColors.Primary2, FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                Ico(Icons.Outlined.ExpandMore, 56, VColors.Muted)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(VColors.Surface2),
            ) {
                if (audio) {
                    info.audioOptions.forEach { a ->
                        DropdownMenuItem(
                            text = { VText("${a.label}  ·  ${estLabel(a.sizeText)}", 40) },
                            onClick = { vm.setBitrate(a.bitrate); expanded = false },
                        )
                    }
                } else {
                    info.resolutions.forEach { r ->
                        val size = if (mute) r.sizeMuteText else r.sizeAutoText
                        DropdownMenuItem(
                            text = { VText("${r.label} · MP4  ·  ${estLabel(size)}", 40) },
                            onClick = { vm.setHeight(r.height); expanded = false },
                        )
                    }
                }
            }
        }
    }
}

private fun estLabel(size: String) = if (size.startsWith("Tidak") || size == "-") "Est. size unknown" else "Est. ~$size"

@Composable
private fun TrimCard(vm: AppViewModel, info: VideoInfo, summaryText: String, summaryError: Boolean) {
    val st = vm.yt
    val on = st.trimOn
    val audio = vm.mode == DownloadMode.AUDIO

    Column(
        Modifier
            .fillMaxWidth()
            .panel(48, VColors.Surface, if (on) VColors.Primary else VColors.Stroke, if (on) 3 else 2)
            .padding(horizontal = 40.dpx, vertical = 36.dpx),
        verticalArrangement = Arrangement.spacedBy(28.dpx),
    ) {
        // Header + checkbox: fitur trimming aktif hanya jika dicentang
        Row(
            Modifier.fillMaxWidth().clickable { vm.setTrimOn(!on) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (on) {
                Box(Modifier.size(68.dpx).clip(RoundedCornerShape(20.dpx)).background(VColors.Primary), contentAlignment = Alignment.Center) {
                    Ico(Icons.Filled.Check, 42, Color.White)
                }
            } else {
                Box(Modifier.size(68.dpx).border(4.dpx, VColors.Muted, RoundedCornerShape(20.dpx)))
            }
            Spacer(Modifier.width(28.dpx))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dpx)) {
                VText(if (audio) "Trim audio" else "Trim video", 44, weight = FontWeight.Bold)
                VText("Download only the part you need", 32, VColors.Muted)
            }
            Ico(Icons.Outlined.ContentCut, 52, if (on) VColors.Primary2 else VColors.Muted)
        }

        Column(Modifier.alpha(if (on) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(24.dpx)) {
            TimeGroup("Start time", st.sH, st.sM, st.sS, on) { h, m, s -> vm.setStart(h, m, s) }
            TimeGroup("End time", st.eH, st.eM, st.eS, on) { h, m, s -> vm.setEnd(h, m, s) }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dpx))
                .background(
                    when {
                        summaryError -> VColors.Err.copy(alpha = 0.12f)
                        on -> VColors.Primary.copy(alpha = 0.15f)
                        else -> VColors.Surface2
                    }
                )
                .padding(horizontal = 28.dpx, vertical = 22.dpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(
                if (on && !summaryError) Icons.Outlined.ContentCut else Icons.Outlined.Info, 40,
                if (summaryError) VColors.Err else if (on) VColors.Accent else VColors.Muted,
            )
            Spacer(Modifier.width(18.dpx))
            VText(
                summaryText, 32,
                if (summaryError) VColors.Err else if (on) VColors.Text else VColors.Muted,
                FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun TimeGroup(title: String, h: String, m: String, s: String, enabled: Boolean, onChange: (String, String, String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dpx)) {
        VText(title, 36, VColors.Muted, FontWeight.Medium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dpx), verticalAlignment = Alignment.CenterVertically) {
            TimeBox(h, "HH", enabled, Modifier.weight(1f)) { onChange(it, m, s) }
            VText(":", 56, VColors.Muted, FontWeight.Bold)
            TimeBox(m, "MM", enabled, Modifier.weight(1f)) { onChange(h, it, s) }
            VText(":", 56, VColors.Muted, FontWeight.Bold)
            TimeBox(s, "SS", enabled, Modifier.weight(1f)) { onChange(h, m, it) }
        }
    }
}

@Composable
private fun TimeBox(value: String, caption: String, enabled: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    Column(
        modifier
            .height(150.dpx)
            .panel(32, VColors.Bg, if (enabled) VColors.Primary else VColors.Stroke, if (enabled) 3 else 2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicTextField(
            value = value,
            onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(2)) },
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = if (enabled) VColors.Text else VColors.Muted,
                fontSize = 58.spx,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(VColors.Primary2),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        VText(caption, 28, VColors.Muted)
    }
}
