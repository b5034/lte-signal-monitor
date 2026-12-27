package com.example.ltesignalmonitor.model

/**
 * Ping テスト方式（Pingmon 準拠: ICMP / TCP / HTTP）
 */
enum class PingProtocol(val label: String, val description: String) {
    ICMP("ICMP", "標準 ping (ICMP Echo)"),
    TCP("TCP", "TCP ポート接続応答"),
    HTTP("HTTP", "HTTP(S) 応答時間")
}

/**
 * 1回分の Ping 測定サンプル
 */
data class PingSample(
    val id: Long = 0L,
    val sequence: Int,
    val timestampMillis: Long,
    val target: String,
    val protocol: PingProtocol,
    val success: Boolean,
    val rttMs: Double? = null,
    val ttl: Int? = null,
    val httpStatusCode: Int? = null,
    val errorMessage: String? = null
)

/**
 * Ping セッション統計（現在・最小・平均・最大・ジッター・パケットロス）
 */
data class PingSessionStats(
    val sentCount: Int = 0,
    val receivedCount: Int = 0,
    val lastRttMs: Double? = null,
    val minRttMs: Double? = null,
    val maxRttMs: Double? = null,
    val rttSumMs: Double = 0.0,
    val jitterSumMs: Double = 0.0,
    val jitterCount: Int = 0,
    val previousSuccessRttMs: Double? = null
) {
    val lostCount: Int
        get() = (sentCount - receivedCount).coerceAtLeast(0)

    val packetLossPercent: Double
        get() = if (sentCount > 0) (lostCount.toDouble() / sentCount.toDouble()) * 100.0 else 0.0

    val avgRttMs: Double?
        get() = if (receivedCount > 0) rttSumMs / receivedCount else null

    val avgJitterMs: Double?
        get() = if (jitterCount > 0) jitterSumMs / jitterCount else null

    fun record(sample: PingSample): PingSessionStats {
        if (!sample.success || sample.rttMs == null) {
            return copy(sentCount = sentCount + 1)
        }
        val rtt = sample.rttMs
        val delta = previousSuccessRttMs?.let { kotlin.math.abs(rtt - it) }
        return copy(
            sentCount = sentCount + 1,
            receivedCount = receivedCount + 1,
            lastRttMs = rtt,
            minRttMs = minRttMs?.let { minOf(it, rtt) } ?: rtt,
            maxRttMs = maxRttMs?.let { maxOf(it, rtt) } ?: rtt,
            rttSumMs = rttSumMs + rtt,
            jitterSumMs = jitterSumMs + (delta ?: 0.0),
            jitterCount = jitterCount + if (delta != null) 1 else 0,
            previousSuccessRttMs = rtt
        )
    }
}

/**
 * 用途別快適度ランク（Pingmon のゲーム / 通話 / 動画品質判定を参考）
 */
enum class PingUsabilityGrade(val label: String) {
    EXCELLENT("快適"),
    GOOD("良好"),
    FAIR("普通"),
    POOR("不安定"),
    UNUSABLE("不可"),
    UNKNOWN("計測待機")
}

data class PingUsabilityAssessment(
    val overall: PingUsabilityGrade = PingUsabilityGrade.UNKNOWN,
    val gaming: PingUsabilityGrade = PingUsabilityGrade.UNKNOWN,
    val voip: PingUsabilityGrade = PingUsabilityGrade.UNKNOWN,
    val streaming: PingUsabilityGrade = PingUsabilityGrade.UNKNOWN
)
