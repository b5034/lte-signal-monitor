package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.SignalQualityRank

/**
 * LTE 電波指標（RSRP / RSRQ / SINR）の品質評価ロジック。
 */
object SignalQualityEvaluator {

    /**
     * RSRP (dBm): 基準信号受信電力（電波の強さ）
     * -80.0以上: 非常に良好 / -90.0..-80.1: 良好 / -100.0..-90.1: 普通 / -110.0..-100.1: 弱い / -110.1以下: 非常に弱い
     */
    fun evaluateRsrp(rsrpDbm: Double?): SignalQualityRank = when {
        rsrpDbm == null -> SignalQualityRank.UNKNOWN
        rsrpDbm >= -80.0 -> SignalQualityRank.EXCELLENT
        rsrpDbm >= -90.0 -> SignalQualityRank.GOOD
        rsrpDbm >= -100.0 -> SignalQualityRank.FAIR
        rsrpDbm >= -110.0 -> SignalQualityRank.POOR
        else -> SignalQualityRank.VERY_POOR
    }

    /**
     * RSRQ (dB): 基準信号受信品質（混雑・干渉の影響）
     * -10.0以上: 非常に良好 / -15.0..-10.1: 良好 / -20.0..-15.1: 普通 / -20.1以下: 弱い
     */
    fun evaluateRsrq(rsrqDb: Double?): SignalQualityRank = when {
        rsrqDb == null -> SignalQualityRank.UNKNOWN
        rsrqDb >= -10.0 -> SignalQualityRank.EXCELLENT
        rsrqDb >= -15.0 -> SignalQualityRank.GOOD
        rsrqDb >= -20.0 -> SignalQualityRank.FAIR
        else -> SignalQualityRank.POOR
    }

    /**
     * SINR / RSSNR (dB): 信号対干渉雑音比（スループットに直結）
     * 20以上: 非常に良好 / 13..19: 良好 / 0..12: 普通 / -5..-1: 弱い / -6以下: 非常に弱い
     */
    fun evaluateSinr(sinrDb: Int?): SignalQualityRank = when {
        sinrDb == null -> SignalQualityRank.UNKNOWN
        sinrDb >= 20 -> SignalQualityRank.EXCELLENT
        sinrDb >= 13 -> SignalQualityRank.GOOD
        sinrDb >= 0 -> SignalQualityRank.FAIR
        sinrDb >= -5 -> SignalQualityRank.POOR
        else -> SignalQualityRank.VERY_POOR
    }

    /**
     * 総合品質評価。
     * RSRP・RSRQ・SINR の有効な指標を総合し、いずれかが極端に悪い場合は安全側に寄せる。
     */
    fun evaluateOverall(
        rsrpRank: SignalQualityRank,
        rsrqRank: SignalQualityRank,
        sinrRank: SignalQualityRank
    ): SignalQualityRank {
        val primary = listOf(rsrpRank, rsrqRank, sinrRank).filter { it != SignalQualityRank.UNKNOWN }
        if (primary.isEmpty()) return SignalQualityRank.UNKNOWN

        val minScore = primary.minOf { it.score }
        val avgScore = primary.map { it.score }.average()

        val effectiveScore = if (minScore == SignalQualityRank.VERY_POOR.score) {
            minOf(avgScore, 1.0)
        } else {
            avgScore
        }

        return when {
            effectiveScore >= 3.5 -> SignalQualityRank.EXCELLENT
            effectiveScore >= 2.5 -> SignalQualityRank.GOOD
            effectiveScore >= 1.5 -> SignalQualityRank.FAIR
            effectiveScore >= 0.6 -> SignalQualityRank.POOR
            else -> SignalQualityRank.VERY_POOR
        }
    }

    /**
     * ゲージ表示用の正規化値（0.0f .. 1.0f）を返す。
     */
    fun normalize(value: Double?, min: Double, max: Double): Float {
        if (value == null || max <= min) return 0f
        return ((value - min) / (max - min)).toFloat().coerceIn(0f, 1f)
    }

    fun normalize(value: Int?, min: Int, max: Int): Float {
        return normalize(value?.toDouble(), min.toDouble(), max.toDouble())
    }
}
