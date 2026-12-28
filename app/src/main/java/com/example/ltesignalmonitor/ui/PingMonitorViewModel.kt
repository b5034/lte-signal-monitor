package com.example.ltesignalmonitor.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ltesignalmonitor.data.LogFileRepository
import com.example.ltesignalmonitor.data.PingEngine
import com.example.ltesignalmonitor.data.PingQualityEvaluator
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.PingProtocol
import com.example.ltesignalmonitor.model.PingSample
import com.example.ltesignalmonitor.model.PingSessionStats
import com.example.ltesignalmonitor.model.PingUsabilityAssessment
import com.example.ltesignalmonitor.model.SavedLogFile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PingMonitorUiState(
    val targetHost: String = "8.8.8.8",
    val tcpPortText: String = "443",
    val protocol: PingProtocol = PingProtocol.ICMP,
    val intervalMillis: Long = MeasurementIntervalConfig.DEFAULT_MILLIS,
    val timeoutMs: Int = 2000,
    val isRunning: Boolean = false,
    val recordMode: MonitoringRecordMode = MonitoringRecordMode.SAVE_LOG,
    val latestSample: PingSample? = null,
    // リアルタイムグラフ表示用（モニタリングのみ時でも直近波形を表示するため一時保持）
    val liveSamples: List<PingSample> = emptyList(),
    // 保存対象のログ（ログ保存モード時のみ記録）
    val samples: List<PingSample> = emptyList(),
    val stats: PingSessionStats = PingSessionStats(),
    val assessment: PingUsabilityAssessment = PingUsabilityAssessment(),
    val savedPingLogs: List<SavedLogFile> = emptyList(),
    val lastLogSaveMessage: String? = null
)

class PingMonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val logFileRepository = LogFileRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        PingMonitorUiState(
            savedPingLogs = logFileRepository.listSavedLogs(LogFileRepository.PING_PREFIX)
        )
    )
    val uiState: StateFlow<PingMonitorUiState> = _uiState.asStateFlow()

    private var pingJob: Job? = null
    private var sequenceCounter = 0
    private var uniqueSampleId = 0L
    private var sessionGeneration = 0L

    fun updateTargetHost(host: String) {
        _uiState.update { it.copy(targetHost = host) }
    }

    fun updateTcpPortText(portText: String) {
        val digitsOnly = portText.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(tcpPortText = digitsOnly) }
    }

    fun selectPreset(host: String) {
        if (_uiState.value.targetHost.equals(host, ignoreCase = true)) return
        val wasRunning = _uiState.value.isRunning
        val mode = _uiState.value.recordMode
        stop()
        clearHistory()
        _uiState.update { it.copy(targetHost = host) }
        if (wasRunning) {
            start(mode)
        }
    }

    fun selectProtocol(protocol: PingProtocol) {
        if (_uiState.value.protocol == protocol) return
        val wasRunning = _uiState.value.isRunning
        val mode = _uiState.value.recordMode
        stop()
        _uiState.update { it.copy(protocol = protocol) }
        if (wasRunning) {
            start(mode)
        }
    }

    fun selectIntervalMillis(intervalMillis: Long) {
        val normalized = MeasurementIntervalConfig.normalizeHalfSecondMillis(intervalMillis)
        _uiState.update { it.copy(intervalMillis = normalized) }
    }

    fun start(mode: MonitoringRecordMode = MonitoringRecordMode.SAVE_LOG) {
        if (pingJob?.isActive == true) return
        if (_uiState.value.targetHost.isBlank()) return

        _uiState.update {
            it.copy(
                isRunning = true,
                recordMode = mode,
                lastLogSaveMessage = null,
                // モニタリングのみ開始時は前セッションの一時グラフ・統計をリセットし、ログは残さない
                liveSamples = if (mode == MonitoringRecordMode.MONITOR_ONLY) emptyList() else it.liveSamples,
                stats = if (mode == MonitoringRecordMode.MONITOR_ONLY) PingSessionStats() else it.stats,
                assessment = if (mode == MonitoringRecordMode.MONITOR_ONLY) PingUsabilityAssessment() else it.assessment
            )
        }
        val activeGeneration = ++sessionGeneration
        pingJob = viewModelScope.launch {
            while (isActive) {
                val snapshotState = _uiState.value
                val seq = ++sequenceCounter
                val sampleId = ++uniqueSampleId
                val port = snapshotState.tcpPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 443
                val startedAt = System.currentTimeMillis()

                val sample = PingEngine.pingOnce(
                    sequence = seq,
                    rawTarget = snapshotState.targetHost,
                    protocol = snapshotState.protocol,
                    tcpPort = port,
                    timeoutMs = snapshotState.timeoutMs
                ).copy(id = sampleId)

                // クリア・停止前の古い計測結果は破棄する
                if (activeGeneration != sessionGeneration || !isActive) break

                _uiState.update { current ->
                    val nextStats = current.stats.record(sample)
                    val nextLiveSamples = (current.liveSamples + sample).takeLast(MAX_LIVE_CHART_SAMPLES)
                    val nextSavedSamples = if (current.recordMode == MonitoringRecordMode.SAVE_LOG) {
                        (current.samples + sample).takeLast(MAX_STORED_SAMPLES)
                    } else {
                        current.samples
                    }
                    current.copy(
                        latestSample = sample,
                        liveSamples = nextLiveSamples,
                        samples = nextSavedSamples,
                        stats = nextStats,
                        assessment = PingQualityEvaluator.evaluate(nextStats)
                    )
                }

                val elapsed = System.currentTimeMillis() - startedAt
                val waitMs = (_uiState.value.intervalMillis - elapsed).coerceAtLeast(100L)
                delay(waitMs)
            }
        }
    }

    fun stop() {
        sessionGeneration++
        pingJob?.cancel()
        pingJob = null

        val state = _uiState.value
        var saveMsg: String? = state.lastLogSaveMessage
        var updatedLogs = state.savedPingLogs

        if (state.isRunning) {
            saveMsg = if (state.recordMode == MonitoringRecordMode.SAVE_LOG) {
                if (state.samples.isNotEmpty()) {
                    val saved = logFileRepository.savePingLog(state.samples)
                    updatedLogs = logFileRepository.listSavedLogs(LogFileRepository.PING_PREFIX)
                    if (saved != null) {
                        "停止して Ping ログを保存しました: ${saved.fileName} (${saved.rowCount}件)"
                    } else {
                        "Ping ログファイルの保存に失敗しました。"
                    }
                } else {
                    "停止しました（記録データが0件です）。"
                }
            } else {
                "モニタリングのみモードを停止しました（ログ未保存）。"
            }
        }

        _uiState.update {
            it.copy(
                isRunning = false,
                savedPingLogs = updatedLogs,
                lastLogSaveMessage = saveMsg
            )
        }
    }

    fun saveCurrentLogNow() {
        val samples = _uiState.value.samples
        if (samples.isEmpty()) {
            _uiState.update { it.copy(lastLogSaveMessage = "保存できる Ping ログがまだありません。") }
            return
        }
        val saved = logFileRepository.savePingLog(samples)
        val updatedLogs = logFileRepository.listSavedLogs(LogFileRepository.PING_PREFIX)
        _uiState.update {
            it.copy(
                savedPingLogs = updatedLogs,
                lastLogSaveMessage = if (saved != null) {
                    "Ping ログを保存しました: ${saved.fileName} (${saved.rowCount}件)"
                } else {
                    "Ping ログファイルの保存に失敗しました。"
                }
            )
        }
    }

    fun readSavedLogText(fileName: String): String? = logFileRepository.readLogText(fileName)

    fun exportTextToUri(uri: Uri, content: String, label: String) {
        val ok = logFileRepository.writeTextToUri(uri, content)
        _uiState.update {
            it.copy(
                lastLogSaveMessage = if (ok) {
                    "$label を端末の指定先へ保存しました。"
                } else {
                    "$label の保存に失敗しました。"
                }
            )
        }
    }

    fun deleteSavedLog(fileName: String) {
        logFileRepository.deleteLog(fileName)
        _uiState.update {
            it.copy(
                savedPingLogs = logFileRepository.listSavedLogs(LogFileRepository.PING_PREFIX),
                lastLogSaveMessage = "$fileName を削除しました。"
            )
        }
    }

    fun clearHistory() {
        val wasRunning = _uiState.value.isRunning
        val mode = _uiState.value.recordMode
        sessionGeneration++
        pingJob?.cancel()
        pingJob = null
        sequenceCounter = 0
        _uiState.update {
            it.copy(
                isRunning = false,
                latestSample = null,
                liveSamples = emptyList(),
                samples = emptyList(),
                stats = PingSessionStats(),
                assessment = PingUsabilityAssessment(),
                lastLogSaveMessage = null
            )
        }
        if (wasRunning) {
            start(mode)
        }
    }

    fun onEnterBackground() {
        if (_uiState.value.isRunning) {
            stop()
        }
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }

    companion object {
        private const val MAX_LIVE_CHART_SAMPLES = 120
        private const val MAX_STORED_SAMPLES = 2000
    }
}
