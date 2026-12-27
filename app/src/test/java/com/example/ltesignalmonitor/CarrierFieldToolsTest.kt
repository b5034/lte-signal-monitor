package com.example.ltesignalmonitor

import com.example.ltesignalmonitor.data.LogFileRepository
import com.example.ltesignalmonitor.data.LteBandResolver
import com.example.ltesignalmonitor.data.NrBandResolver
import com.example.ltesignalmonitor.data.PlmnResolver
import com.example.ltesignalmonitor.data.SignalLogFormatter
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.NrSignalData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierFieldToolsTest {

    @Test
    fun resolvesJapanesePlmnsAndTimingAdvanceDistance() {
        assertEquals("440-10", PlmnResolver.formatPlmn("440", "10"))
        assertEquals("440-50", PlmnResolver.formatFromNumericOperator("44050"))
        assertEquals("NTTドコモ", PlmnResolver.resolveCarrierHint("440-10"))
        assertEquals("KDDI / au", PlmnResolver.resolveCarrierHint("440-50"))
        assertEquals("ソフトバンク", PlmnResolver.resolveCarrierHint("440-20"))
        assertEquals("楽天モバイル", PlmnResolver.resolveCarrierHint("440-11"))
        assertNull(PlmnResolver.resolveCarrierHint("999-99"))

        assertEquals("約 781 m", PlmnResolver.formatTaApproxDistance(10))
        assertEquals("約 1.56 km", PlmnResolver.formatTaApproxDistance(20))
    }

    @Test
    fun decomposesLteCellIdentityAndBandwidth() {
        val ci = (123456 shl 8) or 12
        val snap = LteSignalSnapshot(
            timestampMillis = 1000L,
            isLteDetected = true,
            networkTypeLabel = "4G LTE",
            carrierName = "docomo",
            lteCi = ci,
            lteBandwidthKhz = 20000
        )

        assertEquals(123456, snap.lteEnbId)
        assertEquals(12, snap.lteLcid)
        assertEquals("123456-12", snap.lteEnbLcidLabel)
        assertEquals("20 MHz", snap.lteBandwidthLabel)
    }

    @Test
    fun detectsModeBandAndPciSwitchEvents() {
        val prev = LteSignalSnapshot(
            timestampMillis = 1000L,
            isLteDetected = true,
            connectionMode = CellularConnectionMode.LTE_4G,
            networkTypeLabel = "4G LTE",
            carrierName = "docomo",
            earfcn = 6100,
            bandInfo = LteBandResolver.resolve(6100), // B19
            ltePci = 120,
            rsrpDbm = -88.0
        )

        val next = prev.copy(
            timestampMillis = 3000L,
            isNrDetected = true,
            connectionMode = CellularConnectionMode.NR_NSA,
            networkTypeLabel = "5G NSA",
            earfcn = 100,
            bandInfo = LteBandResolver.resolve(100), // B1
            ltePci = 240,
            rsrpDbm = -84.0,
            nrData = NrSignalData(
                nrarfcn = 700000,
                bandInfo = NrBandResolver.resolve(700000), // n79
                pci = 55,
                ssRsrpDbm = -82.0
            )
        )

        val events = SignalLogFormatter.detectSwitchEvents(prev, next)
        assertEquals(2, events.size)
        assertEquals("通信方式切替", events[0].eventType)
        assertEquals("4G → 5G NSA", events[0].detail)
        assertEquals("4G バンド切替", events[1].eventType)
        assertEquals("B19 → B1", events[1].detail)

        val pciOnlySwitch = next.copy(
            timestampMillis = 5000L,
            ltePci = 241,
            nrData = next.nrData!!.copy(pci = 56)
        )
        val pciEvents = SignalLogFormatter.detectSwitchEvents(next, pciOnlySwitch)
        assertEquals(2, pciEvents.size)
        assertEquals("4G セル切替", pciEvents[0].eventType)
        assertTrue(pciEvents[0].detail.contains("PCI 240 → 241"))
        assertEquals("5G セル切替", pciEvents[1].eventType)
        assertTrue(pciEvents[1].detail.contains("PCI 55 → 56"))
    }

    @Test
    fun formatsSignalCsvWithLteAndNrFields() {
        val snap = LteSignalSnapshot(
            timestampMillis = 1700000000000L,
            isLteDetected = true,
            isNrDetected = true,
            connectionMode = CellularConnectionMode.NR_NSA,
            networkTypeLabel = "5G NSA",
            carrierName = "docomo",
            plmn = "440-10",
            carrierHint = "NTTドコモ",
            earfcn = 100,
            bandInfo = LteBandResolver.resolve(100),
            ltePci = 101,
            lteTac = 1234,
            lteCi = (500 shl 8) or 3,
            lteBandwidthKhz = 20000,
            lteTimingAdvance = 5,
            rsrpDbm = -85.0,
            rsrqDb = -10.5,
            sinrDb = 18,
            nrData = NrSignalData(
                nrarfcn = 646666,
                bandInfo = NrBandResolver.resolve(646666),
                pci = 333,
                tac = 5678,
                nci = 999999L,
                ssRsrpDbm = -79.0,
                ssRsrqDb = -9.0,
                ssSinrDb = 22
            )
        )

        val csv = SignalLogFormatter.formatCsv(listOf(snap))
        val lines = csv.lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("timestamp,mode,plmn,carrier,lte_band"))
        assertTrue(lines[1].contains("5G NSA,440-10,NTTドコモ,B1,100,101,1234"))
        assertTrue(lines[1].contains(",500,3,20.0,5,-85.0,-10.5,18,n78,646666,333,5678,999999,-79.0,-9.0,22"))
    }

    @Test
    fun buildsTimestampedCsvLogFilenames() {
        val signalName = LogFileRepository.buildLogFileName(LogFileRepository.SIGNAL_PREFIX, 1700000000000L)
        val pingName = LogFileRepository.buildLogFileName(LogFileRepository.PING_PREFIX, 1700000000000L)
        assertTrue(signalName.startsWith("signal_") && signalName.endsWith(".csv"))
        assertTrue(pingName.startsWith("ping_") && pingName.endsWith(".csv"))
    }

    @Test
    fun escapesCommasQuotesAndFormulasInSignalCsv() {
        val snap = LteSignalSnapshot(
            timestampMillis = 1700000000000L,
            isLteDetected = true,
            networkTypeLabel = "4G LTE",
            carrierName = "Carrier, \"Inc\"",
            rsrpDbm = -85.0
        )
        val csv = SignalLogFormatter.formatCsv(listOf(snap))
        assertTrue(csv.contains("\"Carrier, \"\"Inc\"\"\""))
        // 数値カラム (-85.0) は数式扱いせず数値のまま保持されること
        assertTrue(csv.contains(",-85.0,"))

        val injectedCarrier = snap.copy(carrierName = "=1+1")
        val safeCsv = SignalLogFormatter.formatCsv(listOf(injectedCarrier))
        assertTrue(safeCsv.contains(",'=1+1,"))
    }
}
