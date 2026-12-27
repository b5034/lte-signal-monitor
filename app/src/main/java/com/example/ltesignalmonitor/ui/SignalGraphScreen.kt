package com.example.ltesignalmonitor.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ltesignalmonitor.data.SignalLogFormatter
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.MetricStats
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.SignalQualityRank
import com.example.ltesignalmonitor.model.SignalSwitchEvent
import com.example.ltesignalmonitor.ui.theme.accentColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ChartThreshold(
    val value: Double,
    val label: String,
    val color: Color
)

private val RSRP_THRESHOLDS = listOf(
    ChartThreshold(-80.0, "-80", Color(0xFF16A34A)),
    ChartThreshold(-90.0, "-90", Color(0xFF0D9488)),
    ChartThreshold(-100.0, "-100", Color(0xFFD97706)),
    ChartThreshold(-110.0, "-110", Color(0xFFEA580C))
)

private val RSRQ_THRESHOLDS = listOf(
    ChartThreshold(-10.0, "-10", Color(0xFF16A34A)),
    ChartThreshold(-15.0, "-15", Color(0xFF0D9488)),
    ChartThreshold(-20.0, "-20", Color(0xFFEA580C))
)

@Composable
fun SignalGraphContent(
    modifier: Modifier = Modifier,
    uiState: LteMonitorUiState,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSelectWindowSize: (Int) -> Unit,
    onSelectSourceMode: (GraphSourceMode) -> Unit,
    onClearHistory: () -> Unit,
    onSaveCurrentLogNow: () -> Unit,
    onReadSavedLog: (String) -> String?,
    onExportLogToUri: (Uri, String, String) -> Unit,
    onDeleteSavedLog: (String) -> Unit
) {
    if (!uiState.hasPermissions) {
        GraphPermissionPrompt(
            modifier = modifier.fillMaxSize(),
            onRequestPermissions = onRequestPermissions,
            onOpenAppSettings = onOpenAppSettings
        )
        return
    }

    val visibleSamples = uiState.history.takeLast(uiState.graphWindowSize)
    val snapshot = uiState.snapshot
    val sourceMode = uiState.graphSourceMode

    val rsrpSelector: (LteSignalSnapshot) -> Double? = when (sourceMode) {
        GraphSourceMode.NR_5G -> { s -> s.nrData?.ssRsrpDbm }
        GraphSourceMode.LTE_4G -> { s -> s.rsrpDbm }
        GraphSourceMode.AUTO -> { s -> s.primaryRsrpDbm }
    }
    val rsrqSelector: (LteSignalSnapshot) -> Double? = when (sourceMode) {
        GraphSourceMode.NR_5G -> { s -> s.nrData?.ssRsrqDb }
        GraphSourceMode.LTE_4G -> { s -> s.rsrqDb }
        GraphSourceMode.AUTO -> { s -> s.primaryRsrqDb }
    }
    val arfcnSelector: (LteSignalSnapshot) -> Int? = when (sourceMode) {
        GraphSourceMode.NR_5G -> { s -> s.nrData?.nrarfcn }
        GraphSourceMode.LTE_4G -> { s -> s.earfcn }
        GraphSourceMode.AUTO -> { s ->
            when (s.connectionMode) {
                CellularConnectionMode.NR_SA -> s.nrData?.nrarfcn
                CellularConnectionMode.NR_NSA -> s.nrData?.nrarfcn ?: s.earfcn
                else -> s.earfcn ?: s.nrData?.nrarfcn
            }
        }
    }

    val showingNrNow = sourceMode == GraphSourceMode.NR_5G ||
        (sourceMode == GraphSourceMode.AUTO && snapshot?.nrData?.ssRsrpDbm != null)
    val currentRsrp = snapshot?.let(rsrpSelector)
    val currentRsrq = snapshot?.let(rsrqSelector)
    val currentRsrpRank = if (showingNrNow) {
        snapshot?.nrData?.rsrpRank ?: SignalQualityRank.UNKNOWN
    } else {
        snapshot?.rsrpRank ?: SignalQualityRank.UNKNOWN
    }
    val currentRsrqRank = if (showingNrNow) {
        snapshot?.nrData?.rsrqRank ?: SignalQualityRank.UNKNOWN
    } else {
        snapshot?.rsrqRank ?: SignalQualityRank.UNKNOWN
    }
    val rsrpStats = if (showingNrNow) uiState.stats.nrRsrp else uiState.stats.rsrp
    val rsrqStats = if (showingNrNow) uiState.stats.nrRsrq else uiState.stats.rsrq
    val metricPrefix = when (sourceMode) {
        GraphSourceMode.NR_5G -> "5G SS-"
        GraphSourceMode.LTE_4G -> "4G "
        GraphSourceMode.AUTO -> if (showingNrNow) "5G SS-" else "4G "
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (uiState.isMonitoring && uiState.recordMode == MonitoringRecordMode.MONITOR_ONLY) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF16A34A).copy(alpha = 0.12f)
                    )
                ) {
                    Text(
                        text = "現在は「保存せずにモニタリングのみ」で動作中のため、新しい測定値は履歴・ログには蓄積されません。",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF16A34A)
                    )
                }
            }
        }

        item {
            GraphControlCard(
                uiState = uiState,
                visibleCount = visibleSamples.size,
                onSelectWindowSize = onSelectWindowSize,
                onSelectSourceMode = onSelectSourceMode,
                onClearHistory = onClearHistory
            )
        }

        item {
            SignalTimeSeriesCard(
                title = "${metricPrefix}RSRP 推移",
                subtitle = "受信電力（0.1 dBm 単位）",
                unit = "dBm",
                currentValue = currentRsrp,
                rank = currentRsrpRank,
                stats = rsrpStats,
                samples = visibleSamples,
                valueSelector = rsrpSelector,
                arfcnSelector = arfcnSelector,
                defaultMinY = -130.0,
                defaultMaxY = -60.0,
                lineColor = if (showingNrNow) Color(0xFF7C3AED) else Color(0xFF0284C7),
                thresholds = RSRP_THRESHOLDS
            )
        }

        item {
            SignalTimeSeriesCard(
                title = "${metricPrefix}RSRQ 推移",
                subtitle = "受信品質（0.1 dB 単位）",
                unit = "dB",
                currentValue = currentRsrq,
                rank = currentRsrqRank,
                stats = rsrqStats,
                samples = visibleSamples,
                valueSelector = rsrqSelector,
                arfcnSelector = arfcnSelector,
                defaultMinY = -25.0,
                defaultMaxY = -3.0,
                lineColor = if (showingNrNow) Color(0xFFEC4899) else Color(0xFF8B5CF6),
                thresholds = RSRQ_THRESHOLDS
            )
        }

        item {
            RecentSignalTableCard(
                samples = uiState.history.takeLast(10).asReversed(),
                sourceMode = sourceMode
            )
        }

        item {
            SwitchEventsCard(events = uiState.switchEvents.asReversed())
        }

        item {
            SavedLogsSectionCard(
                title = "保存済み電波ログ",
                logs = uiState.savedSignalLogs,
                canSaveCurrentNow = uiState.history.isNotEmpty(),
                saveStatusMessage = uiState.lastLogSaveMessage,
                onSaveCurrentNow = onSaveCurrentLogNow,
                onReadLogContent = onReadSavedLog,
                onExportToUri = onExportLogToUri,
                onDeleteLog = onDeleteSavedLog
            )
        }
    }
}

@Composable
private fun GraphPermissionPrompt(
    modifier: Modifier = Modifier,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "グラフ表示には電波取得権限が必要です",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "位置情報および電話の状態の権限を許可すると、4G / 5G の RSRP・RSRQ 推移をリアルタイムでグラフ描画します。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("権限を許可する")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("アプリ設定を開く")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphControlCard(
    uiState: LteMonitorUiState,
    visibleCount: Int,
    onSelectWindowSize: (Int) -> Unit,
    onSelectSourceMode: (GraphSourceMode) -> Unit,
    onClearHistory: () -> Unit
) {
    val snapshot = uiState.snapshot

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (uiState.isMonitoring) Color(0xFF22C55E) else Color(0xFF94A3B8))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.CellTower,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val channelSummary = if (snapshot?.isAnySignalDetected == true) {
                        val modeLabel = snapshot.connectionMode.shortLabel
                        val nrBand = snapshot.nrData?.bandInfo?.bandCode
                        val lteBand = snapshot.bandInfo?.bandCode
                        val detail = buildList {
                            add(modeLabel)
                            nrBand?.let { add(it) }
                            lteBand?.let { add(it) }
                        }.joinToString(" • ")
                        detail
                    } else {
                        "4G / 5G 未検出"
                    }
                    Text(
                        text = channelSummary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onClearHistory,
                    enabled = uiState.history.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("クリア")
                }
            }

            // 表示対象切替（自動 / 5G NR / 4G LTE）
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "対象:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GraphSourceMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiState.graphSourceMode == mode,
                        onClick = { onSelectSourceMode(mode) },
                        label = { Text(mode.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "表示: $visibleCount / ${uiState.history.size}件",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(30, 60, 120).forEach { count ->
                        FilterChip(
                            selected = uiState.graphWindowSize == count,
                            onClick = { onSelectWindowSize(count) },
                            label = { Text("${count}件", maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            val context = LocalContext.current
            var exportBanner by remember { mutableStateOf<String?>(null) }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val csv = SignalLogFormatter.formatCsv(uiState.history)
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("4G/5G Signal CSV", csv))
                        exportBanner = "${uiState.history.size}件の電波ログ CSV をコピーしました"
                    },
                    enabled = uiState.history.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CSV コピー", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = {
                        val csv = SignalLogFormatter.formatCsv(uiState.history)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "4G/5G Signal Log CSV (${uiState.history.size} samples)")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "電波ログ (CSV) を共有"))
                        }
                    },
                    enabled = uiState.history.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CSV 共有", maxLines = 1, softWrap = false)
                }
            }

            if (exportBanner != null) {
                Text(
                    text = exportBanner!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SignalTimeSeriesCard(
    title: String,
    subtitle: String,
    unit: String,
    currentValue: Double?,
    rank: SignalQualityRank,
    stats: MetricStats?,
    samples: List<LteSignalSnapshot>,
    valueSelector: (LteSignalSnapshot) -> Double?,
    arfcnSelector: (LteSignalSnapshot) -> Int?,
    defaultMinY: Double,
    defaultMaxY: Double,
    lineColor: Color,
    thresholds: List<ChartThreshold>
) {
    val rankAccent = rank.accentColor()
    val values = samples.map(valueSelector)
    val validValues = values.filterNotNull()

    val minY = minOf(defaultMinY, (validValues.minOrNull() ?: defaultMinY) - 2.0)
    val maxY = maxOf(defaultMaxY, (validValues.maxOrNull() ?: defaultMaxY) + 2.0)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = currentValue?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (currentValue != null) rankAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = unit,
                            modifier = Modifier.padding(bottom = 3.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = rankAccent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = rank.label,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = rankAccent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            SignalLineChart(
                samples = samples,
                values = values,
                arfcnSelector = arfcnSelector,
                minY = minY,
                maxY = maxY,
                unit = unit,
                lineColor = lineColor,
                thresholds = thresholds
            )

            Spacer(modifier = Modifier.height(8.dp))

            val statsText = if (stats != null) {
                String.format(
                    Locale.US,
                    "最小 %.1f / 平均 %.1f / 最大 %.1f %s",
                    stats.min,
                    stats.average,
                    stats.max,
                    unit
                )
            } else {
                "最小 -- / 平均 -- / 最大 --"
            }
            Text(
                text = statsText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace
            )

            val timeSpan = if (samples.size >= 2) {
                "${formatGraphTime(samples.first().timestampMillis)} → ${formatGraphTime(samples.last().timestampMillis)}"
            } else if (samples.size == 1) {
                formatGraphTime(samples.first().timestampMillis)
            } else {
                "--:--:--"
            }
            Text(
                text = "期間: $timeSpan",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun SignalLineChart(
    samples: List<LteSignalSnapshot>,
    values: List<Double?>,
    arfcnSelector: (LteSignalSnapshot) -> Int?,
    minY: Double,
    maxY: Double,
    unit: String,
    lineColor: Color,
    thresholds: List<ChartThreshold>
) {
    val rangeY = (maxY - minY).coerceAtLeast(1.0)
    val midY = (minY + maxY) / 2.0
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(185.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (values.none { it != null }) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "4G / 5G 電波を受信するとリアルタイムにグラフ描画されます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "%.0f %s", maxY, unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = String.format(Locale.US, "%.0f %s", midY, unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = String.format(Locale.US, "%.0f %s", minY, unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 52.dp, top = 6.dp, bottom = 6.dp, end = 6.dp)
            ) {
                val width = size.width
                val height = size.height
                if (width <= 0f || height <= 0f) return@Canvas

                fun yFor(v: Double): Float {
                    val ratio = ((v - minY) / rangeY).toFloat().coerceIn(0f, 1f)
                    return height * (1f - ratio)
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                listOf(0f, height / 2f, height).forEach { y ->
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                }

                thresholds.forEach { th ->
                    if (th.value in minY..maxY) {
                        val y = yFor(th.value)
                        drawLine(
                            color = th.color.copy(alpha = 0.35f),
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                }

                val slotCount = maxOf(values.size - 1, 1)
                val stepX = width / slotCount.toFloat()

                for (i in 1 until samples.size) {
                    val prevArfcn = arfcnSelector(samples[i - 1])
                    val currArfcn = arfcnSelector(samples[i])
                    if (prevArfcn != null && currArfcn != null && prevArfcn != currArfcn) {
                        val x = i * stepX
                        drawLine(
                            color = Color(0xFFF59E0B).copy(alpha = 0.55f),
                            start = Offset(x, 0f),
                            end = Offset(x, height),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                        )
                    }
                }

                val segments = mutableListOf<List<Offset>>()
                var currentSegment = mutableListOf<Offset>()

                values.forEachIndexed { index, v ->
                    val x = if (values.size == 1) width else index * stepX
                    if (v != null) {
                        currentSegment.add(Offset(x, yFor(v)))
                    } else if (currentSegment.isNotEmpty()) {
                        segments.add(currentSegment)
                        currentSegment = mutableListOf()
                    }
                }
                if (currentSegment.isNotEmpty()) {
                    segments.add(currentSegment)
                }

                segments.forEach { points ->
                    if (points.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { pt -> lineTo(pt.x, pt.y) }
                        }
                        val fillPath = Path().apply {
                            moveTo(points.first().x, height)
                            points.forEach { pt -> lineTo(pt.x, pt.y) }
                            lineTo(points.last().x, height)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = 0.28f),
                                    lineColor.copy(alpha = 0.02f)
                                )
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    } else if (points.size == 1) {
                        drawCircle(
                            color = lineColor,
                            radius = 4.dp.toPx(),
                            center = points.first()
                        )
                    }
                }

                segments.lastOrNull()?.lastOrNull()?.let { latestPt ->
                    drawCircle(
                        color = lineColor.copy(alpha = 0.25f),
                        radius = 7.dp.toPx(),
                        center = latestPt
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 3.5.dp.toPx(),
                        center = latestPt
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentSignalTableCard(
    samples: List<LteSignalSnapshot>,
    sourceMode: GraphSourceMode
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "直近の測定履歴（最新10件）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (samples.isEmpty()) {
                Text(
                    text = "測定履歴はまだありません。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "時刻 / モード・バンド",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "RSRP / RSRQ / SINR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                samples.forEachIndexed { index, snap ->
                    val useNr = sourceMode == GraphSourceMode.NR_5G ||
                        (sourceMode == GraphSourceMode.AUTO && snap.nrData?.ssRsrpDbm != null)
                    val bandLabel = if (useNr) {
                        snap.nrData?.bandInfo?.bandCode ?: "--"
                    } else {
                        snap.bandInfo?.bandCode ?: "--"
                    }
                    val rsrpVal = if (useNr) snap.nrData?.ssRsrpDbm else snap.rsrpDbm
                    val rsrqVal = if (useNr) snap.nrData?.ssRsrqDb else snap.rsrqDb
                    val sinrVal = if (useNr) snap.nrData?.ssSinrDb else snap.sinrDb

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatGraphTime(snap.timestampMillis)} ${snap.connectionMode.shortLabel} $bandLabel",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val rsrp = rsrpVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
                        val rsrq = rsrqVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
                        val sinr = sinrVal?.toString() ?: "--"
                        Text(
                            text = "$rsrp / $rsrq / $sinr",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (index < samples.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchEventsCard(events: List<SignalSwitchEvent>) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ハンドオーバ・バンド切替履歴 (${events.size}件)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (events.isEmpty()) {
                Text(
                    text = "測定中の通信方式・バンド・PCI 切替はまだ検知されていません。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                events.take(20).forEachIndexed { idx, event ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${formatGraphTime(event.timestampMillis)} • ${event.eventType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = event.detail,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        event.rsrpDbm?.let { rsrp ->
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f dBm", rsrp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    if (idx < minOf(events.lastIndex, 19)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
    }
}

private fun formatGraphTime(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return formatter.format(Date(timestampMillis))
}
