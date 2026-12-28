package com.example.ltesignalmonitor.ui

import com.example.ltesignalmonitor.data.SignalLogFormatter
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.MetricStats
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.SessionStats
import com.example.ltesignalmonitor.model.SignalQualityRank

enum class GraphMetricSourceKind {
    NR_5G,
    LTE_ANCHOR,
    LTE_4G
}

data class GraphMetricBinding(
    val title: String,
    val isNr: Boolean,
    val sourceKind: GraphMetricSourceKind,
    val currentValue: Double?,
    val rank: SignalQualityRank,
    val stats: MetricStats?
)

/**
 * グラフ表示用（4G LTE / 5G NR / NSA アンカーフォールバック）の値・ランク・統計・タイトルを
 * 指標単位で一貫解決するピュアヘルパー。
 */
object SignalGraphSelector {

    fun hasAnyPlotMetric(snapshot: LteSignalSnapshot): Boolean =
        snapshot.rsrpDbm != null ||
            snapshot.rsrqDb != null ||
            snapshot.nrData?.ssRsrpDbm != null ||
            snapshot.nrData?.ssRsrqDb != null

    fun rsrpValue(snapshot: LteSignalSnapshot, sourceMode: GraphSourceMode): Double? =
        when (sourceMode) {
            GraphSourceMode.NR_5G -> snapshot.nrData?.ssRsrpDbm
            GraphSourceMode.LTE_4G -> snapshot.rsrpDbm
            GraphSourceMode.AUTO -> snapshot.primaryRsrpDbm
        }

    fun rsrqValue(snapshot: LteSignalSnapshot, sourceMode: GraphSourceMode): Double? =
        when (sourceMode) {
            GraphSourceMode.NR_5G -> snapshot.nrData?.ssRsrqDb
            GraphSourceMode.LTE_4G -> snapshot.rsrqDb
            GraphSourceMode.AUTO -> snapshot.primaryRsrqDb
        }

    fun sinrValue(snapshot: LteSignalSnapshot, sourceMode: GraphSourceMode): Int? =
        when (sourceMode) {
            GraphSourceMode.NR_5G -> snapshot.nrData?.ssSinrDb
            GraphSourceMode.LTE_4G -> snapshot.sinrDb
            GraphSourceMode.AUTO -> snapshot.primarySinrDb
        }

    fun arfcnValue(snapshot: LteSignalSnapshot, sourceMode: GraphSourceMode): Int? =
        when (sourceMode) {
            GraphSourceMode.NR_5G -> snapshot.nrData?.nrarfcn
            GraphSourceMode.LTE_4G -> snapshot.earfcn
            GraphSourceMode.AUTO -> when (snapshot.connectionMode) {
                CellularConnectionMode.NR_SA -> snapshot.nrData?.nrarfcn
                CellularConnectionMode.NR_NSA -> snapshot.nrData?.nrarfcn ?: snapshot.earfcn
                else -> snapshot.earfcn ?: snapshot.nrData?.nrarfcn
            }
        }

    fun resolveRsrpBinding(
        snapshot: LteSignalSnapshot?,
        samples: List<LteSignalSnapshot>,
        sourceMode: GraphSourceMode,
        sessionStats: SessionStats
    ): GraphMetricBinding = resolveBinding(
        metricName = "RSRP",
        isRsrp = true,
        snapshot = snapshot,
        samples = samples,
        sourceMode = sourceMode,
        sessionStats = sessionStats
    )

    fun resolveRsrqBinding(
        snapshot: LteSignalSnapshot?,
        samples: List<LteSignalSnapshot>,
        sourceMode: GraphSourceMode,
        sessionStats: SessionStats
    ): GraphMetricBinding = resolveBinding(
        metricName = "RSRQ",
        isRsrp = false,
        snapshot = snapshot,
        samples = samples,
        sourceMode = sourceMode,
        sessionStats = sessionStats
    )

    fun computeSeriesStats(values: List<Double?>): MetricStats? {
        var acc: MetricStats? = null
        for (value in values) {
            if (value != null && value.isFinite()) {
                acc = acc?.record(value) ?: MetricStats.single(value)
            }
        }
        return acc
    }

    private fun resolveBinding(
        metricName: String,
        isRsrp: Boolean,
        snapshot: LteSignalSnapshot?,
        samples: List<LteSignalSnapshot>,
        sourceMode: GraphSourceMode,
        sessionStats: SessionStats
    ): GraphMetricBinding {
        val valueSelector: (LteSignalSnapshot) -> Double? = { snap ->
            if (isRsrp) rsrpValue(snap, sourceMode) else rsrqValue(snap, sourceMode)
        }
        val refSnapshot = snapshot ?: samples.lastOrNull()
        val sourceKind = determineSourceKind(refSnapshot, isRsrp, sourceMode)
        val isNr = sourceKind == GraphMetricSourceKind.NR_5G

        val title = when (sourceKind) {
            GraphMetricSourceKind.NR_5G -> "5G SS-$metricName 推移"
            GraphMetricSourceKind.LTE_ANCHOR -> "4G (アンカー) $metricName 推移"
            GraphMetricSourceKind.LTE_4G -> "4G $metricName 推移"
        }

        val currentValue = snapshot?.let(valueSelector)
        val rank = if (isNr) {
            val nr = snapshot?.nrData
            if (isRsrp) nr?.rsrpRank ?: SignalQualityRank.UNKNOWN else nr?.rsrqRank ?: SignalQualityRank.UNKNOWN
        } else {
            if (isRsrp) snapshot?.rsrpRank ?: SignalQualityRank.UNKNOWN else snapshot?.rsrqRank ?: SignalQualityRank.UNKNOWN
        }

        val sessionMetricStats = if (isNr) {
            if (isRsrp) sessionStats.nrRsrp else sessionStats.nrRsrq
        } else {
            if (isRsrp) sessionStats.rsrp else sessionStats.rsrq
        }
        val resolvedStats = sessionMetricStats ?: computeSeriesStats(samples.map(valueSelector))

        return GraphMetricBinding(
            title = title,
            isNr = isNr,
            sourceKind = sourceKind,
            currentValue = currentValue,
            rank = rank,
            stats = resolvedStats
        )
    }

    private fun determineSourceKind(
        refSnapshot: LteSignalSnapshot?,
        isRsrp: Boolean,
        sourceMode: GraphSourceMode
    ): GraphMetricSourceKind = when (sourceMode) {
        GraphSourceMode.NR_5G -> GraphMetricSourceKind.NR_5G
        GraphSourceMode.LTE_4G -> GraphMetricSourceKind.LTE_4G
        GraphSourceMode.AUTO -> {
            val nrMetric = if (isRsrp) refSnapshot?.nrData?.ssRsrpDbm else refSnapshot?.nrData?.ssRsrqDb
            val lteMetric = if (isRsrp) refSnapshot?.rsrpDbm else refSnapshot?.rsrqDb
            when (refSnapshot?.connectionMode) {
                CellularConnectionMode.NR_SA -> GraphMetricSourceKind.NR_5G
                CellularConnectionMode.NR_NSA -> when {
                    nrMetric != null -> GraphMetricSourceKind.NR_5G
                    lteMetric != null -> GraphMetricSourceKind.LTE_ANCHOR
                    else -> GraphMetricSourceKind.NR_5G
                }
                else -> if (lteMetric == null && nrMetric != null) {
                    GraphMetricSourceKind.NR_5G
                } else {
                    GraphMetricSourceKind.LTE_4G
                }
            }
        }
    }
}

/**
 * ViewModel の測定モード別履歴・統計遷移をテスト可能な純粋関数として提供するレデューサ。
 */
object LteSignalStateReducer {

    fun startMonitoring(
        state: LteMonitorUiState,
        mode: MonitoringRecordMode
    ): LteMonitorUiState {
        val resetForMonitorOnly = mode == MonitoringRecordMode.MONITOR_ONLY
        val replacingPreviewOnly = !state.isMonitoring &&
            state.history.isEmpty() &&
            mode == MonitoringRecordMode.SAVE_LOG
        val resumingSavedFromMonitorOnly = mode == MonitoringRecordMode.SAVE_LOG &&
            state.recordMode == MonitoringRecordMode.MONITOR_ONLY &&
            state.history.isNotEmpty()
        val clearLive = resetForMonitorOnly || replacingPreviewOnly
        val restoredStats = if (resumingSavedFromMonitorOnly) {
            state.history.fold(SessionStats()) { acc, snap -> acc.append(snap) }
        } else {
            null
        }
        return state.copy(
            isMonitoring = true,
            recordMode = mode,
            lastLogSaveMessage = null,
            liveHistory = when {
                clearLive -> emptyList()
                resumingSavedFromMonitorOnly -> state.history
                else -> state.liveHistory
            },
            liveSwitchEvents = when {
                clearLive -> emptyList()
                resumingSavedFromMonitorOnly -> state.switchEvents
                else -> state.liveSwitchEvents
            },
            liveStats = when {
                clearLive -> SessionStats()
                restoredStats != null -> restoredStats
                else -> state.liveStats
            },
            stats = when {
                resetForMonitorOnly -> SessionStats()
                restoredStats != null -> restoredStats
                else -> state.stats
            },
            lastValidNrRsrpDbm = if (clearLive) null else state.lastValidNrRsrpDbm,
            lastValidNrRsrpTimestampMillis = if (clearLive) null else state.lastValidNrRsrpTimestampMillis,
            lastValidNrRsrpLabel = if (clearLive) null else state.lastValidNrRsrpLabel,
            lastValidNrBandLabel = if (clearLive) null else state.lastValidNrBandLabel
        )
    }

    fun appendSnapshot(
        state: LteMonitorUiState,
        snap: LteSignalSnapshot,
        isLocationEnabled: Boolean,
        recordToSavedLog: Boolean,
        updateLiveGraph: Boolean,
        updateSessionStats: Boolean,
        maxLiveHistorySamples: Int = 360,
        maxSavedHistorySamples: Int = 2000,
        maxSwitchEvents: Int = 100
    ): LteMonitorUiState {
        val canPlot = snap.isAnySignalDetected && SignalGraphSelector.hasAnyPlotMetric(snap)
        val newEvents = if (updateLiveGraph || recordToSavedLog) {
            SignalLogFormatter.detectSwitchEvents(state.snapshot, snap)
        } else {
            emptyList()
        }

        val nextLiveHistory = if (updateLiveGraph && canPlot) {
            (state.liveHistory + snap).takeLast(maxLiveHistorySamples)
        } else {
            state.liveHistory
        }
        val nextLiveSwitchEvents = if (updateLiveGraph && newEvents.isNotEmpty()) {
            (state.liveSwitchEvents + newEvents).takeLast(maxSwitchEvents)
        } else {
            state.liveSwitchEvents
        }
        val nextLiveStats = if (updateLiveGraph) {
            state.liveStats.append(snap)
        } else {
            state.liveStats
        }

        val nextHistory = if (recordToSavedLog && canPlot) {
            (state.history + snap).takeLast(maxSavedHistorySamples)
        } else {
            state.history
        }
        val nextSwitchEvents = if (recordToSavedLog && newEvents.isNotEmpty()) {
            (state.switchEvents + newEvents).takeLast(maxSwitchEvents)
        } else {
            state.switchEvents
        }
        val nextStats = if (updateSessionStats) {
            state.stats.append(snap)
        } else {
            state.stats
        }

        val validNrRsrp = snap.nrData?.ssRsrpDbm
        return state.copy(
            isLocationEnabled = isLocationEnabled,
            snapshot = snap,
            stats = nextStats,
            liveHistory = nextLiveHistory,
            liveSwitchEvents = nextLiveSwitchEvents,
            liveStats = nextLiveStats,
            history = nextHistory,
            switchEvents = nextSwitchEvents,
            lastValidNrRsrpDbm = validNrRsrp ?: state.lastValidNrRsrpDbm,
            lastValidNrRsrpTimestampMillis = if (validNrRsrp != null) snap.timestampMillis else state.lastValidNrRsrpTimestampMillis,
            lastValidNrRsrpLabel = if (validNrRsrp != null) snap.nrData.rsrpSourceLabel else state.lastValidNrRsrpLabel,
            lastValidNrBandLabel = if (validNrRsrp != null) snap.nrData.bandInfo?.bandCode else state.lastValidNrBandLabel
        )
    }
}
