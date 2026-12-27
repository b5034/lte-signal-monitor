package com.example.ltesignalmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ltesignalmonitor.data.GalaxyBandLockHelper
import com.example.ltesignalmonitor.data.LteBandResolver
import com.example.ltesignalmonitor.data.NrBandResolver
import com.example.ltesignalmonitor.model.BandLockStatus
import com.example.ltesignalmonitor.model.LteBandOption
import java.util.Locale

@Composable
fun BandLockContent(
    modifier: Modifier = Modifier,
    uiState: LteMonitorUiState,
    onRequestPermissions: () -> Unit,
    onSelectTargetBand: (Int?, Boolean) -> Unit,
    onUpdateTargetEarfcn: (String) -> Unit,
    onLockCurrentAsTarget: () -> Unit,
    onClearTarget: () -> Unit
) {
    val context = LocalContext.current
    val isSamsung = remember { GalaxyBandLockHelper.isSamsungDevice() }
    val deviceName = remember { GalaxyBandLockHelper.deviceLabel() }
    val oneUiLabel = remember { GalaxyBandLockHelper.oneUiVersionLabel() }
    val bandSelectBlocked = remember { GalaxyBandLockHelper.isBandSelectLikelyBlocked() }
    var feedbackMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var feedbackIsSuccess by rememberSaveable { mutableStateOf(true) }

    fun handleLaunch(result: GalaxyBandLockHelper.LaunchResult) {
        feedbackIsSuccess = result.launched
        feedbackMessage = result.message
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!uiState.hasPermissions) {
            item {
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
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "電波監視の権限が未許可です",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "固定状態の確認には位置情報・電話の状態の権限が必要です。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(onClick = onRequestPermissions) {
                            Text(
                                text = "許可",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            LiveLockStatusCard(
                uiState = uiState,
                isSamsung = isSamsung,
                deviceName = deviceName,
                oneUiLabel = oneUiLabel
            )
        }

        item {
            GalaxyLauncherCard(
                isSamsung = isSamsung,
                bandSelectBlocked = bandSelectBlocked,
                feedbackMessage = feedbackMessage,
                feedbackIsSuccess = feedbackIsSuccess,
                onLaunchBandSelection = {
                    handleLaunch(GalaxyBandLockHelper.launchGalaxyBandSelection(context))
                },
                onOpenServiceMode = {
                    handleLaunch(GalaxyBandLockHelper.openServiceModeDialer(context))
                },
                onCopyServiceCode = {
                    handleLaunch(
                        GalaxyBandLockHelper.copyCodeToClipboard(
                            context,
                            GalaxyBandLockHelper.SERVICE_MODE_CODE
                        )
                    )
                },
                onOpenRadioInfo = {
                    handleLaunch(GalaxyBandLockHelper.openRadioInfoDialer(context))
                },
                onOpenNetworkSettings = {
                    handleLaunch(GalaxyBandLockHelper.openMobileNetworkSettings(context))
                }
            )
        }

        item {
            TargetBandSelectorCard(
                uiState = uiState,
                onSelectTargetBand = onSelectTargetBand,
                onUpdateTargetEarfcn = onUpdateTargetEarfcn,
                onLockCurrentAsTarget = onLockCurrentAsTarget,
                onClearTarget = onClearTarget
            )
        }

        item {
            val allBandOptions = LteBandResolver.japanBandOptions + NrBandResolver.japanNrBandOptions
            GalaxyProcedureGuideCard(
                selectedBandOption = allBandOptions.firstOrNull {
                    it.band == uiState.targetBand && it.isNr == uiState.targetIsNr
                }
            )
        }
    }
}

@Composable
private fun LiveLockStatusCard(
    uiState: LteMonitorUiState,
    isSamsung: Boolean,
    deviceName: String,
    oneUiLabel: String?
) {
    val snapshot = uiState.snapshot
    val lockStatus = uiState.bandLockStatus
    val statusColor = when (lockStatus) {
        BandLockStatus.LOCKED -> Color(0xFF16A34A)
        BandLockStatus.MISMATCH -> Color(0xFFEA580C)
        BandLockStatus.NO_LTE -> Color(0xFFDC2626)
        BandLockStatus.NONE -> Color(0xFF64748B)
    }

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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = deviceName.ifBlank { "Android 端末" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSamsung) {
                        Color(0xFF0284C7).copy(alpha = 0.14f)
                    } else {
                        Color(0xFFD97706).copy(alpha = 0.14f)
                    }
                ) {
                    Text(
                        text = if (isSamsung) {
                            listOfNotNull("Galaxy 検出", oneUiLabel).joinToString(" • ")
                        } else {
                            "非Galaxy端末"
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSamsung) Color(0xFF0284C7) else Color(0xFFD97706),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 現在の接続情報（4G / 5G 両対応）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "現在の接続 (${snapshot?.connectionMode?.shortLabel ?: "--"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val activeBandText = buildList {
                        snapshot?.nrData?.bandInfo?.let { info ->
                            val f = info.downlinkMhz?.let { String.format(Locale.US, "%.1f MHz", it) } ?: info.frequencyLabel
                            add("${info.bandCode} ($f)")
                        }
                        snapshot?.bandInfo?.let { info ->
                            val f = info.downlinkMhz?.let { String.format(Locale.US, "%.1f MHz", it) } ?: info.frequencyLabel
                            add("${info.bandCode} ($f)")
                        }
                    }.joinToString(" + ").ifEmpty { "--" }
                    Text(
                        text = activeBandText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "ARFCN / RSRP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val arfcnStr = (snapshot?.nrData?.nrarfcn ?: snapshot?.earfcn)?.toString() ?: "--"
                    val rsrpStr = snapshot?.primaryRsrpDbm?.let {
                        String.format(Locale.US, "%.1f dBm", it)
                    } ?: "--"
                    Text(
                        text = "$arfcnStr / $rsrpStr",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 固定判定バナー
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when (lockStatus) {
                        BandLockStatus.LOCKED -> Icons.Rounded.CheckCircle
                        BandLockStatus.MISMATCH, BandLockStatus.NO_LTE -> Icons.Rounded.Warning
                        BandLockStatus.NONE -> Icons.Rounded.LockOpen
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = lockStatus.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                    val detail = when (lockStatus) {
                        BandLockStatus.NONE ->
                            "下で目標バンドまたは EARFCN を選ぶと、固定状態をリアルタイム監視します。"
                        BandLockStatus.LOCKED ->
                            "目標（${uiState.targetSummaryLabel}）に接続中です。"
                        BandLockStatus.MISMATCH ->
                            "目標（${uiState.targetSummaryLabel}）と異なるバンド/EARFCN に接続中です。Galaxy 設定を確認してください。"
                        BandLockStatus.NO_LTE ->
                            "4G (LTE) セルが未検出です。Galaxy 設定で LTE のみ/対象バンドを有効にしてください。"
                    }
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GalaxyLauncherCard(
    isSamsung: Boolean,
    bandSelectBlocked: Boolean,
    feedbackMessage: String?,
    feedbackIsSuccess: Boolean,
    onLaunchBandSelection: () -> Unit,
    onOpenServiceMode: () -> Unit,
    onCopyServiceCode: () -> Unit,
    onOpenRadioInfo: () -> Unit,
    onOpenNetworkSettings: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Galaxy バンド固定メニューを開く",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Android の仕様上、アプリ単体でモデムのバンドを直接書き換えることはできないため、Galaxy 標準のバンド選択画面または ServiceMode から固定します。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // ① Galaxy HiddenNetworkSetting（Band Selection）
            Button(
                onClick = onLaunchBandSelection,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("① Galaxy バンド選択画面を開く")
            }

            // ② ServiceMode (*#2263#) + コピー
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenServiceMode,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dialpad,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("② ServiceMode (*#2263#)")
                }
                IconButton(onClick = onCopyServiceCode) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "*#2263# をコピー"
                    )
                }
            }

            // ③ 携帯電話情報 (*#*#4636#*#*) & モバイルネットワーク設定
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenRadioInfo,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("③ LTEのみ (*#*#4636#*#*)")
                }
                OutlinedButton(
                    onClick = onOpenNetworkSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("通信設定")
                }
            }

            if (isSamsung && bandSelectBlocked) {
                Text(
                    text = "※この端末の One UI は 6.0 以降のため、OS やキャリア（docomo 等）のセキュリティ制限により、非Rootの通常アプリからバンド選択画面（①）や *#2263#（②）での特定バンド固定はブロックされている場合があります。その場合は「通信設定」での 4G/5G 優先切替と、本アプリの接続バンド監視をご利用ください。",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD97706)
                )
            }

            if (!isSamsung) {
                Text(
                    text = "※現在 Samsung Galaxy 以外の端末で実行中です。①②は Galaxy 専用機能のため動作しない場合があります。",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD97706)
                )
            }

            if (feedbackMessage != null) {
                val borderColor = if (feedbackIsSuccess) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                } else {
                    Color(0xFFEA580C).copy(alpha = 0.6f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (feedbackIsSuccess) MaterialTheme.colorScheme.primary else Color(0xFFEA580C)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = feedbackMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetBandSelectorCard(
    uiState: LteMonitorUiState,
    onSelectTargetBand: (Int?, Boolean) -> Unit,
    onUpdateTargetEarfcn: (String) -> Unit,
    onLockCurrentAsTarget: () -> Unit,
    onClearTarget: () -> Unit
) {
    val allOptions = LteBandResolver.japanBandOptions + NrBandResolver.japanNrBandOptions
    val selectedOption = allOptions.firstOrNull {
        it.band == uiState.targetBand && it.isNr == uiState.targetIsNr
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "固定ターゲット監視（4G / 5G バンド）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (uiState.targetBand != null || uiState.targetEarfcn != null) {
                    TextButton(onClick = onClearTarget) {
                        Text("解除")
                    }
                }
            }

            OutlinedButton(
                onClick = onLockCurrentAsTarget,
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.snapshot?.isAnySignalDetected == true
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("現在接続中のバンド / ARFCN を目標に設定")
            }

            Text(
                text = "5G NR バンド",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF7C3AED)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NrBandResolver.japanNrBandOptions.forEach { option ->
                    FilterChip(
                        selected = uiState.targetIsNr && uiState.targetBand == option.band,
                        onClick = { onSelectTargetBand(option.band, true) },
                        label = { Text("${option.shortCode} (${option.frequencyLabel.removeSuffix(" MHz")})") }
                    )
                }
            }

            Text(
                text = "4G LTE バンド",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LteBandResolver.japanBandOptions.forEach { option ->
                    FilterChip(
                        selected = !uiState.targetIsNr && uiState.targetBand == option.band,
                        onClick = { onSelectTargetBand(option.band, false) },
                        label = { Text("${option.shortCode} (${option.frequencyLabel.removeSuffix(" MHz")})") }
                    )
                }
            }

            if (selectedOption != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedOption.displayName} • ${selectedOption.frequencyLabel} (${selectedOption.duplexMode})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "主なキャリア: ${selectedOption.carriersHint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${if (selectedOption.isNr) "NR-ARFCN" else "EARFCN"}\n${selectedOption.earfcnRangeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = uiState.targetEarfcnText,
                onValueChange = onUpdateTargetEarfcn,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("目標 EARFCN / NR-ARFCN（任意）") },
                placeholder = { Text("例: 100 / 6100 / 640000") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
    }
}

@Composable
private fun GalaxyProcedureGuideCard(selectedBandOption: LteBandOption?) {
    val targetBandName = selectedBandOption?.let {
        val code = if (it.isNr) "NR_B${it.band}" else "LTE_B${it.band}"
        "$code (${it.frequencyLabel})"
    } ?: "固定したいバンド（例: LTE_B1 / LTE_B19 / NR_B78）"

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
                text = "Galaxy でのバンド固定手順（目安）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Text(
                text = "【方法A】①「Galaxy バンド選択画面」が開く端末（One UI 4 以前など）\n" +
                    "1. 画面左上のメニュー（≡）→「Band Selection」を開く\n" +
                    "2.「Selection」スイッチをオンにし、$targetBandName のみチェックを入れる\n" +
                    "3. 本アプリに戻り、上のステータスが「固定確認済み」になることを確認",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Text(
                text = "【方法B】② ServiceMode (*#2263#) を使う手順\n" +
                    "1.「② ServiceMode (*#2263#)」を押し、Samsung 標準の電話アプリで開く\n" +
                    "2. SIM スロットを選択 →「Clear all bands」または「[2] LTE」を開く\n" +
                    "3. $targetBandName に「*」を付けて「Go Main」→「Apply band configuration」を実行\n" +
                    "※解除時は同じ画面で「Select All Bands」→「Apply band configuration」を実行してください。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Text(
                text = "※キャリア版ファームウェアや最新 One UI のセキュリティ更新によっては、OS 側で *#2263# やバンド選択画面が無効化されている場合があります。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
