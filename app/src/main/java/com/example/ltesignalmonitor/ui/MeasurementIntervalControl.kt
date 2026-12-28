package com.example.ltesignalmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ltesignalmonitor.model.PingSample
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 4G / 5G 監視および Ping 計測で共通利用する 0.5 秒（500 ms）単位の間隔定義・整形ユーティリティ。
 */
object MeasurementIntervalConfig {
    const val STEP_MILLIS = 500L
    const val MIN_MILLIS = 500L
    const val MAX_MILLIS = 10_000L
    const val DEFAULT_MILLIS = 500L

    val PRESET_MILLIS = listOf(500L, 1000L, 1500L, 2000L, 5000L)

    fun normalizeHalfSecondMillis(rawMillis: Long): Long {
        val clamped = rawMillis.coerceIn(MIN_MILLIS, MAX_MILLIS)
        val steps = (clamped.toDouble() / STEP_MILLIS.toDouble()).roundToLong()
        return (steps * STEP_MILLIS).coerceIn(MIN_MILLIS, MAX_MILLIS)
    }

    fun stepDown(currentMillis: Long): Long =
        normalizeHalfSecondMillis(currentMillis - STEP_MILLIS)

    fun stepUp(currentMillis: Long): Long =
        normalizeHalfSecondMillis(currentMillis + STEP_MILLIS)

    fun formatLabel(millis: Long): String {
        val normalized = normalizeHalfSecondMillis(millis)
        return String.format(Locale.US, "%.1f秒", normalized / 1000.0)
    }

    fun formatTimestampTenths(timestampMillis: Long): String {
        val hhmmss = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMillis))
        val tenths = timestampMillis.mod(1000L) / 100L
        return "$hhmmss.$tenths"
    }
}

/**
 * 0.5 秒刻みステップ調整（−0.5 / ＋0.5）およびクイックプリセットチップの共通 UI。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeasurementIntervalSelector(
    intervalMillis: Long,
    onSelectIntervalMillis: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = MeasurementIntervalConfig.normalizeHalfSecondMillis(intervalMillis)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "間隔: ${MeasurementIntervalConfig.formatLabel(normalized)}（0.5秒単位）",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onSelectIntervalMillis(MeasurementIntervalConfig.stepDown(normalized)) },
                    enabled = normalized > MeasurementIntervalConfig.MIN_MILLIS,
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text("-0.5秒", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { onSelectIntervalMillis(MeasurementIntervalConfig.stepUp(normalized)) },
                    enabled = normalized < MeasurementIntervalConfig.MAX_MILLIS,
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text("+0.5秒", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MeasurementIntervalConfig.PRESET_MILLIS.forEach { presetMs ->
                FilterChip(
                    selected = normalized == presetMs,
                    onClick = { onSelectIntervalMillis(presetMs) },
                    label = {
                        Text(
                            text = MeasurementIntervalConfig.formatLabel(presetMs),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
        }
    }
}

/**
 * 4G / 5G 測定中に常時バックグラウンド実行される 8.8.8.8 通信維持 Ping のステータス表示。
 */
@Composable
fun KeepAlivePingStatusBadge(
    isMonitoring: Boolean,
    sample: PingSample?,
    modifier: Modifier = Modifier
) {
    if (!isMonitoring) return

    val dotColor = when {
        sample == null -> Color(0xFF0284C7)
        sample.success -> Color(0xFF16A34A)
        else -> Color(0xFFD97706)
    }
    val statusText = when {
        sample == null -> "8.8.8.8 常時 Ping 送信中..."
        sample.success && sample.rttMs != null ->
            String.format(Locale.US, "8.8.8.8 常時 Ping 送信中 (#%d • %.1f ms)", sample.sequence, sample.rttMs)
        else ->
            "8.8.8.8 常時 Ping 送信中 (#${sample.sequence} • ${sample.errorMessage ?: "応答待機"})"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(dotColor.copy(alpha = 0.09f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
