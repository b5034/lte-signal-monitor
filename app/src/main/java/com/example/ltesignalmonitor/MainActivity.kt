package com.example.ltesignalmonitor

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ltesignalmonitor.ui.BandLockContent
import com.example.ltesignalmonitor.ui.LteMonitorContent
import com.example.ltesignalmonitor.ui.LteMonitorViewModel
import com.example.ltesignalmonitor.ui.PingMonitorContent
import com.example.ltesignalmonitor.ui.PingMonitorViewModel
import com.example.ltesignalmonitor.ui.RecordingModePickerDialog
import com.example.ltesignalmonitor.ui.SignalGraphContent
import com.example.ltesignalmonitor.ui.theme.LteSignalMonitorTheme

private enum class AppTab(val label: String) {
    LTE("4G / 5G"),
    GRAPH("グラフ"),
    BAND_LOCK("バンド固定"),
    PING("Ping")
}

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LteSignalMonitorTheme {
                val lteViewModel: LteMonitorViewModel = viewModel()
                val pingViewModel: PingMonitorViewModel = viewModel()
                val lteState by lteViewModel.uiState.collectAsStateWithLifecycle()
                val pingState by pingViewModel.uiState.collectAsStateWithLifecycle()
                val lifecycleOwner = LocalLifecycleOwner.current
                var selectedTab by rememberSaveable { mutableStateOf(AppTab.LTE) }
                var showLteModePicker by rememberSaveable { mutableStateOf(false) }
                var showPingModePicker by rememberSaveable { mutableStateOf(false) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    lteViewModel.onPermissionsUpdated()
                }

                val requestPermissionsAction = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.READ_PHONE_STATE
                        )
                    )
                }

                val openAppSettingsAction: () -> Unit = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)
                    )
                    runCatching { startActivity(intent) }
                        .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
                }

                // フォアグラウンド中のみ監視し、バックグラウンド移行時は停止する（画面回転時は継続）
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> lteViewModel.setForeground(true)
                            Lifecycle.Event.ON_RESUME -> lteViewModel.refreshEnvironmentStatus()
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    lteViewModel.setForeground(false)
                                    pingViewModel.onEnterBackground()
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        if (!isChangingConfigurations) {
                            lteViewModel.setForeground(false)
                            pingViewModel.onEnterBackground()
                        }
                    }
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (selectedTab) {
                                            AppTab.LTE -> Icons.Rounded.SignalCellularAlt
                                            AppTab.GRAPH -> Icons.AutoMirrored.Rounded.ShowChart
                                            AppTab.BAND_LOCK -> Icons.Rounded.Lock
                                            AppTab.PING -> Icons.Rounded.NetworkPing
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when (selectedTab) {
                                            AppTab.LTE -> "4G / 5G 電波品質モニター"
                                            AppTab.GRAPH -> "RSRP・RSRQ グラフ"
                                            AppTab.BAND_LOCK -> "周波数・バンド固定 (Galaxy)"
                                            AppTab.PING -> "Ping モニター"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                when (selectedTab) {
                                    AppTab.LTE, AppTab.GRAPH, AppTab.BAND_LOCK -> {
                                        if (lteState.hasPermissions) {
                                            IconButton(onClick = lteViewModel::refreshNow) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = "即時更新"
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (lteState.isMonitoring) {
                                                        lteViewModel.stopMonitoring()
                                                    } else {
                                                        showLteModePicker = true
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (lteState.isMonitoring) {
                                                        Icons.Rounded.Stop
                                                    } else {
                                                        Icons.Rounded.PlayArrow
                                                    },
                                                    contentDescription = if (lteState.isMonitoring) "停止" else "再生"
                                                )
                                            }
                                        }
                                    }
                                    AppTab.PING -> {
                                        if (
                                            pingState.samples.isNotEmpty() ||
                                            pingState.liveSamples.isNotEmpty() ||
                                            pingState.stats.sentCount > 0
                                        ) {
                                            IconButton(onClick = pingViewModel::clearHistory) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "履歴クリア"
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                if (pingState.isRunning) {
                                                    pingViewModel.stop()
                                                } else {
                                                    showPingModePicker = true
                                                }
                                            },
                                            enabled = pingState.targetHost.isNotBlank()
                                        ) {
                                            Icon(
                                                imageVector = if (pingState.isRunning) {
                                                    Icons.Rounded.Stop
                                                } else {
                                                    Icons.Rounded.PlayArrow
                                                },
                                                contentDescription = if (pingState.isRunning) "停止" else "再生"
                                            )
                                        }
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == AppTab.LTE,
                                onClick = { selectedTab = AppTab.LTE },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.SignalCellularAlt,
                                        contentDescription = AppTab.LTE.label
                                    )
                                },
                                label = { Text(AppTab.LTE.label) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.GRAPH,
                                onClick = { selectedTab = AppTab.GRAPH },
                                icon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                        contentDescription = AppTab.GRAPH.label
                                    )
                                },
                                label = { Text(AppTab.GRAPH.label) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.BAND_LOCK,
                                onClick = { selectedTab = AppTab.BAND_LOCK },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = AppTab.BAND_LOCK.label
                                    )
                                },
                                label = { Text(AppTab.BAND_LOCK.label) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.PING,
                                onClick = { selectedTab = AppTab.PING },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.NetworkPing,
                                        contentDescription = AppTab.PING.label
                                    )
                                },
                                label = { Text(AppTab.PING.label) }
                            )
                        }
                    }
                ) { innerPadding ->
                    when (selectedTab) {
                        AppTab.LTE -> LteMonitorContent(
                            modifier = Modifier.padding(innerPadding),
                            uiState = lteState,
                            onRequestPermissions = requestPermissionsAction,
                            onOpenAppSettings = openAppSettingsAction,
                            onOpenLocationSettings = {
                                runCatching {
                                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                }.onFailure {
                                    runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                }
                            },
                            onSelectInterval = lteViewModel::setIntervalMillis,
                            onClickPlay = { showLteModePicker = true },
                            onStopMonitoring = lteViewModel::stopMonitoring,
                            onResetStats = lteViewModel::resetStats,
                            onOpenBandLockTab = { selectedTab = AppTab.BAND_LOCK }
                        )

                        AppTab.GRAPH -> SignalGraphContent(
                            modifier = Modifier.padding(innerPadding),
                            uiState = lteState,
                            onRequestPermissions = requestPermissionsAction,
                            onOpenAppSettings = openAppSettingsAction,
                            onClickPlay = { showLteModePicker = true },
                            onStopMonitoring = lteViewModel::stopMonitoring,
                            onSelectWindowSize = lteViewModel::setGraphWindowSize,
                            onSelectSourceMode = lteViewModel::setGraphSourceMode,
                            onClearHistory = lteViewModel::clearGraphHistory,
                            onSaveCurrentLogNow = lteViewModel::saveCurrentLogNow,
                            onReadSavedLog = lteViewModel::readSavedLogText,
                            onExportLogToUri = lteViewModel::exportTextToUri,
                            onDeleteSavedLog = lteViewModel::deleteSavedLog
                        )

                        AppTab.BAND_LOCK -> BandLockContent(
                            modifier = Modifier.padding(innerPadding),
                            uiState = lteState,
                            onRequestPermissions = requestPermissionsAction,
                            onSelectTargetBand = lteViewModel::selectTargetBand,
                            onUpdateTargetEarfcn = lteViewModel::updateTargetEarfcnText,
                            onLockCurrentAsTarget = lteViewModel::lockCurrentConnectionAsTarget,
                            onClearTarget = lteViewModel::clearBandLockTarget
                        )

                        AppTab.PING -> PingMonitorContent(
                            modifier = Modifier.padding(innerPadding),
                            uiState = pingState,
                            onTargetHostChange = pingViewModel::updateTargetHost,
                            onTcpPortChange = pingViewModel::updateTcpPortText,
                            onSelectPreset = pingViewModel::selectPreset,
                            onSelectProtocol = pingViewModel::selectProtocol,
                            onSelectIntervalMillis = pingViewModel::selectIntervalMillis,
                            onClickPlay = { showPingModePicker = true },
                            onStopRunning = pingViewModel::stop,
                            onClearHistory = pingViewModel::clearHistory,
                            onSaveCurrentLogNow = pingViewModel::saveCurrentLogNow,
                            onReadSavedLog = pingViewModel::readSavedLogText,
                            onExportLogToUri = pingViewModel::exportTextToUri,
                            onDeleteSavedLog = pingViewModel::deleteSavedLog
                        )
                    }

                    if (showLteModePicker) {
                        RecordingModePickerDialog(
                            title = "4G / 5G 測定モードを選択",
                            onSelectMode = { mode ->
                                showLteModePicker = false
                                lteViewModel.startMonitoring(mode)
                            },
                            onDismiss = { showLteModePicker = false }
                        )
                    }

                    if (showPingModePicker) {
                        RecordingModePickerDialog(
                            title = "Ping 測定モードを選択",
                            onSelectMode = { mode ->
                                showPingModePicker = false
                                pingViewModel.start(mode)
                            },
                            onDismiss = { showPingModePicker = false }
                        )
                    }
                }
            }
        }
    }
}
