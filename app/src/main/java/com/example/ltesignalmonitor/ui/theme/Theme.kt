package com.example.ltesignalmonitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.ltesignalmonitor.model.PingUsabilityGrade
import com.example.ltesignalmonitor.model.SignalQualityRank

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF082F49),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF064E3B),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

fun SignalQualityRank.accentColor(): Color = when (this) {
    SignalQualityRank.EXCELLENT -> Color(0xFF16A34A)
    SignalQualityRank.GOOD -> Color(0xFF0D9488)
    SignalQualityRank.FAIR -> Color(0xFFD97706)
    SignalQualityRank.POOR -> Color(0xFFEA580C)
    SignalQualityRank.VERY_POOR -> Color(0xFFDC2626)
    SignalQualityRank.UNKNOWN -> Color(0xFF64748B)
}

fun PingUsabilityGrade.accentColor(): Color = when (this) {
    PingUsabilityGrade.EXCELLENT -> Color(0xFF16A34A)
    PingUsabilityGrade.GOOD -> Color(0xFF0D9488)
    PingUsabilityGrade.FAIR -> Color(0xFFD97706)
    PingUsabilityGrade.POOR -> Color(0xFFEA580C)
    PingUsabilityGrade.UNUSABLE -> Color(0xFFDC2626)
    PingUsabilityGrade.UNKNOWN -> Color(0xFF64748B)
}

@Composable
fun LteSignalMonitorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
