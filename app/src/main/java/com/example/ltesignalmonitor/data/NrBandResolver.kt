package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.LteBandInfo
import com.example.ltesignalmonitor.model.LteBandOption
import kotlin.math.round

/**
 * 3GPP TS 38.104 に基づき、5G NR-ARFCN または Band 番号から
 * 5G NR バンド・複信方式・下り中心周波数 (MHz) を解決するユーティリティ。
 */
object NrBandResolver {

    private data class NrBandSpec(
        val band: Int,
        val duplexMode: String,
        val frequencyLabel: String,
        val arfcnRange: IntRange
    )

    // 国内主要 5G NR バンド（Sub6 / mmWave / 転用バンド）および主要グローバルバンド
    private val bandSpecs = listOf(
        NrBandSpec(78, "TDD", "3500 MHz", 620000..653333),
        NrBandSpec(77, "TDD", "3700 MHz", 620000..680000),
        NrBandSpec(79, "TDD", "4500 MHz", 693334..733333),
        NrBandSpec(257, "TDD", "28 GHz", 2054166..2104165),
        NrBandSpec(258, "TDD", "26 GHz", 2016667..2070832),
        NrBandSpec(260, "TDD", "39 GHz", 2229166..2279165),
        NrBandSpec(261, "TDD", "28 GHz", 2070833..2084999),
        NrBandSpec(1, "FDD", "2100 MHz", 422000..434000),
        NrBandSpec(3, "FDD", "1800 MHz", 361000..376000),
        NrBandSpec(5, "FDD", "850 MHz", 173800..178800),
        NrBandSpec(7, "FDD", "2600 MHz", 524000..538000),
        NrBandSpec(8, "FDD", "900 MHz", 185000..192000),
        NrBandSpec(18, "FDD", "800 MHz", 172000..175000),
        NrBandSpec(20, "FDD", "800 MHz", 158200..164200),
        NrBandSpec(28, "FDD", "700 MHz", 151600..160600),
        NrBandSpec(38, "TDD", "2600 MHz", 514000..524000),
        NrBandSpec(40, "TDD", "2300 MHz", 460000..480000),
        NrBandSpec(41, "TDD", "2500 MHz", 499200..537999),
        NrBandSpec(66, "FDD", "2100 MHz", 422000..440000),
        NrBandSpec(71, "FDD", "600 MHz", 123400..130400)
    )

    /**
     * 国内主要キャリアで利用される 5G NR バンド一覧
     */
    val japanNrBandOptions: List<LteBandOption> = listOf(
        LteBandOption(78, "TDD", "3500 MHz", "docomo / au / SoftBank", "620000–653333", isNr = true),
        LteBandOption(77, "TDD", "3700 MHz", "au / SoftBank / 楽天", "620000–680000", isNr = true),
        LteBandOption(79, "TDD", "4500 MHz", "docomo", "693334–733333", isNr = true),
        LteBandOption(257, "TDD", "28 GHz", "4キャリア共通 (ミリ波)", "2054166–2104165", isNr = true),
        LteBandOption(1, "FDD", "2100 MHz", "転用5G (3キャリア)", "422000–434000", isNr = true),
        LteBandOption(3, "FDD", "1800 MHz", "転用5G (au / SoftBank)", "361000–376000", isNr = true),
        LteBandOption(28, "FDD", "700 MHz", "転用5G (au / SoftBank)", "151600–160600", isNr = true),
        LteBandOption(40, "TDD", "2300 MHz", "au", "460000–480000", isNr = true)
    )

    /**
     * 3GPP TS 38.104 Table 5.4.2.1-1 に基づき NR-ARFCN から下り周波数 (MHz) を算出する。
     */
    fun arfcnToFrequencyMhz(nrarfcn: Int): Double? {
        val mhz = when (nrarfcn) {
            in 0..599999 -> 0.005 * nrarfcn
            in 600000..2016666 -> 3000.0 + 0.015 * (nrarfcn - 600000)
            in 2016667..3279165 -> 24250.08 + 0.06 * (nrarfcn - 2016667)
            else -> return null
        }
        return round(mhz * 10.0) / 10.0
    }

    fun resolve(nrarfcn: Int?, reportedBands: IntArray? = null): LteBandInfo? {
        val freqMhz = nrarfcn?.takeIf { it >= 0 }?.let { arfcnToFrequencyMhz(it) }
        val reportedBand = reportedBands?.firstOrNull { it > 0 }

        // Android 11+ で報告されたバンド番号があれば優先（n77 / n78 の重複帯域を正確に識別）
        if (reportedBand != null) {
            val spec = bandSpecs.firstOrNull { it.band == reportedBand }
            return if (spec != null) {
                val validFreqForBand = if (nrarfcn != null && nrarfcn in spec.arfcnRange) freqMhz else null
                LteBandInfo(
                    band = spec.band,
                    duplexMode = spec.duplexMode,
                    frequencyLabel = spec.frequencyLabel,
                    downlinkMhz = validFreqForBand,
                    isNr = true
                )
            } else {
                LteBandInfo(
                    band = reportedBand,
                    duplexMode = "NR",
                    frequencyLabel = freqMhz?.let { "${it.toInt()} MHz" } ?: "不明",
                    downlinkMhz = freqMhz,
                    isNr = true
                )
            }
        }

        if (nrarfcn != null && nrarfcn >= 0) {
            val spec = bandSpecs.firstOrNull { nrarfcn in it.arfcnRange }
            if (spec != null) {
                return LteBandInfo(
                    band = spec.band,
                    duplexMode = spec.duplexMode,
                    frequencyLabel = spec.frequencyLabel,
                    downlinkMhz = freqMhz,
                    isNr = true
                )
            }
            if (freqMhz != null) {
                return LteBandInfo(
                    band = 0,
                    duplexMode = "NR",
                    frequencyLabel = "${freqMhz.toInt()} MHz",
                    downlinkMhz = freqMhz,
                    isNr = true
                )
            }
        }

        return null
    }
}
