package com.example.vidsnap.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.vidsnap.data.DownloadMode
import com.example.vidsnap.data.Platform
import com.example.vidsnap.ui.theme.PrimaryBrush
import com.example.vidsnap.ui.theme.VColors
import com.example.vidsnap.ui.theme.dpx
import com.example.vidsnap.ui.theme.panel
import com.example.vidsnap.ui.theme.spx
import kotlinx.coroutines.delay

/** Teks dengan ukuran dalam "pixel Figma". */
@Composable
fun VText(
    text: String,
    size: Int,
    color: Color = VColors.Text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    lineHeight: Int? = null,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.spx,
        fontWeight = weight,
        textAlign = textAlign,
        lineHeight = if (lineHeight != null) lineHeight.spx else TextUnit.Unspecified,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Ico(icon: ImageVector, size: Int, tint: Color = VColors.Text, modifier: Modifier = Modifier) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = modifier.size(size.dpx))
}

@Composable
fun PlatformLogo(platform: Platform, size: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(platform.logo),
        contentDescription = platform.label,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
    )
}

fun DownloadMode.icon(): ImageVector = when (this) {
    DownloadMode.AUTO -> Icons.Outlined.Movie
    DownloadMode.AUDIO -> Icons.Outlined.MusicNote
    DownloadMode.MUTE -> Icons.Outlined.VolumeOff
}

/** Tombol bulat kanan atas: riwayat + download berjalan, dengan badge jumlah aktif. */
@Composable
fun DownloadsButton(count: Int, onClick: () -> Unit) {
    Box(Modifier.size(120.dpx)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(VColors.Surface)
                .border(2.dpx, VColors.Stroke, CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Ico(Icons.Outlined.FileDownload, 54)
        }
        if (count > 0) {
            Box(
                Modifier
                    .offset(80.dpx, (-6).dpx)
                    .size(48.dpx)
                    .clip(CircleShape)
                    .background(VColors.Badge),
                contentAlignment = Alignment.Center,
            ) {
                VText(if (count > 9) "9+" else count.toString(), 28, Color.White, FontWeight.Bold)
            }
        }
    }
}

@Composable
fun GradientButton(text: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(168.dpx)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(56.dpx))
            .background(PrimaryBrush)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(icon, 64, Color.White)
        Spacer(Modifier.width(24.dpx))
        VText(text, 54, Color.White, FontWeight.Bold)
    }
}

/** Kotak teks link + tombol paste di kanan. */
@Composable
fun LinkBox(
    value: String,
    onValueChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: (() -> Unit)?,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filled = value.isNotEmpty()
    Row(
        modifier
            .fillMaxWidth()
            .height(168.dpx)
            .panel(48, VColors.Surface, if (filled) VColors.Primary else VColors.Stroke, if (filled) 4 else 2)
            .padding(start = 48.dpx, end = 24.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(Icons.Outlined.Link, 56, if (filled) VColors.Primary2 else VColors.Muted)
        Spacer(Modifier.width(24.dpx))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (!filled) VText("Paste The Link here !", 42, VColors.Muted)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = VColors.Text, fontSize = 38.spx),
                cursorBrush = SolidColor(VColors.Primary2),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (filled && onClear != null) {
            Ico(Icons.Outlined.Close, 44, VColors.Muted, Modifier.clickable { onClear() })
            Spacer(Modifier.width(20.dpx))
        }
        Box(
            Modifier
                .size(120.dpx)
                .clip(RoundedCornerShape(36.dpx))
                .background(PrimaryBrush)
                .clickable(onClick = onPaste),
            contentAlignment = Alignment.Center,
        ) {
            Ico(Icons.Outlined.ContentPaste, 58, Color.White)
        }
    }
}

/** Pilihan mode versi besar (halaman Home): hanya satu yang bisa dipilih. */
@Composable
fun ModeCards(selected: DownloadMode, onSelect: (DownloadMode) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(28.dpx)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VText("Download mode", 42, weight = FontWeight.Bold)
            VText("Select one", 34, VColors.Muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dpx)) {
            DownloadMode.entries.forEach { m ->
                val on = m == selected
                Column(
                    Modifier
                        .weight(1f)
                        .panel(
                            44,
                            if (on) VColors.Primary.copy(alpha = 0.16f) else VColors.Surface,
                            if (on) VColors.Primary else VColors.Stroke,
                            if (on) 4 else 2,
                        )
                        .clickable { onSelect(m) }
                        .padding(vertical = 40.dpx, horizontal = 16.dpx),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(104.dpx).clip(CircleShape).background(if (on) VColors.Primary else VColors.Surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Ico(m.icon(), 52, if (on) Color.White else VColors.Muted)
                    }
                    Spacer(Modifier.height(16.dpx))
                    VText(m.label, 44, weight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dpx))
                    VText(m.desc, 30, VColors.Muted, maxLines = 1)
                    Spacer(Modifier.height(16.dpx))
                    if (on) {
                        Box(Modifier.size(40.dpx).clip(CircleShape).background(VColors.Primary), contentAlignment = Alignment.Center) {
                            Ico(Icons.Filled.Check, 24, Color.White)
                        }
                    } else {
                        Box(Modifier.size(40.dpx).border(3.dpx, VColors.Muted, CircleShape))
                    }
                }
            }
        }
    }
}

/** Pilihan mode versi ringkas (halaman YouTube). */
@Composable
fun ModeChips(selected: DownloadMode, onSelect: (DownloadMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dpx)) {
        DownloadMode.entries.forEach { m ->
            val on = m == selected
            val shape = RoundedCornerShape(58.dpx)
            Row(
                Modifier
                    .weight(1f)
                    .height(116.dpx)
                    .clip(shape)
                    .then(
                        if (on) Modifier.background(PrimaryBrush)
                        else Modifier.background(VColors.Surface).border(2.dpx, VColors.Stroke, shape)
                    )
                    .clickable { onSelect(m) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(m.icon(), 48, if (on) Color.White else VColors.Muted)
                Spacer(Modifier.width(16.dpx))
                VText(m.label, 42, if (on) Color.White else VColors.Muted, FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, brush: Brush, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(14.dpx)
            .clip(RoundedCornerShape(7.dpx))
            .background(VColors.Stroke),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(7.dpx))
                .background(brush),
        )
    }
}

data class SnackInfo(
    val title: String,
    val subtitle: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

/** Snackbar sesuai desain: hilang otomatis setelah 4 detik. */
@Composable
fun SnackBar(snack: SnackInfo?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(snack) {
        if (snack != null) {
            delay(4000)
            onDismiss()
        }
    }
    if (snack == null) return
    Row(
        modifier
            .fillMaxWidth()
            .panel(40, VColors.Snack, VColors.Stroke, 2)
            .padding(horizontal = 44.dpx, vertical = 36.dpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(Icons.Outlined.CheckCircle, 64, VColors.Ok)
        Spacer(Modifier.width(28.dpx))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dpx)) {
            VText(snack.title, 42, weight = FontWeight.Bold, maxLines = 1)
            VText(snack.subtitle, 32, VColors.Muted, maxLines = 1)
        }
        if (snack.actionLabel != null) {
            Spacer(Modifier.width(24.dpx))
            VText(
                snack.actionLabel, 38, VColors.Accent, FontWeight.Bold,
                Modifier.clickable { snack.onAction?.invoke(); onDismiss() },
            )
        }
    }
}
