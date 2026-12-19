package com.example.vidsnap.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vidsnap.AppViewModel
import com.example.vidsnap.data.DownloadItem
import com.example.vidsnap.data.Platform
import com.example.vidsnap.data.Status
import com.example.vidsnap.ui.components.DownloadsButton
import com.example.vidsnap.ui.components.Ico
import com.example.vidsnap.ui.components.LinkBox
import com.example.vidsnap.ui.components.ModeCards
import com.example.vidsnap.ui.components.PlatformLogo
import com.example.vidsnap.ui.components.ProgressBar
import com.example.vidsnap.ui.components.VText
import com.example.vidsnap.ui.theme.BrandBrush
import com.example.vidsnap.ui.theme.ProgressBrush
import com.example.vidsnap.ui.theme.VColors
import com.example.vidsnap.ui.theme.dpx
import com.example.vidsnap.ui.theme.panel

@Composable
fun HomeScreen(vm: AppViewModel) {
    val items by vm.repo.items.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val autoItem = items.firstOrNull { it.id == vm.autoItemId }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // ---- App bar ----
        Row(
            Modifier.fillMaxWidth().height(168.dpx).padding(horizontal = 60.dpx),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(88.dpx).clip(RoundedCornerShape(28.dpx)).background(BrandBrush),
                    contentAlignment = Alignment.Center,
                ) { Ico(Icons.Outlined.FileDownload, 48, Color.White) }
                Spacer(Modifier.width(24.dpx))
                VText("VidSnap", 58, weight = FontWeight.Bold)
            }
            DownloadsButton(items.count { it.isActive }) { vm.openDownloads(0) }
        }

        // ---- Isi ----
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 60.dpx, end = 60.dpx, top = 24.dpx, bottom = 60.dpx),
            verticalArrangement = Arrangement.spacedBy(80.dpx),
        ) {
            SupportedServices()

            Column(verticalArrangement = Arrangement.spacedBy(36.dpx)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dpx)) {
                    VText("Download videos & photos", 66, weight = FontWeight.Bold, lineHeight = 80)
                    VText("Paste a link from your favorite platform", 40, VColors.Muted)
                }
                LinkBox(
                    value = vm.link,
                    onValueChange = vm::onLinkChange,
                    onPaste = {
                        val text = clipboard.getText()?.text
                        if (!text.isNullOrBlank()) vm.onPaste(text)
                    },
                    onClear = vm::clearLink,
                    onGo = vm::onGo,
                )
                vm.linkError?.let { VText(it, 34, VColors.Err) }
                if (autoItem != null) DetectedCard(autoItem)
            }

            ModeCards(vm.mode) { vm.mode = it }

            if (autoItem == null) InfoCard()
        }
    }
}

@Composable
private fun SupportedServices() {
    Column(verticalArrangement = Arrangement.spacedBy(28.dpx)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VText("Supported Service", 42, weight = FontWeight.Bold)
            VText("4 platforms", 34, VColors.Muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dpx)) {
            Platform.entries.forEach { p ->
                Column(
                    Modifier.weight(1f).panel(44).padding(vertical = 40.dpx),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dpx),
                ) {
                    PlatformLogo(p, 104.dpx)
                    VText(p.label, 32, weight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

/** Kartu status untuk link Facebook/Instagram/TikTok yang langsung diunduh. */
@Composable
private fun DetectedCard(item: DownloadItem) {
    val (subtitle, color) = when (item.status) {
        Status.QUEUED -> "Waiting in queue" to VColors.Muted
        Status.DOWNLOADING -> "Downloading · ${item.percent.toInt()}%" to VColors.Ok
        Status.PROCESSING -> "Processing…" to VColors.Accent
        Status.DONE -> "Saved to Downloads/VidSnap" to VColors.Ok
        Status.FAILED -> (item.error ?: "Download failed") to VColors.Err
    }
    Row(
        Modifier
            .fillMaxWidth()
            .panel(44, VColors.Surface, VColors.Ok.copy(alpha = 0.5f), 2)
            .padding(horizontal = 40.dpx, vertical = 36.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlatformLogo(item.platform, 96.dpx)
        Spacer(Modifier.width(28.dpx))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dpx)) {
            VText("${item.platform.label} link detected", 42, weight = FontWeight.Bold, maxLines = 1)
            VText(subtitle, 34, color, FontWeight.Medium, maxLines = 2)
            ProgressBar(item.percent / 100f, if (item.status == Status.PROCESSING) androidx.compose.ui.graphics.SolidColor(VColors.Accent) else ProgressBrush)
        }
    }
}

@Composable
private fun InfoCard() {
    Row(
        Modifier
            .fillMaxWidth()
            .panel(44, VColors.Primary.copy(alpha = 0.12f), VColors.Primary.copy(alpha = 0.35f), 2)
            .padding(horizontal = 40.dpx, vertical = 36.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(Icons.Outlined.Info, 60, VColors.Accent)
        Spacer(Modifier.width(28.dpx))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dpx)) {
            VText("YouTube: choose resolution and trim your clip.", 34)
            VText("Facebook, Instagram & TikTok: download starts instantly.", 34, VColors.Muted)
        }
    }
}
