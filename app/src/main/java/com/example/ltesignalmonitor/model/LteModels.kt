package com.example.ltesignalmonitor.model

import java.util.Locale

/**
 * 指標ごとの品質ランク（3GPP / 一般的なRF設計基準に基づく）
 */
enum class SignalQualityRank(
    val label: String,
    val score: Int
) {
    EXCELLENT("非常に良好", 4),
    GOOD("良好", 3),
    FAIR("普通", 2),
    POOR("弱い", 1),
    VERY_POOR("非常に弱い", 0),
    UNKNOWN("不明", -1)
}

/**
 * 現在のセルラー接続モード（4G LTE / 5G NSA / 5G SA）
 */
enum class CellularConnectionMode(val label: String, val shortLabel: String) {
    NR_SA("5G SA", "5G SA"),
    NR_NSA("5G NSA (EN-DC)", "5G NSA"),
    LTE_4G("4G LTE", "4G"),
    OTHER("その他 / 未検出", "未検出")
}

/**
 * EARFCN または NR-ARFCN から解決したバンド・周波数情報（4G / 5G 共通）
 */
data class LteBandInfo(
    val band: Int,
    val duplexMode: String,
    val frequencyLabel: String,
    val downlinkMhz: Double? = null,
    val isNr: Boolean = false
) {
    val bandCode: String
        get() = if (isNr) "n$band" else "B$band"

    val bandFullName: String
        get() = if (isNr) "n$band" else "Band $band"
}

/**
 * バンド監視 UI で選択可能な国内主要 LTE / 5G NR バンド定義
 */
data class LteBandOption(
    val band: Int,
    val duplexMode: String,
    val frequencyLabel: String,
    val carriersHint: String,
    val earfcnRangeLabel: String,
    val isNr: Boolean = false
) {
    val shortCode: String
        get() = if (isNr) "n$band" else "B$band"

    val displayName: String
        get() = if (isNr) "NR n$band" else "Band $band"
}

/**
 * 目標バンド / 目標チャネルに対する固定状態の判定結果
 */
enum class BandLockStatus(val label: String) {
    NONE("固定監視オフ"),
    LOCKED("固定確認済み"),
    MISMATCH("別バンドへ切替検知"),
    NO_LTE("4G / 5G 未検出")
}

/**
 * 5G NR (SA / NSA セカンダリ) の電波測定データ
 */
data class NrSignalData(
    val nrarfcn: Int? = null,
    val bandInfo: LteBandInfo? = null,
    val pci: Int? = null,
    val tac: Int? = null,
    val nci: Long? = null,
    val ssRsrpDbm: Double? = null,
    val ssRsrqDb: Double? = null,
    val ssSinrDb: Int? = null,
    val rsrpSourceLabel: String = "SS-RSRP",
    val rsrpRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    val rsrqRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    val sinrRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    val overallRank: SignalQualityRank = SignalQualityRank.UNKNOWN
) {
    val hasAnyMeasurement: Boolean
        get() = nrarfcn != null || bandInfo != null || ssRsrpDbm != null || ssRsrqDb != null || ssSinrDb != null

    val frequencyDisplayValue: String
        get() {
            val info = bandInfo ?: return "--"
            return if (info.downlinkMhz != null) {
                String.format(Locale.US, "%.1f", info.downlinkMhz)
            } else {
                info.frequencyLabel.removeSuffix(" MHz")
            }
        }

    val frequencyUnit: String
        get() {
            val info = bandInfo ?: return ""
            return if (info.downlinkMhz != null || info.frequencyLabel.endsWith("MHz")) "MHz" else ""
        }

    val bandSubtitle: String
        get() = bandInfo?.let { "${it.bandFullName} • ${it.duplexMode}" } ?: "5G 下り中心周波数"
}

/**
 * サービング以外の検出セル（周辺セル・CA候補）
 */
data class NeighborCellInfo(
    val isNr: Boolean,
    val isRegistered: Boolean,
    val isSecondaryServing: Boolean,
    val bandInfo: LteBandInfo?,
    val arfcn: Int?,
    val pci: Int?,
    val rsrpDbm: Double?,
    val rsrqDb: Double?,
    val sinrDb: Int?
)

/**
 * 通信方式・バンド・セル切替（ハンドオーバ）イベント
 */
data class SignalSwitchEvent(
    val timestampMillis: Long,
    val eventType: String,
    val detail: String,
    val rsrpDbm: Double? = null
)

/**
 * 1回分の 4G (LTE) / 5G (NSA・SA) 電波測定スナップショット
 */
data class LteSignalSnapshot(
    val timestampMillis: Long,
    val isLteDetected: Boolean,
    val isNrDetected: Boolean = false,
    val connectionMode: CellularConnectionMode = if (isLteDetected) CellularConnectionMode.LTE_4G else CellularConnectionMode.OTHER,
    val networkTypeLabel: String,
    val carrierName: String,
    val plmn: String? = null,
    val carrierHint: String? = null,
    // 4G LTE チャネル・周波数・セル識別・電波品質（4G 単独または 5G NSA アンカー）
    val earfcn: Int? = null,
    val bandInfo: LteBandInfo? = null,
    val ltePci: Int? = null,
    val lteTac: Int? = null,
    val lteCi: Int? = null,
    val lteBandwidthKhz: Int? = null,
    val lteTimingAdvance: Int? = null,
    val rsrpDbm: Double? = null,
    val rsrqDb: Double? = null,
    val sinrDb: Int? = null,
    val rsrpRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    val rsrqRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    val sinrRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    // 5G NR チャネル・周波数・電波品質（5G SA または 5G NSA セカンダリ）
    val nrData: NrSignalData? = null,
    // 周辺セル・CA 候補
    val neighborCells: List<NeighborCellInfo> = emptyList(),
    // 総合品質評価（5G SA は NR、4G は LTE、5G NSA は NR 優先＋LTE 補完）
    val overallRank: SignalQualityRank = SignalQualityRank.UNKNOWN,
    // 補助情報
    val statusNote: String? = null
) {
    val lteEnbId: Int?
        get() = lteCi?.let { it ushr 8 }

    val lteLcid: Int?
        get() = lteCi?.let { it and 0xFF }

    val lteEnbLcidLabel: String?
        get() = lteCi?.let { "${it ushr 8}-${it and 0xFF}" }

    val lteBandwidthLabel: String?
        get() = lteBandwidthKhz?.takeIf { it > 0 }?.let { khz ->
            val mhz = khz / 1000.0
            if (mhz % 1.0 == 0.0) "${mhz.toInt()} MHz" else String.format(Locale.US, "%.1f MHz", mhz)
        }
    val isAnySignalDetected: Boolean
        get() = isLteDetected || isNrDetected

    /** 4G 周波数の表示文字列（例: "2140.0"） */
    val frequencyDisplayValue: String
        get() {
            val info = bandInfo ?: return "--"
            return if (info.downlinkMhz != null) {
                String.format(Locale.US, "%.1f", info.downlinkMhz)
            } else {
                info.frequencyLabel.removeSuffix(" MHz")
            }
        }

    /** 4G 周波数カード用の単位 */
    val frequencyUnit: String
        get() {
            val info = bandInfo ?: return ""
            return if (info.downlinkMhz != null || info.frequencyLabel.endsWith("MHz")) "MHz" else ""
        }

    /** 4G バンド補足表記（例: "Band 1 • FDD"） */
    val bandSubtitle: String
        get() = bandInfo?.let { "${it.bandFullName} • ${it.duplexMode}" } ?: "下り中心周波数"

    /** 主系統の RSRP (5G SA/NSA で NR 値があれば NR、それ以外は LTE) */
    val primaryRsrpDbm: Double?
        get() = when (connectionMode) {
            CellularConnectionMode.NR_SA -> nrData?.ssRsrpDbm
            CellularConnectionMode.NR_NSA -> nrData?.ssRsrpDbm ?: rsrpDbm
            else -> rsrpDbm ?: nrData?.ssRsrpDbm
        }

    /** 主系統の RSRQ */
    val primaryRsrqDb: Double?
        get() = when (connectionMode) {
            CellularConnectionMode.NR_SA -> nrData?.ssRsrqDb
            CellularConnectionMode.NR_NSA -> nrData?.ssRsrqDb ?: rsrqDb
            else -> rsrqDb ?: nrData?.ssRsrqDb
        }

    /** 主系統の SINR */
    val primarySinrDb: Int?
        get() = when (connectionMode) {
            CellularConnectionMode.NR_SA -> nrData?.ssSinrDb
            CellularConnectionMode.NR_NSA -> nrData?.ssSinrDb ?: sinrDb
            else -> sinrDb ?: nrData?.ssSinrDb
        }
}

/**
 * 1指標のセッション統計（最小・平均・最大）
 */
data class MetricStats(
    val min: Double,
    val max: Double,
    val sum: Double,
    val count: Int
) {
    val average: Double
        get() = if (count > 0) sum / count else 0.0

    fun record(value: Double): MetricStats = copy(
        min = minOf(min, value),
        max = maxOf(max, value),
        sum = sum + value,
        count = count + 1
    )

    companion object {
        fun single(value: Double): MetricStats = MetricStats(
            min = value,
            max = value,
            sum = value,
            count = 1
        )
    }
}

/**
 * 測定セッション全体の集計統計（4G LTE および 5G NR それぞれ集計）
 */
data class SessionStats(
    val sampleCount: Int = 0,
    val lteSampleCount: Int = 0,
    val nrSampleCount: Int = 0,
    val rsrp: MetricStats? = null,
    val rsrq: MetricStats? = null,
    val sinr: MetricStats? = null,
    val nrRsrp: MetricStats? = null,
    val nrRsrq: MetricStats? = null,
    val nrSinr: MetricStats? = null
) {
    fun append(snapshot: LteSignalSnapshot): SessionStats {
        if (!snapshot.isAnySignalDetected) return this
        val nr = snapshot.nrData
        val hasLteMetrics = snapshot.isLteDetected &&
            (snapshot.rsrpDbm != null || snapshot.rsrqDb != null || snapshot.sinrDb != null)
        val hasNrMetrics = snapshot.isNrDetected && nr != null &&
            (nr.ssRsrpDbm != null || nr.ssRsrqDb != null || nr.ssSinrDb != null)

        return copy(
            sampleCount = sampleCount + 1,
            lteSampleCount = lteSampleCount + if (hasLteMetrics) 1 else 0,
            nrSampleCount = nrSampleCount + if (hasNrMetrics) 1 else 0,
            rsrp = snapshot.rsrpDbm?.let { rsrp?.record(it) ?: MetricStats.single(it) } ?: rsrp,
            rsrq = snapshot.rsrqDb?.let { rsrq?.record(it) ?: MetricStats.single(it) } ?: rsrq,
            sinr = snapshot.sinrDb?.toDouble()?.let { sinr?.record(it) ?: MetricStats.single(it) } ?: sinr,
            nrRsrp = nr?.ssRsrpDbm?.let { nrRsrp?.record(it) ?: MetricStats.single(it) } ?: nrRsrp,
            nrRsrq = nr?.ssRsrqDb?.let { nrRsrq?.record(it) ?: MetricStats.single(it) } ?: nrRsrq,
            nrSinr = nr?.ssSinrDb?.toDouble()?.let { nrSinr?.record(it) ?: MetricStats.single(it) } ?: nrSinr
        )
    }
}

/**
 * 測定実行時のログ記録モード
 */
enum class MonitoringRecordMode(
    val shortLabel: String,
    val title: String,
    val description: String
) {
    SAVE_LOG(
        shortLabel = "ログ保存あり",
        title = "ログを保存して再生",
        description = "測定履歴を記録し、停止時または手動操作で CSV ログファイルとして保存します。"
    ),
    MONITOR_ONLY(
        shortLabel = "モニタリングのみ",
        title = "保存せずにモニタリングのみ",
        description = "履歴やログファイルを一切残さず、現在の状態だけをリアルタイム監視します。"
    )
}

/**
 * アプリ内に保存された CSV ログファイルのメタ情報
 */
data class SavedLogFile(
    val fileName: String,
    val lastModifiedMillis: Long,
    val sizeBytes: Long,
    val rowCount: Int,
    val isPingLog: Boolean
)
