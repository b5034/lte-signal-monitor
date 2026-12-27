package com.example.ltesignalmonitor

import com.example.ltesignalmonitor.data.LteBandResolver
import com.example.ltesignalmonitor.model.BandLockStatus
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LteBandResolverTest {

    @Test
    fun resolvesJapaneseMajorBandsFromEarfcn() {
        // Band 1 (2100 MHz): EARFCN 100 -> 2110.0 + 10.0 = 2120.0 MHz
        val band1 = LteBandResolver.resolve(100)
        assertNotNull(band1)
        assertEquals(1, band1!!.band)
        assertEquals("FDD", band1.duplexMode)
        assertEquals(2120.0, band1.downlinkMhz!!, 0.01)

        // Band 3 (1800 MHz): EARFCN 1500 -> 1805.0 + 30.0 = 1835.0 MHz
        val band3 = LteBandResolver.resolve(1500)
        assertNotNull(band3)
        assertEquals(3, band3!!.band)
        assertEquals(1835.0, band3.downlinkMhz!!, 0.01)

        // Band 19 (800 MHz, docomo): EARFCN 6100 -> 875.0 + 10.0 = 885.0 MHz
        val band19 = LteBandResolver.resolve(6100)
        assertNotNull(band19)
        assertEquals(19, band19!!.band)
        assertEquals(885.0, band19.downlinkMhz!!, 0.01)

        // Band 42 (3500 MHz, TDD): EARFCN 42590 -> 3400.0 + 100.0 = 3500.0 MHz
        val band42 = LteBandResolver.resolve(42590)
        assertNotNull(band42)
        assertEquals(42, band42!!.band)
        assertEquals("TDD", band42.duplexMode)
        assertEquals(3500.0, band42.downlinkMhz!!, 0.01)
    }

    @Test
    fun fallsBackToReportedBandsWhenEarfcnUnavailable() {
        val info = LteBandResolver.resolve(earfcn = null, reportedBands = intArrayOf(18))
        assertNotNull(info)
        assertEquals(18, info!!.band)
        assertEquals("800 MHz", info.frequencyLabel)
        assertNull(info.downlinkMhz)
    }

    @Test
    fun returnsNullWhenNothingAvailable() {
        assertNull(LteBandResolver.resolve(earfcn = null, reportedBands = null))
    }

    @Test
    fun omitsMhzUnitWhenFrequencyIsUnknown() {
        val unknownBandSnap = LteSignalSnapshot(
            timestampMillis = 1000L,
            isLteDetected = true,
            networkTypeLabel = "4G LTE",
            carrierName = "test",
            earfcn = null,
            bandInfo = LteBandResolver.resolve(earfcn = null, reportedBands = intArrayOf(999))
        )
        assertEquals("不明", unknownBandSnap.frequencyDisplayValue)
        assertEquals("", unknownBandSnap.frequencyUnit)
    }

    @Test
    fun evaluatesBandAndEarfcnLockStatus() {
        val snapB19 = LteSignalSnapshot(
            timestampMillis = 1000L,
            isLteDetected = true,
            networkTypeLabel = "4G LTE",
            carrierName = "docomo",
            earfcn = 6100,
            bandInfo = LteBandResolver.resolve(6100)
        )

        assertEquals(
            BandLockStatus.NONE,
            LteBandResolver.evaluateLockStatus(snapB19, targetBand = null, targetEarfcn = null)
        )
        assertEquals(
            BandLockStatus.LOCKED,
            LteBandResolver.evaluateLockStatus(snapB19, targetBand = 19, targetEarfcn = null)
        )
        assertEquals(
            BandLockStatus.LOCKED,
            LteBandResolver.evaluateLockStatus(snapB19, targetBand = 19, targetEarfcn = 6100)
        )
        assertEquals(
            BandLockStatus.MISMATCH,
            LteBandResolver.evaluateLockStatus(snapB19, targetBand = 1, targetEarfcn = null)
        )
        assertEquals(
            BandLockStatus.MISMATCH,
            LteBandResolver.evaluateLockStatus(snapB19, targetBand = 19, targetEarfcn = 6050)
        )
        assertEquals(
            BandLockStatus.NO_LTE,
            LteBandResolver.evaluateLockStatus(
                snapB19.copy(isLteDetected = false),
                targetBand = 19,
                targetEarfcn = null
            )
        )
    }
}
