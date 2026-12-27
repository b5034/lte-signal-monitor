package com.example.ltesignalmonitor.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ltesignalmonitor.data.LogFileRepository
import com.example.ltesignalmonitor.data.LteBandResolver
import com.example.ltesignalmonitor.data.LteSignalRepository
import com.example.ltesignalmonitor.data.SignalLogFormatter
import com.example.ltesignalmonitor.model.BandLockStatus
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.SavedLogFile
import com.example.ltesignalmonitor.model.SessionStats
import com.example.ltesignalmonitor.model.SignalSwitchEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GraphSourceMode(val label: String) {
    AUTO("自動"),
    NR_5G("5G NR"),
    LTE_4G("4G LTE")
}

data class LteMonitorUiState(
    val hasPermissions: Boolean = false,
    val hasFineLocationPermission: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val isLocationEnabled: Boolean = true,
    val isMonitoring: Boolean = false,
    val recordMode: MonitoringRecordMode = MonitoringRecordMode.MONITOR_ONLY,
    val isForeground: Boolean = false,
    val intervalSeconds: Int = 2,
    val snapshot: LteSignalSnapshot? = null,
    val stats: SessionStats = SessionStats(),
    // グラフ表示用のリアルタイム履歴（モニタリングのみ・プレビュー時も波形表示するため一時保持）
    val liveHistory: List<LteSignalSnapshot> = emptyList(),
    val liveSwitchEvents: List<SignalSwitchEvent> = emptyList(),
    val liveStats: SessionStats = SessionStats(),
    // 保存対象の測定履歴（ログ保存モード時のみ記録）
    val history: List<LteSignalSnapshot> = emptyList(),
    val switchEvents: List<SignalSwitchEvent> = emptyList(),
    val savedSignalLogs: List<SavedLogFile> = emptyList(),
    val lastLogSaveMessage: String? = null,
    val graphWindowSize: Int = 60,
    val graphSourceMode: GraphSourceMode = GraphSourceMode.AUTO,
    // 周波数・バンド固定監視用ターゲット（4G LTE / 5G NR 両対応）
    val targetBand: Int? = null,
    val targetIsNr: Boolean = false,
    val targetEarfcnText: String = ""
) {
    val targetEarfcn: Int?
        get() = targetEarfcnText.toIntOrNull()

    val bandLockStatus: BandLockStatus
        get() = LteBandResolver.evaluateLockStatus(
            snapshot = snapshot,
            targetBand = targetBand,
            targetEarfcn = targetEarfcn,
            targetIsNr = targetIsNr
        )

    val targetSummaryLabel: String?
        get() {
            if (targetBand == null && targetEarfcn == null) return null
            return buildList {
                targetBand?.let { add(if (targetIsNr) "5G n$it" else "Band $it") }
                targetEarfcn?.let { add(if (targetIsNr) "NR-ARFCN $it" else "EARFCN $it") }
            }.joinToString(" / ")
        }
}

class LteMonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LteSignalRepository(application.applicationContext)
    private val logFileRepository = LogFileRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        LteMonitorUiState(
            hasPermissions = repository.hasRequiredPermissions(),
            hasFineLocationPermission = repository.hasFineLocationPermission(),
            hasPhoneStatePermission = repository.hasPhoneStatePermission(),
            isLocationEnabled = repository.isLocationServiceEnabled(),
            savedSignalLogs = logFileRepository.listSavedLogs(LogFileRepository.SIGNAL_PREFIX)
        )
    )
    val uiState: StateFlow<LteMonitorUiState> = _uiState.asStateFlow()

    private var collectionJob: Job? = null

    fun setForeground(foreground: Boolean) {
        _uiState.update {
            it.copy(
                isForeground = foreground,
                hasPermissions = repository.hasRequiredPermissions(),
                hasFineLocationPermission = repository.hasFineLocationPermission(),
                hasPhoneStatePermission = repository.hasPhoneStatePermission(),
                isLocationEnabled = repository.isLocationServiceEnabled()
            )
        }
        val state = _uiState.value
        if (foreground && state.hasPermissions && state.snapshot == null && !state.isMonitoring) {
            refreshPreviewOnce()
        }
        syncCollection()
    }

    fun onPermissionsUpdated() {
        _uiState.update {
            it.copy(
                hasPermissions = repository.hasRequiredPermissions(),
                hasFineLocationPermission = repository.hasFineLocationPermission(),
                hasPhoneStatePermission = repository.hasPhoneStatePermission(),
                isLocationEnabled = repository.isLocationServiceEnabled()
            )
        }
        val state = _uiState.value
        if (state.hasPermissions && state.snapshot == null && !state.isMonitoring) {
            refreshPreviewOnce()
        }
        syncCollection()
    }

    fun refreshEnvironmentStatus() {
        _uiState.update {
            it.copy(
                hasPermissions = repository.hasRequiredPermissions(),
                hasFineLocationPermission = repository.hasFineLocationPermission(),
                hasPhoneStatePermission = repository.hasPhoneStatePermission(),
                isLocationEnabled = repository.isLocationServiceEnabled()
            )
        }
        syncCollection()
    }

    fun startMonitoring(mode: MonitoringRecordMode) {
        _uiState.update { LteSignalStateReducer.startMonitoring(it, mode) }
        syncCollection()
    }

    fun stopMonitoring() {
        stopCollection()
        val state = _uiState.value
        var saveMsg: String? = null
        var updatedLogs = state.savedSignalLogs

        if (state.isMonitoring) {
            saveMsg = if (state.recordMode == MonitoringRecordMode.SAVE_LOG) {
                if (state.history.isNotEmpty()) {
                    val saved = logFileRepository.saveSignalLog(state.history)
                    updatedLogs = logFileRepository.listSavedLogs(LogFileRepository.SIGNAL_PREFIX)
                    if (saved != null) {
                        "停止してログファイルを保存しました: ${saved.fileName} (${saved.rowCount}件)"
                    } else {
                        "ログファイルの保存に失敗しました。"
                    }
                } else {
                    "停止しました（記録データが0件のためファイルは作成されませんでした）。"
                }
            } else {
                "モニタリングのみモードを停止しました（ログ未保存）。"
            }
        }

        _uiState.update {
            it.copy(
                isMonitoring = false,
                savedSignalLogs = updatedLogs,
                lastLogSaveMessage = saveMsg
            )
        }
    }

    fun saveCurrentLogNow() {
        val history = _uiState.value.history
        if (history.isEmpty()) {
            _uiState.update { it.copy(lastLogSaveMessage = "保存できる測定履歴がまだありません。") }
            return
        }
        val saved = logFileRepository.saveSignalLog(history)
        val updatedLogs = logFileRepository.listSavedLogs(LogFileRepository.SIGNAL_PREFIX)
        _uiState.update {
            it.copy(
                savedSignalLogs = updatedLogs,
                lastLogSaveMessage = if (saved != null) {
                    "ログを保存しました: ${saved.fileName} (${saved.rowCount}件)"
                } else {
                    "ログファイルの保存に失敗しました。"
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
                savedSignalLogs = logFileRepository.listSavedLogs(LogFileRepository.SIGNAL_PREFIX),
                lastLogSaveMessage = "$fileName を削除しました。"
            )
        }
    }

    fun clearSaveMessage() {
        _uiState.update { it.copy(lastLogSaveMessage = null) }
    }

    fun setIntervalSeconds(seconds: Int) {
        if (_uiState.value.intervalSeconds == seconds) return
        _uiState.update { it.copy(intervalSeconds = seconds) }
        restartCollectionIfActive()
    }

    fun setGraphWindowSize(size: Int) {
        _uiState.update { it.copy(graphWindowSize = size) }
    }

    fun setGraphSourceMode(mode: GraphSourceMode) {
        _uiState.update { it.copy(graphSourceMode = mode) }
    }

    fun refreshNow() {
        val hasPerm = repository.hasRequiredPermissions()
        _uiState.update {
            it.copy(
                hasPermissions = hasPerm,
                hasFineLocationPermission = repository.hasFineLocationPermission(),
                hasPhoneStatePermission = repository.hasPhoneStatePermission(),
                isLocationEnabled = repository.isLocationServiceEnabled()
            )
        }
        if (!hasPerm) return

        viewModelScope.launch {
            val snap = repository.captureSnapshotNow()
            val monitoring = _uiState.value.isMonitoring
            appendSnapshot(
                snap = snap,
                recordToSavedLog = monitoring && _uiState.value.recordMode == MonitoringRecordMode.SAVE_LOG,
                updateLiveGraph = true,
                updateSessionStats = monitoring
            )
        }
    }

    private fun refreshPreviewOnce() {
        if (!_uiState.value.hasPermissions) return
        viewModelScope.launch {
            val snap = repository.captureSnapshotNow()
            if (!_uiState.value.isMonitoring) {
                appendSnapshot(
                    snap = snap,
                    recordToSavedLog = false,
                    updateLiveGraph = _uiState.value.liveHistory.isEmpty(),
                    updateSessionStats = false
                )
            }
        }
    }

    fun resetStats() {
        _uiState.update { it.copy(stats = SessionStats()) }
    }

    fun clearGraphHistory() {
        _uiState.update {
            it.copy(
                liveHistory = emptyList(),
                liveSwitchEvents = emptyList(),
                liveStats = SessionStats(),
                history = emptyList(),
                switchEvents = emptyList(),
                stats = SessionStats()
            )
        }
    }

    fun selectTargetBand(band: Int?, isNr: Boolean = false) {
        _uiState.update { current ->
            val sameSelection = current.targetBand == band && current.targetIsNr == isNr
            current.copy(
                targetBand = if (sameSelection) null else band,
                targetIsNr = if (sameSelection) false else isNr
            )
        }
    }

    fun updateTargetEarfcnText(text: String) {
        val digitsOnly = text.filter { it.isDigit() }.take(7)
        _uiState.update { it.copy(targetEarfcnText = digitsOnly) }
    }

    fun lockCurrentConnectionAsTarget() {
        val snap = _uiState.value.snapshot ?: return
        if (!snap.isAnySignalDetected) return

        val preferNr = snap.connectionMode == CellularConnectionMode.NR_SA ||
            (snap.connectionMode == CellularConnectionMode.NR_NSA && snap.nrData?.bandInfo != null)

        if (preferNr && snap.nrData != null) {
            _uiState.update {
                it.copy(
                    targetBand = snap.nrData.bandInfo?.band?.takeIf { b -> b > 0 },
                    targetIsNr = true,
                    targetEarfcnText = snap.nrData.nrarfcn?.toString().orEmpty()
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    targetBand = snap.bandInfo?.band?.takeIf { b -> b > 0 },
                    targetIsNr = false,
                    targetEarfcnText = snap.earfcn?.toString().orEmpty()
                )
            }
        }
    }

    fun clearBandLockTarget() {
        _uiState.update { it.copy(targetBand = null, targetIsNr = false, targetEarfcnText = "") }
    }

    private fun appendSnapshot(
        snap: LteSignalSnapshot,
        recordToSavedLog: Boolean,
        updateLiveGraph: Boolean,
        updateSessionStats: Boolean
    ) {
        val locationEnabled = repository.isLocationServiceEnabled()
        _uiState.update { state ->
            LteSignalStateReducer.appendSnapshot(
                state = state,
                snap = snap,
                isLocationEnabled = locationEnabled,
                recordToSavedLog = recordToSavedLog,
                updateLiveGraph = updateLiveGraph,
                updateSessionStats = updateSessionStats,
                maxHistorySamples = MAX_HISTORY_SAMPLES,
                maxSwitchEvents = MAX_SWITCH_EVENTS
            )
        }
    }

    private fun syncCollection() {
        val state = _uiState.value
        val shouldCollect = state.hasPermissions && state.isMonitoring && state.isForeground
        if (shouldCollect) {
            if (collectionJob?.isActive != true) {
                startCollection(state.intervalSeconds)
            }
        } else {
            stopCollection()
        }
    }

    private fun restartCollectionIfActive() {
        val state = _uiState.value
        stopCollection()
        if (state.hasPermissions && state.isMonitoring && state.isForeground) {
            startCollection(state.intervalSeconds)
        }
    }

    private fun startCollection(intervalSeconds: Int) {
        collectionJob?.cancel()
        collectionJob = viewModelScope.launch {
            repository.observeLteSignal(intervalSeconds * 1000L).collect { snap ->
                val state = _uiState.value
                appendSnapshot(
                    snap = snap,
                    recordToSavedLog = state.isMonitoring && state.recordMode == MonitoringRecordMode.SAVE_LOG,
                    updateLiveGraph = state.isMonitoring,
                    updateSessionStats = state.isMonitoring
                )
            }
        }
    }

    private fun stopCollection() {
        collectionJob?.cancel()
        collectionJob = null
    }

    override fun onCleared() {
        stopCollection()
        super.onCleared()
    }

    companion object {
        private const val MAX_HISTORY_SAMPLES = 180
        private const val MAX_SWITCH_EVENTS = 100
    }
}
