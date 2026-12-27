package com.example.ltesignalmonitor

import com.example.ltesignalmonitor.data.LteBandResolver
import com.example.ltesignalmonitor.data.NrBandResolver
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.MonitoringRecordMode
import com.example.ltesignalmonitor.model.NrSignalData
import com.example.ltesignalmonitor.model.SessionStats
import com.example.ltesignalmonitor.model.SignalQualityRank
import com.example.ltesignalmonitor.ui.GraphMetricSourceKind
import com.example.ltesignalmonitor.ui.GraphSourceMode
import com.example.ltesignalmonitor.ui.LteMonitorUiState
import com.example.ltesignalmonitor.ui.LteSignalStateReducer
import com.example.ltesignalmonitor.ui.SignalGraphSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalGraphSelectorTest {

    private fun nsaSnapshotWithAnchorRsrq(
        timestamp: Long = 1000L,
        ssRsrp: Double? = -82.5,
        ssRsrq: Double? = null,
        lteRsrp: Double? = -94.0,
        lteRsrq: Double? = -10.5
    ): LteSignalSnapshot {
        val nrData = NrSignalData(
            nrarfcn = 640000,
            bandInfo = NrBandResolver.resolve(640000),
            pci = 101,
            tac = 1234,
            ssRsrpDbm = ssRsrp,
            ssRsrqDb = ssRsrq,
            ssSinrDb = 18,
            rsrpRank = if (ssRsrp != null) SignalQualityRank.GOOD else SignalQualityRank.UNKNOWN,
            rsrqRank = if (ssRsrq != null) SignalQualityRank.GOOD else SignalQualityRank.UNKNOWN,
            sinrRank = SignalQualityRank.GOOD,
            overallRank = SignalQualityRank.GOOD
        )
        return LteSignalSnapshot(
            timestampMillis = timestamp,
            isLteDetected = true,
            isNrDetected = true,
            connectionMode = CellularConnectionMode.NR_NSA,
            networkTypeLabel = "5G NSA (LTE+NR)",
            carrierName = "docomo",
            earfcn = 100,
            bandInfo = LteBandResolver.resolve(100),
            ltePci = 12,
            lteTac = 100,
            lteCi = 1000,
            lteBandwidthKhz = 20000,
            rsrpDbm = lteRsrp,
            rsrqDb = lteRsrq,
            sinrDb = 15,
            rsrpRank = SignalQualityRank.FAIR,
            rsrqRank = SignalQualityRank.GOOD,
            sinrRank = SignalQualityRank.GOOD,
            overallRank = SignalQualityRank.GOOD,
            nrData = nrData,
            statusNote = "ok"
        )
    }

    private fun saSnapshotWithoutRsrq(timestamp: Long = 2000L): LteSignalSnapshot {
        val nrData = NrSignalData(
            nrarfcn = 700000,
            bandInfo = NrBandResolver.resolve(700000),
            pci = 202,
            tac = 5678,
            ssRsrpDbm = -88.0,
            ssRsrqDb = null,
            ssSinrDb = 16,
            rsrpRank = SignalQualityRank.FAIR,
            rsrqRank = SignalQualityRank.UNKNOWN,
            sinrRank = SignalQualityRank.GOOD,
            overallRank = SignalQualityRank.FAIR
        )
        return LteSignalSnapshot(
            timestampMillis = timestamp,
            isLteDetected = false,
            isNrDetected = true,
            connectionMode = CellularConnectionMode.NR_SA,
            networkTypeLabel = "5G SA (NR)",
            carrierName = "docomo",
            nrData = nrData,
            overallRank = SignalQualityRank.FAIR,
            statusNote = "5G SA"
        )
    }

    @Test
    fun autoModeResolvesRsrpAndAnchorRsrqIndependentlyOnNsa() {
        val snap = nsaSnapshotWithAnchorRsrq()
        val stats = SessionStats().append(snap)

        val rsrpBinding = SignalGraphSelector.resolveRsrpBinding(
            snapshot = snap,
            samples = listOf(snap),
            sourceMode = GraphSourceMode.AUTO,
            sessionStats = stats
        )
        assertTrue(rsrpBinding.isNr)
        assertEquals(GraphMetricSourceKind.NR_5G, rsrpBinding.sourceKind)
        assertEquals("5G SS-RSRP 推移", rsrpBinding.title)
        assertEquals(-82.5, rsrpBinding.currentValue!!, 0.01)
        assertEquals(SignalQualityRank.GOOD, rsrpBinding.rank)
        assertEquals(-82.5, rsrpBinding.stats!!.average, 0.01)

        val rsrqBinding = SignalGraphSelector.resolveRsrqBinding(
            snapshot = snap,
            samples = listOf(snap),
            sourceMode = GraphSourceMode.AUTO,
            sessionStats = stats
        )
        assertFalse(rsrqBinding.isNr)
        assertEquals(GraphMetricSourceKind.LTE_ANCHOR, rsrqBinding.sourceKind)
        assertEquals("4G (アンカー) RSRQ 推移", rsrqBinding.title)
        assertEquals(-10.5, rsrqBinding.currentValue!!, 0.01)
        assertEquals(SignalQualityRank.GOOD, rsrqBinding.rank)
        assertEquals(-10.5, rsrqBinding.stats!!.average, 0.01)
    }

    @Test
    fun saWithoutSsRsrqKeepsRsrpPlottableAndLeavesRsrqNull() {
        val snap = saSnapshotWithoutRsrq()
        val stats = SessionStats().append(snap)

        val rsrpBinding = SignalGraphSelector.resolveRsrpBinding(
            snapshot = snap,
            samples = listOf(snap),
            sourceMode = GraphSourceMode.AUTO,
            sessionStats = stats
        )
        assertTrue(rsrpBinding.isNr)
        assertEquals(-88.0, rsrpBinding.currentValue!!, 0.01)

        val rsrqBinding = SignalGraphSelector.resolveRsrqBinding(
            snapshot = snap,
            samples = listOf(snap),
            sourceMode = GraphSourceMode.AUTO,
            sessionStats = stats
        )
        assertTrue(rsrqBinding.isNr)
        assertNull(rsrqBinding.currentValue)
        assertNull(rsrqBinding.stats)
    }

    @Test
    fun monitorOnlyUpdatesLiveHistoryWithoutTouchingSavedHistory() {
        val initial = LteMonitorUiState(hasPermissions = true)

        // 起動直後のプレビュー1件は liveHistory に反映され、保存用 history は空のまま
        val preview = LteSignalStateReducer.appendSnapshot(
            state = initial,
            snap = nsaSnapshotWithAnchorRsrq(timestamp = 1000L),
            isLocationEnabled = true,
            recordToSavedLog = false,
            updateLiveGraph = true,
            updateSessionStats = false
        )
        assertEquals(1, preview.liveHistory.size)
        assertEquals(0, preview.history.size)
        assertEquals(0, preview.stats.sampleCount)

        // モニタリングのみモード開始でライブ波形がリアルタイム更新されるが CSV 用 history は増えない
        var monitoring = LteSignalStateReducer.startMonitoring(preview, MonitoringRecordMode.MONITOR_ONLY)
        assertEquals(0, monitoring.liveHistory.size)

        monitoring = LteSignalStateReducer.appendSnapshot(
            state = monitoring,
            snap = nsaSnapshotWithAnchorRsrq(timestamp = 2000L, ssRsrp = -81.0),
            isLocationEnabled = true,
            recordToSavedLog = false,
            updateLiveGraph = true,
            updateSessionStats = true
        )
        monitoring = LteSignalStateReducer.appendSnapshot(
            state = monitoring,
            snap = nsaSnapshotWithAnchorRsrq(timestamp = 3000L, ssRsrp = -83.0),
            isLocationEnabled = true,
            recordToSavedLog = false,
            updateLiveGraph = true,
            updateSessionStats = true
        )

        assertEquals(2, monitoring.liveHistory.size)
        assertEquals(2, monitoring.liveStats.sampleCount)
        assertEquals(2, monitoring.stats.sampleCount)
        assertEquals(0, monitoring.history.size)
        assertEquals(0, monitoring.switchEvents.size)
    }

    @Test
    fun saveLogModeReplacesUnloggedPreviewAndRecordsBothLiveAndSaved() {
        val preview = LteSignalStateReducer.appendSnapshot(
            state = LteMonitorUiState(hasPermissions = true),
            snap = nsaSnapshotWithAnchorRsrq(timestamp = 1000L),
            isLocationEnabled = true,
            recordToSavedLog = false,
            updateLiveGraph = true,
            updateSessionStats = false
        )

        var state = LteSignalStateReducer.startMonitoring(preview, MonitoringRecordMode.SAVE_LOG)
        assertEquals(0, state.liveHistory.size)

        state = LteSignalStateReducer.appendSnapshot(
            state = state,
            snap = nsaSnapshotWithAnchorRsrq(timestamp = 2000L),
            isLocationEnabled = true,
            recordToSavedLog = true,
            updateLiveGraph = true,
            updateSessionStats = true
        )
        assertEquals(1, state.liveHistory.size)
        assertEquals(1, state.history.size)
        assertEquals(1, state.stats.sampleCount)

        // 停止後に SAVE_LOG 再開したときは既存ログを引き継ぐ
        val paused = state.copy(isMonitoring = false)
        val resumed = LteSignalStateReducer.startMonitoring(paused, MonitoringRecordMode.SAVE_LOG)
        assertEquals(1, resumed.liveHistory.size)
        assertEquals(1, resumed.history.size)
    }
}
