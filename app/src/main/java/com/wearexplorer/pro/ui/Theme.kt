package com.wearexplorer.pro.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Flat, high-contrast Wear OS palette — no gradients, no shadows. */
object Flat {
    val Bg = Color(0xFF0F1115)
    val Surface = Color(0xFF1B2028)
    val SurfaceAlt = Color(0xFF232A34)
    val Border = Color(0xFF2E3745)
    val Accent = Color(0xFF4FE3C1)
    val AccentDim = Color(0xFF1D3B36)
    val Text = Color(0xFFF2F5F7)
    val Muted = Color(0xFF8D9AAE)
    val Danger = Color(0xFFFF6B6B)
    val DangerDim = Color(0xFF3B2024)
    val Info = Color(0xFF7FB3FF)
}

private val FlatTypography = Typography(
    headlineLarge = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Flat.Text),
    headlineMedium = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Flat.Text),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Flat.Text),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Flat.Text),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, color = Flat.Text),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Flat.Muted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Flat.Muted),
)

@Composable
fun FlatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(
            primary = Flat.Accent,
            onPrimary = Flat.Bg,
            secondary = Flat.SurfaceAlt,
            onSecondary = Flat.Text,
            background = Flat.Bg,
            onBackground = Flat.Text,
            surface = Flat.Surface,
            onSurface = Flat.Text,
            error = Flat.Danger,
            onError = Flat.Bg,
        ),
        typography = FlatTypography,
        content = content,
    )
}
