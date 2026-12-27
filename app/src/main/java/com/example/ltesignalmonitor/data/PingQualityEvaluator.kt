package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.PingSessionStats
import com.example.ltesignalmonitor.model.PingUsabilityAssessment
import com.example.ltesignalmonitor.model.PingUsabilityGrade

/**
 * Ping の RTT・ジッター・パケットロスから用途別（ゲーム / 通話 / 動画）の快適度を評価する。
 */
object PingQualityEvaluator {

    fun evaluate(stats: PingSessionStats): PingUsabilityAssessment {
        if (stats.sentCount == 0) return PingUsabilityAssessment()

        val loss = stats.packetLossPercent
        val avg = stats.avgRttMs
        val jitter = stats.avgJitterMs ?: 0.0

        if (avg == null) {
            return PingUsabilityAssessment(
                overall = PingUsabilityGrade.UNUSABLE,
                gaming = PingUsabilityGrade.UNUSABLE,
                voip = PingUsabilityGrade.UNUSABLE,
                streaming = PingUsabilityGrade.UNUSABLE
            )
        }

        val gaming = evaluateGaming(avg, jitter, loss)
        val voip = evaluateVoip(avg, jitter, loss)
        val streaming = evaluateStreaming(avg, loss)
        val overall = evaluateOverall(avg, jitter, loss)

        return PingUsabilityAssessment(
            overall = overall,
            gaming = gaming,
            voip = voip,
            streaming = streaming
        )
    }

    private fun evaluateGaming(avgMs: Double, jitterMs: Double, lossPct: Double): PingUsabilityGrade =
        when {
            lossPct >= 5.0 || avgMs >= 180.0 -> PingUsabilityGrade.UNUSABLE
            lossPct >= 2.0 || avgMs >= 110.0 || jitterMs >= 30.0 -> PingUsabilityGrade.POOR
            lossPct >= 0.5 || avgMs >= 65.0 || jitterMs >= 15.0 -> PingUsabilityGrade.FAIR
            avgMs >= 35.0 || jitterMs >= 8.0 -> PingUsabilityGrade.GOOD
            else -> PingUsabilityGrade.EXCELLENT
        }

    private fun evaluateVoip(avgMs: Double, jitterMs: Double, lossPct: Double): PingUsabilityGrade =
        when {
            lossPct >= 8.0 || avgMs >= 300.0 -> PingUsabilityGrade.UNUSABLE
            lossPct >= 3.0 || avgMs >= 180.0 || jitterMs >= 40.0 -> PingUsabilityGrade.POOR
            lossPct >= 1.0 || avgMs >= 100.0 || jitterMs >= 20.0 -> PingUsabilityGrade.FAIR
            avgMs >= 50.0 || jitterMs >= 10.0 -> PingUsabilityGrade.GOOD
            else -> PingUsabilityGrade.EXCELLENT
        }

    private fun evaluateStreaming(avgMs: Double, lossPct: Double): PingUsabilityGrade =
        when {
            lossPct >= 15.0 || avgMs >= 600.0 -> PingUsabilityGrade.UNUSABLE
            lossPct >= 5.0 || avgMs >= 300.0 -> PingUsabilityGrade.POOR
            lossPct >= 2.0 || avgMs >= 150.0 -> PingUsabilityGrade.FAIR
            avgMs >= 70.0 -> PingUsabilityGrade.GOOD
            else -> PingUsabilityGrade.EXCELLENT
        }

    private fun evaluateOverall(avgMs: Double, jitterMs: Double, lossPct: Double): PingUsabilityGrade =
        when {
            lossPct >= 10.0 || avgMs >= 300.0 -> PingUsabilityGrade.UNUSABLE
            lossPct >= 3.0 || avgMs >= 150.0 || jitterMs >= 35.0 -> PingUsabilityGrade.POOR
            lossPct >= 1.0 || avgMs >= 80.0 || jitterMs >= 15.0 -> PingUsabilityGrade.FAIR
            avgMs >= 40.0 || jitterMs >= 8.0 -> PingUsabilityGrade.GOOD
            else -> PingUsabilityGrade.EXCELLENT
        }
}
