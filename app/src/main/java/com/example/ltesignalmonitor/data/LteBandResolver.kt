package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.BandLockStatus
import com.example.ltesignalmonitor.model.LteBandInfo
import com.example.ltesignalmonitor.model.LteBandOption
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import kotlin.math.round

/**
 * 3GPP TS 36.101 Table 5.7.3-1 に基づき、EARFCN (下り) または Band 番号から
 * LTE バンド・複信方式・下り中心周波数 (MHz) を解決するユーティリティ。
 */
object LteBandResolver {

    private data class BandSpec(
        val band: Int,
        val duplexMode: String,
        val frequencyLabel: String,
        val fDlLowMhz: Double,
        val nOffsDl: Int,
        val earfcnRange: IntRange
    )

    private val bandSpecs = listOf(
        BandSpec(1, "FDD", "2100 MHz", 2110.0, 0, 0..599),
        BandSpec(2, "FDD", "1900 MHz", 1930.0, 600, 600..1199),
        BandSpec(3, "FDD", "1800 MHz", 1805.0, 1200, 1200..1949),
        BandSpec(4, "FDD", "1700/2100 MHz", 2110.0, 1950, 1950..2399),
        BandSpec(5, "FDD", "850 MHz", 869.0, 2400, 2400..2649),
        BandSpec(7, "FDD", "2600 MHz", 2620.0, 2750, 2750..3449),
        BandSpec(8, "FDD", "900 MHz", 925.0, 3450, 3450..3799),
        BandSpec(11, "FDD", "1500 MHz", 1475.9, 4750, 4750..4949),
        BandSpec(12, "FDD", "700 MHz", 729.0, 5010, 5010..5179),
        BandSpec(13, "FDD", "700 MHz", 746.0, 5180, 5180..5279),
        BandSpec(18, "FDD", "800 MHz", 860.0, 5850, 5850..5999),
        BandSpec(19, "FDD", "800 MHz", 875.0, 6000, 6000..6149),
        BandSpec(20, "FDD", "800 MHz", 791.0, 6150, 6150..6449),
        BandSpec(21, "FDD", "1500 MHz", 1495.9, 6450, 6450..6599),
        BandSpec(26, "FDD", "850 MHz", 859.0, 8690, 8690..9039),
        BandSpec(28, "FDD", "700 MHz", 758.0, 9210, 9210..9659),
        BandSpec(38, "TDD", "2600 MHz", 2570.0, 37750, 37750..38249),
        BandSpec(40, "TDD", "2300 MHz", 2300.0, 38650, 38650..39649),
        BandSpec(41, "TDD", "2500 MHz", 2496.0, 39650, 39650..41589),
        BandSpec(42, "TDD", "3500 MHz", 3400.0, 41590, 41590..43589),
        BandSpec(66, "FDD", "1700/2100 MHz", 2110.0, 66436, 66436..67335),
        BandSpec(71, "FDD", "600 MHz", 617.0, 68586, 68586..68935)
    )

    /**
     * 国内主要キャリアで利用される LTE バンド一覧（Galaxy バンド固定選択用）
     */
    val japanBandOptions: List<LteBandOption> = listOf(
        LteBandOption(1, "FDD", "2100 MHz", "docomo / au / SoftBank", "0–599"),
        LteBandOption(3, "FDD", "1800 MHz", "docomo / au / SoftBank / 楽天", "1200–1949"),
        LteBandOption(8, "FDD", "900 MHz", "SoftBank", "3450–3799"),
        LteBandOption(11, "FDD", "1500 MHz", "au / SoftBank", "4750–4949"),
        LteBandOption(18, "FDD", "800 MHz", "au / 楽天ローミング", "5850–5999"),
        LteBandOption(19, "FDD", "800 MHz", "docomo", "6000–6149"),
        LteBandOption(21, "FDD", "1500 MHz", "docomo", "6450–6599"),
        LteBandOption(26, "FDD", "850 MHz", "au", "8690–9039"),
        LteBandOption(28, "FDD", "700 MHz", "4キャリア共通", "9210–9659"),
        LteBandOption(41, "TDD", "2500 MHz", "au / SoftBank", "39650–41589"),
        LteBandOption(42, "TDD", "3500 MHz", "docomo / au / SoftBank", "41590–43589")
    )

    fun evaluateLockStatus(
        snapshot: LteSignalSnapshot?,
        targetBand: Int?,
        targetEarfcn: Int?,
        targetIsNr: Boolean = false
    ): BandLockStatus {
        if (targetBand == null && targetEarfcn == null) return BandLockStatus.NONE
        if (snapshot == null || !snapshot.isAnySignalDetected) return BandLockStatus.NO_LTE

        val bandMatches = if (targetBand == null) {
            true
        } else if (targetIsNr) {
            snapshot.nrData?.bandInfo?.band == targetBand
        } else {
            snapshot.bandInfo?.band == targetBand
        }

        val arfcnMatches = if (targetEarfcn == null) {
            true
        } else if (targetIsNr) {
            snapshot.nrData?.nrarfcn == targetEarfcn
        } else {
            snapshot.earfcn == targetEarfcn || snapshot.nrData?.nrarfcn == targetEarfcn
        }

        return if (bandMatches && arfcnMatches) {
            BandLockStatus.LOCKED
        } else {
            BandLockStatus.MISMATCH
        }
    }

    fun resolve(earfcn: Int?, reportedBands: IntArray? = null): LteBandInfo? {
        if (earfcn != null && earfcn >= 0) {
            val spec = bandSpecs.firstOrNull { earfcn in it.earfcnRange }
            if (spec != null) {
                val freq = round((spec.fDlLowMhz + 0.1 * (earfcn - spec.nOffsDl)) * 10.0) / 10.0
                return LteBandInfo(
                    band = spec.band,
                    duplexMode = spec.duplexMode,
                    frequencyLabel = spec.frequencyLabel,
                    downlinkMhz = freq
                )
            }
        }

        val reportedBand = reportedBands?.firstOrNull { it > 0 } ?: return null
        val spec = bandSpecs.firstOrNull { it.band == reportedBand }
        return if (spec != null) {
            LteBandInfo(
                band = spec.band,
                duplexMode = spec.duplexMode,
                frequencyLabel = spec.frequencyLabel,
                downlinkMhz = null
            )
        } else {
            LteBandInfo(
                band = reportedBand,
                duplexMode = "LTE",
                frequencyLabel = "不明",
                downlinkMhz = null
            )
        }
    }
}
