package com.example.vidsnap.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.vidsnap.AppViewModel
import com.example.vidsnap.data.DownloadItem
import com.example.vidsnap.data.Platform
import com.example.vidsnap.data.Status
import com.example.vidsnap.ui.components.Ico
import com.example.vidsnap.ui.components.PlatformLogo
import com.example.vidsnap.ui.components.ProgressBar
import com.example.vidsnap.ui.components.VText
import com.example.vidsnap.ui.theme.PrimaryBrush
import com.example.vidsnap.ui.theme.ProgressBrush
import com.example.vidsnap.ui.theme.VColors
import com.example.vidsnap.ui.theme.dpx
import com.example.vidsnap.ui.theme.panel
import com.example.vidsnap.ui.theme.platformBrush
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DownloadsScreen(vm: AppViewModel) {
    val all by vm.repo.items.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }

    val active = all.filter { it.isActive }
    val history = all.filter { !it.isActive }.sortedByDescending { it.createdAt }
    val shownHistory = history.filter { vm.historyFilter == null || it.platform == vm.historyFilter }
    val tab = vm.downloadsTab

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // ---- App bar ----
        Row(
            Modifier.fillMaxWidth().height(168.dpx).padding(start = 36.dpx, end = 60.dpx),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(96.dpx).clip(CircleShape).clickable { vm.back() }, contentAlignment = Alignment.Center) {
                    Ico(Icons.AutoMirrored.Filled.ArrowBack, 56)
                }
                Spacer(Modifier.width(16.dpx))
                VText("Downloads", 58, weight = FontWeight.Bold)
            }
            // In Progress: batalkan semua. History: hapus riwayat.
            Box(
                Modifier
                    .size(120.dpx)
                    .panel(60)
                    .clickable { if (tab == 0) vm.repo.cancelAll() else confirmClear = true },
                contentAlignment = Alignment.Center,
            ) {
                Ico(if (tab == 0) Icons.Outlined.Close else Icons.Outlined.DeleteOutline, 54)
            }
        }

        Column(Modifier.weight(1f).padding(horizontal = 60.dpx), verticalArrangement = Arrangement.spacedBy(32.dpx)) {
            Tabs(tab, active.size, history.size) { vm.downloadsTab = it }

            if (tab == 0) {
                val speed = active.sumOf { it.speed ?: 0.0 }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    VText("${active.size} downloads" + if (speed > 0) " · ${fmtSpeed(speed)}" else "", 34, VColors.Muted)
                    if (active.isNotEmpty()) {
                        VText("Cancel all", 36, VColors.Accent, FontWeight.Bold, Modifier.clickable { vm.repo.cancelAll() })
                    }
                }
                if (active.isEmpty()) {
                    EmptyState("No active downloads")
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(28.dpx)) {
                        items(active, key = { it.id }) { item ->
                            ActiveCard(item) { vm.repo.cancel(item.id) }
                        }
                    }
                }
            } else {
                FilterChips(vm.historyFilter) { vm.historyFilter = it }
                if (shownHistory.isEmpty()) {
                    EmptyState("No history yet")
                } else {
                    val groups = shownHistory.groupBy { dayLabel(it.createdAt) }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dpx)) {
                        groups.forEach { (label, list) ->
                            item(key = "header_$label") { VText(label, 36, VColors.Muted, FontWeight.Bold) }
                            items(list, key = { it.id }) { item ->
                                HistoryCard(
                                    item = item,
                                    onOpen = { openFile(context, item) },
                                    onRetry = { vm.repo.retry(item.id) },
                                    onDelete = { vm.repo.deleteFromHistory(item.id, deleteFile = true) },
                                    onRemove = { vm.repo.deleteFromHistory(item.id, deleteFile = false) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("Daftar riwayat dihapus. File yang sudah diunduh tetap ada di Downloads/VidSnap.") },
            confirmButton = {
                TextButton(onClick = { vm.repo.clearHistory(); confirmClear = false }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Tabs(selected: Int, activeCount: Int, historyCount: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(132.dpx).panel(44).padding(10.dpx),
        horizontalArrangement = Arrangement.spacedBy(10.dpx),
    ) {
        listOf("In Progress" to activeCount, "History" to historyCount).forEachIndexed { i, (label, count) ->
            val on = i == selected
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(34.dpx))
                    .then(if (on) Modifier.background(PrimaryBrush) else Modifier)
                    .clickable { onSelect(i) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VText(label, 40, if (on) Color.White else VColors.Muted, FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(16.dpx))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dpx))
                        .background(if (on) Color.White.copy(alpha = 0.25f) else VColors.Surface2)
                        .padding(horizontal = 18.dpx, vertical = 4.dpx),
                ) { VText(count.toString(), 30, if (on) Color.White else VColors.Muted, FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun FilterChips(selected: Platform?, onSelect: (Platform?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dpx)) {
        (listOf<Platform?>(null) + Platform.entries).forEach { p ->
            val on = p == selected
            Box(
                Modifier
                    .height(92.dpx)
                    .panel(
                        46,
                        if (on) VColors.Primary.copy(alpha = 0.2f) else VColors.Surface,
                        if (on) VColors.Primary else VColors.Stroke,
                        2,
                    )
                    .clickable { onSelect(p) }
                    .padding(horizontal = 30.dpx),
                contentAlignment = Alignment.Center,
            ) { VText(p?.label ?: "All", 34, if (on) VColors.Primary2 else VColors.Muted, FontWeight.Medium) }
        }
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 120.dpx), contentAlignment = Alignment.Center) {
        VText(text, 38, VColors.Muted)
    }
}

/** Kotak thumbnail: gambar (YouTube) atau gradasi warna platform + logo. */
@Composable
private fun Thumb(item: DownloadItem, size: Int) {
    Box(Modifier.size(size.dpx).clip(RoundedCornerShape(32.dpx)).background(platformBrush(item.platform))) {
        if (item.thumbnail != null) {
            AsyncImage(
                model = item.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        PlatformLogo(item.platform, 56.dpx, Modifier.align(Alignment.TopStart).padding(14.dpx))
        Box(
            Modifier.align(Alignment.Center).size(72.dpx).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center,
        ) { Ico(Icons.Filled.PlayArrow, 32, Color.White) }
    }
}

@Composable
private fun ActiveCard(item: DownloadItem, onCancel: () -> Unit) {
    val left = when (item.status) {
        Status.QUEUED -> "Waiting in queue"
        Status.PROCESSING -> "Processing…"
        else -> "${item.percent.toInt()}% · ${fmtBytes(item.downloaded)}" +
            (item.total?.let { " / ${fmtBytes(it)}" } ?: "")
    }
    val right = when (item.status) {
        Status.QUEUED -> "Queued"
        Status.PROCESSING -> "100%"
        else -> listOfNotNull(
            item.speed?.let { fmtSpeed(it) },
            item.eta?.let { "${it}s left" },
        ).joinToString(" · ")
    }
    Row(
        Modifier.fillMaxWidth().panel(44).padding(32.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(item, 200)
        Spacer(Modifier.width(32.dpx))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dpx)) {
            Row(verticalAlignment = Alignment.Top) {
                VText(item.title, 38, weight = FontWeight.Bold, maxLines = 2, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(16.dpx))
                Ico(Icons.Outlined.Close, 44, VColors.Muted, Modifier.clickable { onCancel() })
            }
            VText(item.detail, 30, VColors.Muted, maxLines = 1)
            val brush: Brush = if (item.status == Status.PROCESSING) SolidColor(VColors.Accent) else ProgressBrush
            ProgressBar(if (item.status == Status.QUEUED) 0f else item.percent / 100f, brush)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                VText(left, 30, if (item.status == Status.QUEUED) VColors.Muted else VColors.Text, FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                VText(right, 30, VColors.Muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun HistoryCard(
    item: DownloadItem,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
) {
    val failed = item.status == Status.FAILED
    var menu by remember { mutableStateOf(false) }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.createdAt))

    Row(
        Modifier
            .fillMaxWidth()
            .panel(44, VColors.Surface, if (failed) VColors.Err.copy(alpha = 0.5f) else VColors.Stroke, 2)
            .clickable { if (failed) onRetry() else onOpen() }
            .padding(28.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(item, 168)
        Spacer(Modifier.width(28.dpx))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dpx)) {
            VText(item.title, 38, weight = FontWeight.Bold, maxLines = 2)
            VText(listOfNotNull(item.detail, item.sizeText).joinToString(" · "), 30, VColors.Muted, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ico(if (failed) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle, 34, if (failed) VColors.Err else VColors.Ok)
                Spacer(Modifier.width(12.dpx))
                VText(
                    if (failed) "Failed · Tap to retry" else "Completed · $time",
                    30, if (failed) VColors.Err else VColors.Ok, FontWeight.Medium, maxLines = 1,
                )
            }
        }
        Box {
            Ico(
                if (failed) Icons.Outlined.Refresh else Icons.Outlined.MoreVert, 48, VColors.Muted,
                Modifier.clickable { if (failed) onRetry() else menu = true },
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(VColors.Surface2)) {
                DropdownMenuItem(text = { VText("Open", 40) }, onClick = { menu = false; onOpen() })
                DropdownMenuItem(text = { VText("Remove from list", 40) }, onClick = { menu = false; onRemove() })
                DropdownMenuItem(text = { VText("Delete file", 40, VColors.Err) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

/* ---------------------------- helper ---------------------------- */

private fun fmtBytes(b: Long): String {
    val mb = b / (1024.0 * 1024.0)
    return if (mb >= 1024) "%.2f GB".format(mb / 1024) else "%.1f MB".format(mb)
}

private fun fmtSpeed(bytesPerSec: Double): String = "%.1f MB/s".format(bytesPerSec / (1024.0 * 1024.0))

private fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ts
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(ts: Long): String {
    val days = ((startOfDay(System.currentTimeMillis()) - startOfDay(ts)) / 86_400_000L).toInt()
    return when (days) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ts))
    }
}

private fun openFile(context: Context, item: DownloadItem) {
    val uriString = item.savedUri ?: return
    val uri = Uri.parse(uriString)
    val mime = context.contentResolver.getType(uri) ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini.", Toast.LENGTH_SHORT).show()
    }
}
