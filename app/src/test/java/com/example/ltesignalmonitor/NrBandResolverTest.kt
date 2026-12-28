package com.example.ltesignalmonitor

import android.telephony.TelephonyManager
import com.example.ltesignalmonitor.data.GalaxyBandLockHelper
import com.example.ltesignalmonitor.data.LteBandResolver
import com.example.ltesignalmonitor.data.LteSignalRepository
import com.example.ltesignalmonitor.data.NrBandResolver
import com.example.ltesignalmonitor.model.BandLockStatus
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.NrSignalData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NrBandResolverTest {

    @Test
    fun resolvesJapanese5gNrBandsAndFrequencies() {
        // n78 (3.7 GHz): NR-ARFCN 646666 -> 3000 + 0.015 * 46666 = 3700.0 MHz
        val n78 = NrBandResolver.resolve(646666)
        assertNotNull(n78)
        assertEquals(78, n78!!.band)
        assertTrue(n78.isNr)
        assertEquals("TDD", n78.duplexMode)
        assertEquals(3700.0, n78.downlinkMhz!!, 0.1)

        // n77 disambiguated via reportedBands on overlapping range
        val n77 = NrBandResolver.resolve(646666, reportedBands = intArrayOf(77))
        assertNotNull(n77)
        assertEquals(77, n77!!.band)
        assertEquals(3700.0, n77.downlinkMhz!!, 0.1)

        // n79 (4.5 GHz docomo): NR-ARFCN 700000 -> 3000 + 0.015 * 100000 = 4500.0 MHz
        val n79 = NrBandResolver.resolve(700000)
        assertNotNull(n79)
        assertEquals(79, n79!!.band)
        assertEquals(4500.0, n79.downlinkMhz!!, 0.1)

        // n257 (28 GHz mmWave): NR-ARFCN 2079166 -> 24250.08 + 0.06 * 62499 = 28000.0 MHz
        val n257 = NrBandResolver.resolve(2079166)
        assertNotNull(n257)
        assertEquals(257, n257!!.band)
        assertEquals(28000.0, n257.downlinkMhz!!, 0.2)

        // n28 (700 MHz FDD): NR-ARFCN 154600 -> 0.005 * 154600 = 773.0 MHz
        val n28 = NrBandResolver.resolve(154600)
        assertNotNull(n28)
        assertEquals(28, n28!!.band)
        assertEquals("FDD", n28.duplexMode)
        assertEquals(773.0, n28.downlinkMhz!!, 0.1)

        // 報告バンドに対して帯域外のダミー NR-ARFCN が来た場合は不正確な計算値を出さず帯域表記にフォールバック
        val dummyN41 = NrBandResolver.resolve(9000, reportedBands = intArrayOf(41))
        assertNotNull(dummyN41)
        assertEquals(41, dummyN41!!.band)
        assertEquals("2500 MHz", dummyN41.frequencyLabel)
        assertEquals(null, dummyN41.downlinkMhz)
    }

    @Test
    fun distinguishes4gLte5gNsaAnd5gSa() {
        // 5G SA: dataNetworkType = NR, no LTE anchor
        assertEquals(
            CellularConnectionMode.NR_SA,
            LteSignalRepository.determineConnectionMode(
                dataNetworkType = TelephonyManager.NETWORK_TYPE_NR,
                overrideNetworkType = LteSignalRepository.OVERRIDE_NONE,
                hasLteCell = false,
                hasNrData = true,
                isNrPrimaryRegistered = true
            )
        )

        // 5G NSA (EN-DC) via DisplayInfo override even when NR leg is temporarily idle
        assertEquals(
            CellularConnectionMode.NR_NSA,
            LteSignalRepository.determineConnectionMode(
                dataNetworkType = TelephonyManager.NETWORK_TYPE_LTE,
                overrideNetworkType = LteSignalRepository.OVERRIDE_NR_NSA,
                hasLteCell = true,
                hasNrData = false,
                isNrPrimaryRegistered = false
            )
        )

        // 5G NSA (EN-DC) via simultaneous LTE + NR cells
        assertEquals(
            CellularConnectionMode.NR_NSA,
            LteSignalRepository.determineConnectionMode(
                dataNetworkType = TelephonyManager.NETWORK_TYPE_LTE,
                overrideNetworkType = LteSignalRepository.OVERRIDE_NONE,
                hasLteCell = true,
                hasNrData = true,
                isNrPrimaryRegistered = false
            )
        )

        // 4G LTE only
        assertEquals(
            CellularConnectionMode.LTE_4G,
            LteSignalRepository.determineConnectionMode(
                dataNetworkType = TelephonyManager.NETWORK_TYPE_LTE,
                overrideNetworkType = LteSignalRepository.OVERRIDE_NONE,
                hasLteCell = true,
                hasNrData = false,
                isNrPrimaryRegistered = false
            )
        )

        // Unknown / No service
        assertEquals(
            CellularConnectionMode.OTHER,
            LteSignalRepository.determineConnectionMode(
                dataNetworkType = TelephonyManager.NETWORK_TYPE_UNKNOWN,
                overrideNetworkType = LteSignalRepository.OVERRIDE_NONE,
                hasLteCell = false,
                hasNrData = false,
                isNrPrimaryRegistered = false
            )
        )
    }

    @Test
    fun formatsOneUiVersionFromSemPlatformInt() {
        assertEquals("One UI 2.5", GalaxyBandLockHelper.formatOneUi(110500))
        assertEquals("One UI 4.1", GalaxyBandLockHelper.formatOneUi(130100))
        assertEquals("One UI 5.1", GalaxyBandLockHelper.formatOneUi(140100))
        assertEquals("One UI 6.1", GalaxyBandLockHelper.formatOneUi(150100))
        assertEquals("One UI 7.0", GalaxyBandLockHelper.formatOneUi(160000))
        assertEquals("One UI 8.0", GalaxyBandLockHelper.formatOneUi(170000))
        assertEquals(null, GalaxyBandLockHelper.formatOneUi(0))
        assertEquals(6, GalaxyBandLockHelper.oneUiMajor(150100))
        assertEquals(8, GalaxyBandLockHelper.oneUiMajor(170000))
        assertFalse(GalaxyBandLockHelper.isBandSelectBlocked(140100))
        assertTrue(GalaxyBandLockHelper.isBandSelectBlocked(150000))
        assertTrue(GalaxyBandLockHelper.isBandSelectBlocked(160000))
        assertTrue(GalaxyBandLockHelper.isBandSelectBlocked(170000))
        assertFalse(GalaxyBandLockHelper.isBandSelectBlocked(null))
    }

    @Test
    fun evaluatesNrTargetBandLockStatus() {
        val snap5gNsa = LteSignalSnapshot(
            timestampMillis = 1000L,
            isLteDetected = true,
            isNrDetected = true,
            connectionMode = CellularConnectionMode.NR_NSA,
            networkTypeLabel = "5G NSA",
            carrierName = "docomo",
            earfcn = 100,
            bandInfo = LteBandResolver.resolve(100),
            nrData = NrSignalData(
                nrarfcn = 700000,
                bandInfo = NrBandResolver.resolve(700000)
            )
        )

        assertEquals(
            BandLockStatus.LOCKED,
            LteBandResolver.evaluateLockStatus(snap5gNsa, targetBand = 79, targetEarfcn = null, targetIsNr = true)
        )
        assertEquals(
            BandLockStatus.MISMATCH,
            LteBandResolver.evaluateLockStatus(snap5gNsa, targetBand = 78, targetEarfcn = null, targetIsNr = true)
        )
        assertEquals(
            BandLockStatus.LOCKED,
            LteBandResolver.evaluateLockStatus(snap5gNsa, targetBand = 1, targetEarfcn = 100, targetIsNr = false)
        )
    }

    @Test
    fun normalizesAndroid13NrRsrpFull3gppRange() {
        assertEquals(-156.0, LteSignalRepository.normalizeNrRsrp(-156)!!, 0.01)
        assertEquals(-145.0, LteSignalRepository.normalizeNrRsrp(-145)!!, 0.01)
        assertEquals(-40.0, LteSignalRepository.normalizeNrRsrp(-40)!!, 0.01)
        assertEquals(-31.0, LteSignalRepository.normalizeNrRsrp(-31)!!, 0.01)
        assertEquals(null, LteSignalRepository.normalizeNrRsrp(-157))
        assertEquals(null, LteSignalRepository.normalizeNrRsrp(-30))
        assertEquals(null, LteSignalRepository.normalizeNrRsrp(Int.MAX_VALUE))
        assertEquals(null, LteSignalRepository.normalizeNrRsrp(null))
    }

    @Test
    fun selectsBestNrSignalAcrossCellInfoAndSignalStrengthFallbacks() {
        // 1. primary が ssRsrp 未報告で csiRsrp のみ持つ場合でも、fallback (SignalStrength) 側に ssRsrp があれば ssRsrp を優先する
        val preferFallbackSs = LteSignalRepository.selectNrSignalValues(
            listOf(
                LteSignalRepository.NrStrengthCandidate(ssRsrp = Int.MAX_VALUE, csiRsrp = -108),
                LteSignalRepository.NrStrengthCandidate(ssRsrp = -87, csiRsrp = Int.MAX_VALUE)
            )
        )
        assertEquals(-87.0, preferFallbackSs.rsrpDbm!!, 0.01)
        assertEquals("SS-RSRP", preferFallbackSs.rsrpSourceLabel)

        // 2. ssRsrp が全候補で未報告なら CSI-RSRP へフォールバックする
        val fallbackCsi = LteSignalRepository.selectNrSignalValues(
            listOf(
                LteSignalRepository.NrStrengthCandidate(ssRsrp = Int.MAX_VALUE, csiRsrp = -102, csiRsrq = -11, csiSinr = 14)
            )
        )
        assertEquals(-102.0, fallbackCsi.rsrpDbm!!, 0.01)
        assertEquals("CSI-RSRP", fallbackCsi.rsrpSourceLabel)
        assertEquals(-11.0, fallbackCsi.rsrqDb!!, 0.01)
        assertEquals(14, fallbackCsi.sinrDb)

        // 3. ssRsrp・csiRsrp ともに未報告なら NR dBm へフォールバックする
        val fallbackDbm = LteSignalRepository.selectNrSignalValues(
            listOf(
                LteSignalRepository.NrStrengthCandidate(ssRsrp = Int.MAX_VALUE, csiRsrp = Int.MAX_VALUE, dbm = -95)
            )
        )
        assertEquals(-95.0, fallbackDbm.rsrpDbm!!, 0.01)
        assertEquals("NR dBm", fallbackDbm.rsrpSourceLabel)
    }
}
