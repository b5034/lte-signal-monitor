package com.example.ltesignalmonitor.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ltesignalmonitor.data.PingLogFormatter
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.PingProtocol
import com.example.ltesignalmonitor.model.PingSample
import com.example.ltesignalmonitor.model.PingSessionStats
import com.example.ltesignalmonitor.model.PingUsabilityAssessment
import com.example.ltesignalmonitor.model.PingUsabilityGrade
import com.example.ltesignalmonitor.ui.theme.accentColor
import java.util.Locale
import kotlin.math.ceil

private val PRESET_HOSTS = listOf(
    "8.8.8.8" to "Google DNS",
    "1.1.1.1" to "Cloudflare",
    "google.com" to "Google",
    "yahoo.co.jp" to "Yahoo! JP"
)

private enum class PingLogFilter(val label: String) {
    ALL("すべて"),
    SUCCESS("成功"),
    FAILED("失敗のみ")
}

@Composable
fun PingMonitorContent(
    modifier: Modifier = Modifier,
    uiState: PingMonitorUiState,
    onTargetHostChange: (String) -> Unit,
    onTcpPortChange: (String) -> Unit,
    onSelectPreset: (String) -> Unit,
    onSelectProtocol: (PingProtocol) -> Unit,
    onSelectIntervalMillis: (Long) -> Unit,
    onClickPlay: () -> Unit,
    onStopRunning: () -> Unit,
    onClearHistory: () -> Unit,
    onSaveCurrentLogNow: () -> Unit,
    onReadSavedLog: (String) -> String?,
    onExportLogToUri: (Uri, String, String) -> Unit,
    onDeleteSavedLog: (String) -> Unit
) {
    val context = LocalContext.current
    var showFullScreenLog by rememberSaveable { mutableStateOf(false) }
    var logFilter by rememberSaveable { mutableStateOf(PingLogFilter.ALL) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var copyBannerMessage by remember { mutableStateOf<String?>(null) }

    val filteredLogs = remember(uiState.samples, logFilter, newestFirst) {
        val filtered = when (logFilter) {
            PingLogFilter.ALL -> uiState.samples
            PingLogFilter.SUCCESS -> uiState.samples.filter { it.success }
            PingLogFilter.FAILED -> uiState.samples.filter { !it.success }
        }
        if (newestFirst) filtered.asReversed() else filtered
    }

    fun copyLogs(samplesToCopy: List<PingSample>) {
        if (samplesToCopy.isEmpty()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(
            ClipData.newPlainText("Ping Logs", PingLogFormatter.formatPlainText(samplesToCopy))
        )
        copyBannerMessage = "${samplesToCopy.size} 件の Ping ログをコピーしました"
    }

    fun shareLogsCsv(samplesToShare: List<PingSample>) {
        if (samplesToShare.isEmpty()) return
        val csv = PingLogFormatter.formatCsv(samplesToShare)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Ping Log (${uiState.targetHost}).csv")
            putExtra(Intent.EXTRA_TEXT, csv)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Ping ログ (CSV) を共有"))
        } catch (_: Exception) {
            copyBannerMessage = "共有可能なアプリが見つかりませんでした。コピーをご利用ください。"
        }
    }

    if (showFullScreenLog) {
        FullScreenPingLogDialog(
            uiState = uiState,
            filteredLogs = filteredLogs,
            filter = logFilter,
            newestFirst = newestFirst,
            copyBannerMessage = copyBannerMessage,
            onSelectFilter = { logFilter = it },
            onToggleOrder = { newestFirst = !newestFirst },
            onCopyLogs = { copyLogs(filteredLogs) },
            onShareCsv = { shareLogsCsv(uiState.samples) },
            onClearHistory = {
                copyBannerMessage = null
                onClearHistory()
            },
            onDismiss = { showFullScreenLog = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TargetControlCard(
                uiState = uiState,
                onTargetHostChange = onTargetHostChange,
                onTcpPortChange = onTcpPortChange,
                onSelectPreset = onSelectPreset,
                onSelectProtocol = onSelectProtocol,
                onSelectIntervalMillis = onSelectIntervalMillis,
                onClickPlay = onClickPlay,
                onStopRunning = onStopRunning,
                onOpenFullScreenLog = { showFullScreenLog = true },
                onClearHistory = {
                    copyBannerMessage = null
                    onClearHistory()
                }
            )
        }

        item {
            LiveGraphCard(uiState = uiState)
        }

        item {
            PingStatsCard(stats = uiState.stats)
        }

        item {
            UsabilityAssessmentCard(assessment = uiState.assessment)
        }

        item {
            PingLogCard(
                totalCount = uiState.samples.size,
                filteredLogs = filteredLogs,
                filter = logFilter,
                copyBannerMessage = copyBannerMessage,
                onSelectFilter = { logFilter = it },
                onOpenFullScreen = { showFullScreenLog = true },
                onCopyLogs = { copyLogs(filteredLogs) },
                onShareCsv = { shareLogsCsv(uiState.samples) }
            )
        }

        item {
            SavedLogsSectionCard(
                title = "保存済み Ping ログ",
                logs = uiState.savedPingLogs,
                canSaveCurrentNow = uiState.samples.isNotEmpty(),
                saveStatusMessage = uiState.lastLogSaveMessage,
                onSaveCurrentNow = onSaveCurrentLogNow,
                onReadLogContent = onReadSavedLog,
                onExportToUri = onExportLogToUri,
                onDeleteLog = onDeleteSavedLog
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetControlCard(
    uiState: PingMonitorUiState,
    onTargetHostChange: (String) -> Unit,
    onTcpPortChange: (String) -> Unit,
    onSelectPreset: (String) -> Unit,
    onSelectProtocol: (PingProtocol) -> Unit,
    onSelectIntervalMillis: (Long) -> Unit,
    onClickPlay: () -> Unit,
    onStopRunning: () -> Unit,
    onOpenFullScreenLog: () -> Unit,
    onClearHistory: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.targetHost,
                    onValueChange = onTargetHostChange,
                    modifier = Modifier.weight(1f),
                    label = { Text("ホスト / IPアドレス") },
                    singleLine = true,
                    enabled = !uiState.isRunning
                )
                if (uiState.protocol == PingProtocol.TCP) {
                    OutlinedTextField(
                        value = uiState.tcpPortText,
                        onValueChange = onTcpPortChange,
                        modifier = Modifier.width(96.dp),
                        label = { Text("Port") },
                        singleLine = true,
                        enabled = !uiState.isRunning,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PRESET_HOSTS.forEach { (host, label) ->
                    FilterChip(
                        selected = uiState.targetHost.equals(host, ignoreCase = true),
                        onClick = { onSelectPreset(host) },
                        label = { Text("$host ($label)") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PingProtocol.entries.forEach { proto ->
                    FilterChip(
                        selected = uiState.protocol == proto,
                        onClick = { onSelectProtocol(proto) },
                        label = { Text(proto.label) }
                    )
                }
            }

            if (uiState.protocol == PingProtocol.HTTP) {
                Text(
                    text = "※通信セキュリティ保護のため暗号化通信（https://）のみ許可されます。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            MeasurementIntervalSelector(
                intervalMillis = uiState.intervalMillis,
                onSelectIntervalMillis = onSelectIntervalMillis
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onClickPlay,
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isRunning && uiState.targetHost.isNotBlank()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("再生", maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = onStopRunning,
                        modifier = Modifier.weight(1f),
                        enabled = uiState.isRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("停止", maxLines = 1, softWrap = false)
                    }
                }

                if (uiState.isRunning) {
                    Text(
                        text = if (uiState.recordMode == MonitoringRecordMode.SAVE_LOG) {
                            "● 計測中（ログ保存あり）"
                        } else {
                            "● モニタリングのみ（ログ保存なし）"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.recordMode == MonitoringRecordMode.SAVE_LOG) {
                            Color(0xFF0284C7)
                        } else {
                            Color(0xFF16A34A)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (uiState.lastLogSaveMessage != null) {
                    Text(
                        text = uiState.lastLogSaveMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenFullScreenLog,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ListAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "ログを表示 (${uiState.samples.size})",
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    IconButton(
                        onClick = onClearHistory,
                        enabled = uiState.samples.isNotEmpty() ||
                            uiState.liveSamples.isNotEmpty() ||
                            uiState.stats.sentCount > 0
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "履歴クリア"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveGraphCard(uiState: PingMonitorUiState) {
    val latest = uiState.latestSample
    val overallGrade = uiState.assessment.overall
    val accent = when {
        latest != null && !latest.success -> Color(0xFFDC2626)
        else -> overallGrade.accentColor()
    }
    val graphSamples = uiState.liveSamples.takeLast(60)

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isRunning) Color(0xFF22C55E) else Color(0xFF94A3B8))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${uiState.protocol.label} • ${uiState.targetHost}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        val rttText = when {
                            latest == null -> "--"
                            latest.success && latest.rttMs != null -> formatMs(latest.rttMs)
                            else -> "TIMEOUT"
                        }
                        Text(
                            text = rttText,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (latest?.success == true && latest.rttMs != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "ms",
                                modifier = Modifier.padding(bottom = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = overallGrade.accentColor().copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = overallGrade.label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = overallGrade.accentColor(),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${uiState.stats.receivedCount}/${uiState.stats.sentCount} 応答",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            PingLineChart(
                samples = graphSamples,
                lineColor = MaterialTheme.colorScheme.primary,
                gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            )
        }
    }
}

@Composable
private fun PingLineChart(
    samples: List<PingSample>,
    lineColor: Color,
    gridColor: Color
) {
    val maxObserved = samples.mapNotNull { if (it.success) it.rttMs else null }.maxOrNull() ?: 50.0
    val yCeiling = (ceil((maxObserved * 1.2) / 10.0) * 10.0).coerceAtLeast(50.0)
    val midValue = yCeiling / 2.0

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (samples.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "「再生」を押すとリアルタイムグラフを表示します",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "${yCeiling.toInt()} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "${midValue.toInt()} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "0 ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(top = 8.dp, bottom = 8.dp, end = 4.dp)
                ) {
                    val width = size.width
                    val height = size.height
                    if (width <= 0f || height <= 0f) return@Canvas

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    listOf(0f, height / 2f, height).forEach { y ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    val slotCount = maxOf(samples.size - 1, 1)
                    val stepX = width / slotCount.toFloat()

                    val segments = mutableListOf<List<Offset>>()
                    var currentSegment = mutableListOf<Offset>()
                    val lossIndices = mutableListOf<Float>()

                    samples.forEachIndexed { index, sample ->
                        val x = if (samples.size == 1) width * 0.5f else index * stepX
                        if (sample.success && sample.rttMs != null) {
                            val ratio = (sample.rttMs / yCeiling).toFloat().coerceIn(0f, 1f)
                            val y = height * (1f - ratio)
                            currentSegment.add(Offset(x, y))
                        } else {
                            lossIndices.add(x)
                            if (currentSegment.isNotEmpty()) {
                                segments.add(currentSegment)
                                currentSegment = mutableListOf()
                            }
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
                            val pt = points.first()
                            if (samples.size == 1) {
                                drawLine(
                                    color = lineColor.copy(alpha = 0.35f),
                                    start = Offset(0f, pt.y),
                                    end = Offset(width, pt.y),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = dashEffect
                                )
                            }
                            drawCircle(
                                color = lineColor.copy(alpha = 0.22f),
                                radius = 7.5.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = lineColor,
                                radius = 4.dp.toPx(),
                                center = pt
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

                    lossIndices.forEach { x ->
                        drawLine(
                            color = Color(0xFFDC2626).copy(alpha = 0.65f),
                            start = Offset(x, 0f),
                            end = Offset(x, height),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawCircle(
                            color = Color(0xFFDC2626),
                            radius = 4.dp.toPx(),
                            center = Offset(x, 4.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PingStatsCard(stats: PingSessionStats) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "セッション統計",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCell(
                    modifier = Modifier.weight(1f),
                    label = "最小 (Min)",
                    value = stats.minRttMs?.let { "${formatMs(it)} ms" } ?: "--"
                )
                StatCell(
                    modifier = Modifier.weight(1f),
                    label = "平均 (Avg)",
                    value = stats.avgRttMs?.let { "${formatMs(it)} ms" } ?: "--"
                )
                StatCell(
                    modifier = Modifier.weight(1f),
                    label = "最大 (Max)",
                    value = stats.maxRttMs?.let { "${formatMs(it)} ms" } ?: "--"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCell(
                    modifier = Modifier.weight(1f),
                    label = "ジッター",
                    value = stats.avgJitterMs?.let { "${formatMs(it)} ms" } ?: "--"
                )
                StatCell(
                    modifier = Modifier.weight(1f),
                    label = "パケットロス",
                    value = if (stats.sentCount > 0) {
                        String.format(Locale.US, "%.1f%%", stats.packetLossPercent)
                    } else {
                        "--"
                    },
                    highlightColor = if (stats.packetLossPercent > 0.0) Color(0xFFDC2626) else null
                )
                StatCell(
                    modifier = Modifier.weight(1f),
                    label = "失敗 / 送信",
                    value = "${stats.lostCount} / ${stats.sentCount}"
                )
            }
        }
    }
}

@Composable
private fun StatCell(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    highlightColor: Color? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UsabilityAssessmentCard(assessment: PingUsabilityAssessment) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "用途別の快適度判定",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UsabilityTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.SportsEsports,
                    title = "ゲーム",
                    grade = assessment.gaming
                )
                UsabilityTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Call,
                    title = "通話・会議",
                    grade = assessment.voip
                )
                UsabilityTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.PlayCircle,
                    title = "動画視聴",
                    grade = assessment.streaming
                )
            }
        }
    }
}

@Composable
private fun UsabilityTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    grade: PingUsabilityGrade
) {
    val accent = grade.accentColor()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = grade.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun PingLogCard(
    totalCount: Int,
    filteredLogs: List<PingSample>,
    filter: PingLogFilter,
    copyBannerMessage: String?,
    onSelectFilter: (PingLogFilter) -> Unit,
    onOpenFullScreen: () -> Unit,
    onCopyLogs: () -> Unit,
    onShareCsv: () -> Unit
) {
    val previewLogs = filteredLogs.take(30)

    Card(
        shape = RoundedCornerShape(16.dp),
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
                        text = "Ping 値ログ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "表示 ${filteredLogs.size} 件 / 全 $totalCount 件",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopyLogs, enabled = filteredLogs.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "ログをコピー",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onShareCsv, enabled = totalCount > 0) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "CSV共有",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    TextButton(onClick = onOpenFullScreen) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("全画面")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PingLogFilter.entries.forEach { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { onSelectFilter(item) },
                        label = { Text(item.label) }
                    )
                }
            }

            if (copyBannerMessage != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = copyBannerMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (previewLogs.isEmpty()) {
                Text(
                    text = if (totalCount == 0) {
                        "「ログを保存して再生」を押すと応答時間のログがここに記録されます。"
                    } else {
                        "選択した条件に一致するログはありません。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                previewLogs.forEachIndexed { index, sample ->
                    PingLogRow(sample = sample)
                    if (index < previewLogs.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                if (filteredLogs.size > previewLogs.size) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenFullScreen,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("全 ${filteredLogs.size} 件を全画面ログで表示")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FullScreenPingLogDialog(
    uiState: PingMonitorUiState,
    filteredLogs: List<PingSample>,
    filter: PingLogFilter,
    newestFirst: Boolean,
    copyBannerMessage: String?,
    onSelectFilter: (PingLogFilter) -> Unit,
    onToggleOrder: () -> Unit,
    onCopyLogs: () -> Unit,
    onShareCsv: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Ping ログ一覧",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.protocol.label} • ${uiState.targetHost} (${filteredLogs.size}件)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "閉じる"
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleOrder) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "並び順切替"
                            )
                        }
                        IconButton(onClick = onCopyLogs, enabled = filteredLogs.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "コピー"
                            )
                        }
                        IconButton(onClick = onShareCsv, enabled = uiState.samples.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "CSV共有"
                            )
                        }
                        IconButton(onClick = onClearHistory, enabled = uiState.samples.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "クリア"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // サマリーバー
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val avgStr = uiState.stats.avgRttMs?.let { "${formatMs(it)} ms" } ?: "--"
                    val lossStr = String.format(Locale.US, "%.1f%%", uiState.stats.packetLossPercent)
                    Text(
                        text = "送信 ${uiState.stats.sentCount} / 成功 ${uiState.stats.receivedCount} / ロス $lossStr",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "平均 $avgStr",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // フィルタ＆並び順バー
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    PingLogFilter.entries.forEach { item ->
                        FilterChip(
                            selected = filter == item,
                            onClick = { onSelectFilter(item) },
                            label = { Text(item.label, maxLines = 1, softWrap = false) }
                        )
                    }
                    Text(
                        text = if (newestFirst) "新しい順" else "古い順",
                        modifier = Modifier.padding(start = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (copyBannerMessage != null) {
                    Text(
                        text = copyBannerMessage,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                HorizontalDivider()

                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "表示できる Ping ログがありません。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        itemsIndexed(
                            items = filteredLogs,
                            key = { index, item -> if (item.id != 0L) item.id else "${item.sequence}_$index" }
                        ) { index, sample ->
                            PingLogRow(sample = sample, showTarget = true)
                            if (index < filteredLogs.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PingLogRow(
    sample: PingSample,
    showTarget: Boolean = false
) {
    val statusColor = when {
        !sample.success -> Color(0xFFDC2626)
        (sample.rttMs ?: 0.0) >= 120.0 -> Color(0xFFD97706)
        else -> Color(0xFF16A34A)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "#${sample.sequence}  ${PingLogFormatter.formatTimestamp(sample.timestampMillis)}  ${sample.protocol.label}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showTarget) {
                Text(
                    text = sample.target,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        val rightText = if (sample.success && sample.rttMs != null) {
            buildString {
                append("${formatMs(sample.rttMs)} ms")
                sample.ttl?.let { append("  TTL=$it") }
                sample.httpStatusCode?.let { append("  HTTP $it") }
            }
        } else {
            sample.errorMessage ?: "TIMEOUT"
        }
        Text(
            text = rightText,
            modifier = Modifier.widthIn(max = 170.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatMs(value: Double): String = String.format(Locale.US, "%.1f", value)
