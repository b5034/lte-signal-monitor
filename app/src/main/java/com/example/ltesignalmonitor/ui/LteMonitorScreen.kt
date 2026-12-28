package com.example.ltesignalmonitor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ltesignalmonitor.data.PlmnResolver
import com.example.ltesignalmonitor.data.SignalQualityEvaluator
import com.example.ltesignalmonitor.model.BandLockStatus
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.MetricStats
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.NeighborCellInfo
import com.example.ltesignalmonitor.model.NrSignalData
import com.example.ltesignalmonitor.model.SignalQualityRank
import com.example.ltesignalmonitor.ui.theme.accentColor
import java.util.Locale

@Composable
fun LteMonitorContent(
    modifier: Modifier = Modifier,
    uiState: LteMonitorUiState,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onSelectInterval: (Long) -> Unit,
    onClickPlay: () -> Unit,
    onStopMonitoring: () -> Unit,
    onResetStats: () -> Unit,
    onOpenBandLockTab: () -> Unit
) {
    if (!uiState.hasPermissions) {
        PermissionRequiredContent(
            modifier = modifier.fillMaxSize(),
            hasFineLocation = uiState.hasFineLocationPermission,
            hasPhoneState = uiState.hasPhoneStatePermission,
            onRequestPermissions = onRequestPermissions,
            onOpenAppSettings = onOpenAppSettings
        )
    } else {
        DashboardContent(
            modifier = modifier.fillMaxSize(),
            uiState = uiState,
            onOpenLocationSettings = onOpenLocationSettings,
            onSelectInterval = onSelectInterval,
            onClickPlay = onClickPlay,
            onStopMonitoring = onStopMonitoring,
            onResetStats = onResetStats,
            onOpenBandLockTab = onOpenBandLockTab
        )
    }
}

@Composable
private fun PermissionRequiredContent(
    modifier: Modifier = Modifier,
    hasFineLocation: Boolean,
    hasPhoneState: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val fineStatus = if (hasFineLocation) "許可済み" else "未許可"
    val phoneStatus = if (hasPhoneState) "許可済み" else "未許可"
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
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "電波情報の取得に必要な権限",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Android の仕様上、4G (LTE) および 5G (NSA / SA) の周波数・EARFCN / NR-ARFCN・RSRP・RSRQ・SINR を取得するには、以下の権限が必要です。\n\n" +
                        "・正確な位置情報：$fineStatus\n" +
                        "・電話の状態：$phoneStatus\n\n" +
                        "※「おおよその位置情報」では基地局情報を取得できません。本アプリは位置情報を外部送信・保存しません。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("権限を許可して測定開始")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("アプリ設定を開く")
                }
            }
        }
    }
}

@Composable
private fun DashboardContent(
    modifier: Modifier = Modifier,
    uiState: LteMonitorUiState,
    onOpenLocationSettings: () -> Unit,
    onSelectInterval: (Long) -> Unit,
    onClickPlay: () -> Unit,
    onStopMonitoring: () -> Unit,
    onResetStats: () -> Unit,
    onOpenBandLockTab: () -> Unit
) {
    val snapshot = uiState.snapshot
    val mode = snapshot?.connectionMode ?: CellularConnectionMode.OTHER
    val showNrSection = mode == CellularConnectionMode.NR_SA ||
        mode == CellularConnectionMode.NR_NSA ||
        snapshot?.nrData != null
    val showLteSection = mode != CellularConnectionMode.NR_SA

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!uiState.isLocationEnabled) {
            item {
                LocationDisabledBanner(onOpenLocationSettings = onOpenLocationSettings)
            }
        }

        if (uiState.bandLockStatus != BandLockStatus.NONE) {
            item {
                BandLockInlineBanner(
                    uiState = uiState,
                    onOpenBandLockTab = onOpenBandLockTab
                )
            }
        }

        item {
            ControlBar(
                isMonitoring = uiState.isMonitoring,
                recordMode = uiState.recordMode,
                intervalMillis = uiState.intervalMillis,
                lastTimestampMillis = snapshot?.timestampMillis,
                keepAlivePingSample = uiState.keepAlivePingSample,
                lastLogSaveMessage = uiState.lastLogSaveMessage,
                onSelectInterval = onSelectInterval,
                onClickPlay = onClickPlay,
                onStopMonitoring = onStopMonitoring
            )
        }

        item {
            OverallSummaryCard(snapshot = snapshot)
        }

        // --- 5G NR セクション（5G SA または 5G NSA 時） ---
        if (showNrSection) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (mode == CellularConnectionMode.NR_NSA) {
                            "5G NR（NSA セカンダリ）"
                        } else {
                            "5G NR（SA スタンドアロン）"
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7C3AED),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = onOpenBandLockTab) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("バンド監視", maxLines = 1, softWrap = false)
                    }
                }
            }

            item {
                NrSignalSection(
                    nrData = snapshot?.nrData,
                    connectionMode = mode,
                    lteAnchorRsrpDbm = snapshot?.rsrpDbm,
                    lastValidNrRsrpDbm = uiState.lastValidNrRsrpDbm,
                    lastValidNrRsrpTimestampMillis = uiState.lastValidNrRsrpTimestampMillis,
                    lastValidNrRsrpLabel = uiState.lastValidNrRsrpLabel,
                    lastValidNrBandLabel = uiState.lastValidNrBandLabel,
                    stats = uiState.stats,
                    onResetStats = onResetStats,
                    showReset = !showLteSection
                )
            }
        }

        // --- 4G LTE セクション（4G LTE 単独 または 5G NSA アンカー時） ---
        if (showLteSection) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (mode == CellularConnectionMode.NR_NSA) {
                            "4G LTE（NSA アンカー）"
                        } else {
                            "4G LTE 周波数・チャネル"
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!showNrSection) {
                        TextButton(onClick = onOpenBandLockTab) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("バンド固定", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ChannelInfoCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.CellTower,
                        title = "4G 周波数",
                        subtitle = snapshot?.bandSubtitle ?: "下り中心周波数",
                        valueText = snapshot?.frequencyDisplayValue ?: "--",
                        unit = snapshot?.frequencyUnit.orEmpty()
                    )
                    ChannelInfoCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Tag,
                        title = "EARFCN",
                        subtitle = "4G 下りチャネル番号",
                        valueText = snapshot?.earfcn?.toString() ?: "--",
                        unit = ""
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "4G 電波品質指標（サンプル数: ${uiState.stats.lteSampleCount}）",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = onResetStats,
                        enabled = uiState.stats.sampleCount > 0
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("統計リセット")
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SignalMetricCard(
                        title = "RSRP",
                        subtitle = "基準信号受信電力（0.1 dBm 単位）",
                        valueText = snapshot?.rsrpDbm?.let { formatOneDecimal(it) },
                        unit = "dBm",
                        rank = snapshot?.rsrpRank ?: SignalQualityRank.UNKNOWN,
                        progress = SignalQualityEvaluator.normalize(snapshot?.rsrpDbm, -140.0, -60.0),
                        statsText = formatDecimalStats(uiState.stats.rsrp)
                    )
                    SignalMetricCard(
                        title = "RSRQ",
                        subtitle = "基準信号受信品質（0.1 dB 単位）",
                        valueText = snapshot?.rsrqDb?.let { formatOneDecimal(it) },
                        unit = "dB",
                        rank = snapshot?.rsrqRank ?: SignalQualityRank.UNKNOWN,
                        progress = SignalQualityEvaluator.normalize(snapshot?.rsrqDb, -25.0, -3.0),
                        statsText = formatDecimalStats(uiState.stats.rsrq)
                    )
                    SignalMetricCard(
                        title = "SINR",
                        subtitle = "信号対干渉雑音比",
                        valueText = snapshot?.sinrDb?.toString(),
                        unit = "dB",
                        rank = snapshot?.sinrRank ?: SignalQualityRank.UNKNOWN,
                        progress = SignalQualityEvaluator.normalize(snapshot?.sinrDb, -10, 30),
                        statsText = formatIntegerStats(uiState.stats.sinr)
                    )
                }
            }
        }

        if (snapshot?.isAnySignalDetected == true) {
            item {
                ServingCellDetailCard(snapshot = snapshot)
            }
            item {
                NeighborCellsCard(neighbors = snapshot.neighborCells)
            }
        }

        item {
            ReferenceGuideCard()
        }
    }
}

@Composable
private fun NrSignalSection(
    nrData: NrSignalData?,
    connectionMode: CellularConnectionMode,
    lteAnchorRsrpDbm: Double?,
    lastValidNrRsrpDbm: Double?,
    lastValidNrRsrpTimestampMillis: Long?,
    lastValidNrRsrpLabel: String?,
    lastValidNrBandLabel: String?,
    stats: com.example.ltesignalmonitor.model.SessionStats,
    onResetStats: () -> Unit,
    showReset: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChannelInfoCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.CellTower,
                title = "5G 周波数",
                subtitle = nrData?.bandSubtitle ?: "5G 下り中心周波数",
                valueText = nrData?.frequencyDisplayValue ?: "--",
                unit = nrData?.frequencyUnit.orEmpty()
            )
            ChannelInfoCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Tag,
                title = "NR-ARFCN",
                subtitle = "5G 下りチャネル番号",
                valueText = nrData?.nrarfcn?.toString() ?: "--",
                unit = ""
            )
        }

        if (showReset) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "5G NR 電波品質指標（サンプル数: ${stats.nrSampleCount}）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = onResetStats,
                    enabled = stats.sampleCount > 0
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("統計リセット")
                }
            }
        }

        val nrRsrpSubtitle = if (nrData?.ssRsrpDbm != null && nrData.rsrpSourceLabel != "SS-RSRP") {
            "5G 同期信号受信電力（${nrData.rsrpSourceLabel} から補完 / 0.1 dBm 単位）"
        } else {
            "5G 同期信号受信電力（0.1 dBm 単位）"
        }
        SignalMetricCard(
            title = "5G SS-RSRP",
            subtitle = nrRsrpSubtitle,
            valueText = nrData?.ssRsrpDbm?.let { formatOneDecimal(it) },
            unit = "dBm",
            rank = nrData?.rsrpRank ?: SignalQualityRank.UNKNOWN,
            progress = SignalQualityEvaluator.normalize(nrData?.ssRsrpDbm, -140.0, -60.0),
            statsText = formatDecimalStats(stats.nrRsrp)
        )
        if (nrData?.ssRsrpDbm == null) {
            val infoText = buildString {
                if (lastValidNrRsrpDbm != null) {
                    val bandPrefix = lastValidNrBandLabel?.let { "$it " }.orEmpty()
                    val srcPrefix = lastValidNrRsrpLabel?.takeIf { it != "SS-RSRP" }?.let { "($it) " }.orEmpty()
                    val timeStr = lastValidNrRsrpTimestampMillis?.let { " • ${formatTime(it)}" }.orEmpty()
                    append("直近取得: ${bandPrefix}${srcPrefix}${formatOneDecimal(lastValidNrRsrpDbm)} dBm$timeStr\n")
                }
                if (connectionMode == CellularConnectionMode.NR_NSA) {
                    val anchorStr = lteAnchorRsrpDbm?.let { "（現在 4G アンカー RSRP: ${formatOneDecimal(it)} dBm）" }.orEmpty()
                    append("5G NSA で 5G 電波の受信休止中はモデムから SS-RSRP が未報告となります$anchorStr。データ通信発生時に再表示されます。")
                } else {
                    append("モデムから 5G NR の SS-RSRP が未報告です（セル再取得・データ通信発生時に更新されます）。")
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF7C3AED).copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = Color(0xFF7C3AED),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = infoText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SignalMetricCard(
            title = "5G SS-RSRQ",
            subtitle = "5G 同期信号受信品質（0.1 dB 単位）",
            valueText = nrData?.ssRsrqDb?.let { formatOneDecimal(it) },
            unit = "dB",
            rank = nrData?.rsrqRank ?: SignalQualityRank.UNKNOWN,
            progress = SignalQualityEvaluator.normalize(nrData?.ssRsrqDb, -25.0, -3.0),
            statsText = formatDecimalStats(stats.nrRsrq)
        )
        SignalMetricCard(
            title = "5G SS-SINR",
            subtitle = "5G 信号対干渉雑音比",
            valueText = nrData?.ssSinrDb?.toString(),
            unit = "dB",
            rank = nrData?.sinrRank ?: SignalQualityRank.UNKNOWN,
            progress = SignalQualityEvaluator.normalize(nrData?.ssSinrDb, -10, 30),
            statsText = formatIntegerStats(stats.nrSinr)
        )
    }
}

@Composable
private fun BandLockInlineBanner(
    uiState: LteMonitorUiState,
    onOpenBandLockTab: () -> Unit
) {
    val status = uiState.bandLockStatus
    val accent = when (status) {
        BandLockStatus.LOCKED -> Color(0xFF16A34A)
        BandLockStatus.MISMATCH -> Color(0xFFEA580C)
        BandLockStatus.NO_LTE -> Color(0xFFDC2626)
        BandLockStatus.NONE -> Color(0xFF64748B)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenBandLockTab)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (status == BandLockStatus.LOCKED) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.Warning
                },
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${status.label}（目標: ${uiState.targetSummaryLabel}）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                if (status == BandLockStatus.MISMATCH) {
                    val snap = uiState.snapshot
                    val currentLabel = buildList {
                        snap?.nrData?.bandInfo?.let { add("5G ${it.bandCode}") }
                        snap?.bandInfo?.let { add("4G ${it.bandCode}") }
                    }.joinToString(" + ").ifEmpty { "--" }
                    Text(
                        text = "現在接続: $currentLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "設定",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

@Composable
private fun LocationDisabledBanner(onOpenLocationSettings: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LocationOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "端末の位置情報がオフです",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = "位置情報をオンにしないと周波数・ARFCN・RSRP等を取得できません。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onOpenLocationSettings) {
                Text(
                    text = "設定",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ControlBar(
    isMonitoring: Boolean,
    recordMode: MonitoringRecordMode,
    intervalMillis: Long,
    lastTimestampMillis: Long?,
    keepAlivePingSample: com.example.ltesignalmonitor.model.PingSample?,
    lastLogSaveMessage: String?,
    onSelectInterval: (Long) -> Unit,
    onClickPlay: () -> Unit,
    onStopMonitoring: () -> Unit
) {
    val statusColor = when {
        !isMonitoring -> Color(0xFF94A3B8)
        recordMode == MonitoringRecordMode.SAVE_LOG -> Color(0xFF0284C7)
        else -> Color(0xFF22C55E)
    }
    val statusLabel = when {
        !isMonitoring -> "停止中（再生で開始）"
        recordMode == MonitoringRecordMode.SAVE_LOG -> "測定中 • ログ保存あり"
        else -> "測定中 • モニタリングのみ"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatTime(lastTimestampMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )
            }

            MeasurementIntervalSelector(
                intervalMillis = intervalMillis,
                onSelectIntervalMillis = onSelectInterval
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onClickPlay,
                    enabled = !isMonitoring,
                    modifier = Modifier.weight(1f)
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
                    onClick = onStopMonitoring,
                    enabled = isMonitoring,
                    modifier = Modifier.weight(1f),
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

            if (lastLogSaveMessage != null) {
                Text(
                    text = lastLogSaveMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            KeepAlivePingStatusBadge(
                isMonitoring = isMonitoring,
                sample = keepAlivePingSample
            )
        }
    }
}

@Composable
private fun OverallSummaryCard(snapshot: LteSignalSnapshot?) {
    val mode = snapshot?.connectionMode ?: CellularConnectionMode.OTHER
    val modeAccent = when (mode) {
        CellularConnectionMode.NR_SA -> Color(0xFF7C3AED)
        CellularConnectionMode.NR_NSA -> Color(0xFF0284C7)
        CellularConnectionMode.LTE_4G -> Color(0xFF059669)
        CellularConnectionMode.OTHER -> Color(0xFF64748B)
    }
    val rank = if (snapshot?.isAnySignalDetected == true) {
        snapshot.overallRank
    } else {
        SignalQualityRank.UNKNOWN
    }
    val rankAccent = rank.accentColor()

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = modeAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = mode.shortLabel,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = modeAccent,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = snapshot?.carrierName ?: "測定待機中...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = snapshot?.networkTypeLabel ?: "-",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = rankAccent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (snapshot?.isAnySignalDetected == true) rank.label else "未検出",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = rankAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (!snapshot?.statusNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = snapshot.statusNote.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelInfoCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    valueText: String,
    unit: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = if (valueText != "--") {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.isNotEmpty() && valueText != "--") {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        modifier = Modifier.padding(bottom = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalMetricCard(
    title: String,
    subtitle: String,
    valueText: String?,
    unit: String,
    rank: SignalQualityRank,
    progress: Float,
    statsText: String
) {
    val accent = rank.accentColor()

    Card(
        modifier = Modifier.fillMaxWidth(),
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

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = valueText ?: "--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (valueText != null) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        modifier = Modifier.padding(bottom = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { if (valueText != null) progress else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = rank.label,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServingCellDetailCard(snapshot: LteSignalSnapshot) {
    val plmnDisplay = listOfNotNull(snapshot.plmn, snapshot.carrierHint)
        .joinToString(" • ")
        .ifEmpty { null }
    val nr = snapshot.nrData

    val items = buildList {
        plmnDisplay?.let { add("PLMN / 網" to it) }
        snapshot.ltePci?.let { add("4G PCI" to it.toString()) }
        snapshot.lteTac?.let { add("4G TAC" to it.toString()) }
        snapshot.lteEnbLcidLabel?.let { enbLcid ->
            val ciSuffix = snapshot.lteCi?.let { " (CI: $it)" }.orEmpty()
            add("eNB-LCID" to "$enbLcid$ciSuffix")
        }
        snapshot.lteBandwidthLabel?.let { add("4G 帯域幅" to it) }
        snapshot.lteTimingAdvance?.let { ta ->
            add("Timing Advance" to "TA $ta (${PlmnResolver.formatTaApproxDistance(ta)})")
        }
        nr?.pci?.let { add("5G PCI" to it.toString()) }
        nr?.tac?.let { add("5G TAC" to it.toString()) }
        nr?.nci?.let { add("5G NCI" to it.toString()) }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "基地局・セル詳細（RF 情報）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            if (items.isEmpty()) {
                Text(
                    text = "基地局の識別情報（PCI / TAC / CI / 帯域幅）はまだ報告されていません。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { (label, value) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeighborCellsCard(neighbors: List<NeighborCellInfo>) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "周辺セル・CA 候補 (${neighbors.size}件)",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    if (neighbors.isEmpty()) {
                        Text(
                            text = "現在、サービング以外の周辺セル / CA セカンダリセルは検出されていません。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        neighbors.forEachIndexed { idx, cell ->
                            val typeTag = buildString {
                                append(if (cell.isNr) "5G" else "4G")
                                if (cell.isSecondaryServing) append(" CA")
                            }
                            val bandStr = cell.bandInfo?.bandCode ?: "--"
                            val arfcnStr = cell.arfcn?.toString() ?: "--"
                            val pciStr = cell.pci?.toString() ?: "--"
                            val rsrpStr = cell.rsrpDbm?.let { "${formatOneDecimal(it)} dBm" } ?: "--"
                            val rsrqStr = cell.rsrqDb?.let { "${formatOneDecimal(it)} dB" } ?: "--"

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$typeTag $bandStr • PCI $pciStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "${if (cell.isNr) "NR-ARFCN" else "EARFCN"} $arfcnStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = rsrpStr,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "RSRQ $rsrqStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            if (idx < neighbors.lastIndex) {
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
private fun ReferenceGuideCard() {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "4G / 5G (NSA・SA) 電波指標ガイド",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "閉じる" else "開く"
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    GuideItem(
                        title = "5G NSA と 5G SA の違い",
                        detail = "・5G NSA (EN-DC): 4G LTE をアンカーにしつつ 5G NR を併用。本画面では 5G NR と 4G アンカーの両方を同時表示します。\n" +
                            "・5G SA (Standalone): 5G NR 単独で接続。5G 周波数・NR-ARFCN・SS-RSRP / SS-RSRQ / SS-SINR を表示します。"
                    )
                    GuideItem(
                        title = "周波数 / EARFCN・NR-ARFCN",
                        detail = "4G は 3GPP TS 36.101 (EARFCN)、5G は 3GPP TS 38.104 (NR-ARFCN) から下り中心周波数 (MHz) とバンドを自動算出します。"
                    )
                    GuideItem(
                        title = "RSRP / SS-RSRP（電波の強さ / dBm）",
                        detail = "-80.0以上: 非常に良好 / -80.1〜-90.0: 良好 / -90.1〜-100.0: 普通 / -100.1〜-110.0: 弱い / -110.1以下: 非常に弱い"
                    )
                    GuideItem(
                        title = "RSRQ / SS-RSRQ（電波品質・混雑度 / dB）",
                        detail = "-10.0以上: 非常に良好 / -10.1〜-15.0: 良好 / -15.1〜-20.0: 普通〜混雑 / -20.1以下: 劣化・干渉あり"
                    )
                    GuideItem(
                        title = "SINR / SS-SINR（信号対雑音比 / dB）",
                        detail = "20以上: 非常に良好 / 13〜19: 良好 / 0〜12: 普通 / 0未満: ノイズが多く速度低下しやすい"
                    )
                    GuideItem(
                        title = "※分解能に関する補足",
                        detail = "Android 標準 API (CellSignalStrengthLte / Nr) は仕様上 1 dBm / 1 dB 単位の整数返却となるため瞬時値の小数第1位は .0 表示となります（平均値は 0.1 単位で集計されます）。"
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideItem(title: String, detail: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatOneDecimal(value: Double): String =
    String.format(Locale.US, "%.1f", value)

private fun formatDecimalStats(stats: MetricStats?): String {
    if (stats == null) return "最小 -- / 平均 -- / 最大 --"
    return String.format(
        Locale.US,
        "最小 %.1f / 平均 %.1f / 最大 %.1f",
        stats.min,
        stats.average,
        stats.max
    )
}

private fun formatIntegerStats(stats: MetricStats?): String {
    if (stats == null) return "最小 -- / 平均 -- / 最大 --"
    return String.format(
        Locale.US,
        "最小 %d / 平均 %.1f / 最大 %d",
        stats.min.toInt(),
        stats.average,
        stats.max.toInt()
    )
}

private fun formatTime(timestampMillis: Long?): String {
    if (timestampMillis == null) return "--:--:--.-"
    return MeasurementIntervalConfig.formatTimestampTenths(timestampMillis)
}
