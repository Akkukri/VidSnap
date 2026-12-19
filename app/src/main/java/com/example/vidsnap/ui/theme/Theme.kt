package com.example.vidsnap.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vidsnap.data.Platform

/** Warna diambil langsung dari desain Figma. */
object VColors {
    val Bg = Color(0xFF0E1120)
    val Surface = Color(0xFF171B2E)
    val Surface2 = Color(0xFF1F2440)
    val Stroke = Color(0xFF2A3052)
    val Text = Color.White
    val Muted = Color(0xFF98A1BD)
    val Primary = Color(0xFF6C63FF)
    val Primary2 = Color(0xFF9B8CFF)
    val Violet = Color(0xFF8B5CF6)
    val Accent = Color(0xFF22D3EE)
    val Ok = Color(0xFF34D399)
    val Err = Color(0xFFF87171)
    val Badge = Color(0xFFF43F5E)
    val Snack = Color(0xFF262C4D)
}

val PrimaryBrush: Brush = Brush.linearGradient(listOf(VColors.Primary, VColors.Violet))
val ProgressBrush: Brush = Brush.horizontalGradient(listOf(VColors.Primary, VColors.Accent))
val BrandBrush: Brush = Brush.linearGradient(listOf(VColors.Primary, VColors.Accent))

fun platformBrush(p: Platform): Brush = when (p) {
    Platform.YOUTUBE -> Brush.linearGradient(listOf(Color(0xFF3B2F7A), Color(0xFF0EA5E9)))
    Platform.TIKTOK -> Brush.linearGradient(listOf(Color(0xFF7C2D6B), Color(0xFF1E3A8A)))
    Platform.INSTAGRAM -> Brush.linearGradient(listOf(Color(0xFFB45309), Color(0xFF9D174D)))
    Platform.FACEBOOK -> Brush.linearGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0F766E)))
}

/**
 * Desain Figma dibuat di 1080 px lebar (= 411 dp pada Pixel, density 2.625).
 * Dengan dua helper ini, angka pixel dari Figma bisa dipakai apa adanya: 168.dpx, 42.spx, dst.
 */
private const val FIGMA_DENSITY = 2.625f
val Int.dpx: Dp get() = (this / FIGMA_DENSITY).dp
val Int.spx: TextUnit get() = (this / FIGMA_DENSITY).sp

/** Kotak berisi warna latar + garis tepi + sudut membulat (gaya "card" di Figma). */
fun Modifier.panel(
    radius: Int,
    fill: Color = VColors.Surface,
    stroke: Color = VColors.Stroke,
    strokeWidth: Int = 2,
): Modifier {
    val shape = RoundedCornerShape(radius.dpx)
    return this
        .clip(shape)
        .background(fill)
        .border(BorderStroke(strokeWidth.dpx, stroke), shape)
}

@Composable
fun VidSnapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = VColors.Primary,
            background = VColors.Bg,
            surface = VColors.Surface,
            onSurface = VColors.Text,
            onBackground = VColors.Text,
        ),
        content = content,
    )
}
