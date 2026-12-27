package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.SignalSwitchEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 電波品質ログの CSV エクスポートおよびハンドオーバ / バンド切替イベント検知ユーティリティ。
 */
object SignalLogFormatter {

    fun detectSwitchEvents(
        previous: LteSignalSnapshot?,
        current: LteSignalSnapshot
    ): List<SignalSwitchEvent> {
        if (previous == null || !previous.isAnySignalDetected || !current.isAnySignalDetected) {
            return emptyList()
        }

        val events = mutableListOf<SignalSwitchEvent>()
        val rsrp = current.primaryRsrpDbm

        if (previous.connectionMode != current.connectionMode) {
            events.add(
                SignalSwitchEvent(
                    timestampMillis = current.timestampMillis,
                    eventType = "通信方式切替",
                    detail = "${previous.connectionMode.shortLabel} → ${current.connectionMode.shortLabel}",
                    rsrpDbm = rsrp
                )
            )
        }

        val prevLteBand = previous.bandInfo?.band
        val currLteBand = current.bandInfo?.band
        if (prevLteBand != null && currLteBand != null && prevLteBand != currLteBand) {
            events.add(
                SignalSwitchEvent(
                    timestampMillis = current.timestampMillis,
                    eventType = "4G バンド切替",
                    detail = "B$prevLteBand → B$currLteBand",
                    rsrpDbm = current.rsrpDbm ?: rsrp
                )
            )
        } else if (
            previous.ltePci != null &&
            current.ltePci != null &&
            previous.ltePci != current.ltePci
        ) {
            val bandPrefix = current.bandInfo?.bandCode?.let { "$it " }.orEmpty()
            events.add(
                SignalSwitchEvent(
                    timestampMillis = current.timestampMillis,
                    eventType = "4G セル切替",
                    detail = "${bandPrefix}PCI ${previous.ltePci} → ${current.ltePci}",
                    rsrpDbm = current.rsrpDbm ?: rsrp
                )
            )
        }

        val prevNrBand = previous.nrData?.bandInfo?.band
        val currNrBand = current.nrData?.bandInfo?.band
        if (prevNrBand != null && currNrBand != null && prevNrBand != currNrBand) {
            events.add(
                SignalSwitchEvent(
                    timestampMillis = current.timestampMillis,
                    eventType = "5G バンド切替",
                    detail = "n$prevNrBand → n$currNrBand",
                    rsrpDbm = current.nrData.ssRsrpDbm ?: rsrp
                )
            )
        } else if (
            previous.nrData?.pci != null &&
            current.nrData?.pci != null &&
            previous.nrData.pci != current.nrData.pci
        ) {
            val bandPrefix = current.nrData.bandInfo?.bandCode?.let { "$it " }.orEmpty()
            events.add(
                SignalSwitchEvent(
                    timestampMillis = current.timestampMillis,
                    eventType = "5G セル切替",
                    detail = "${bandPrefix}PCI ${previous.nrData.pci} → ${current.nrData.pci}",
                    rsrpDbm = current.nrData.ssRsrpDbm ?: rsrp
                )
            )
        }

        return events
    }

    fun formatCsv(samples: List<LteSignalSnapshot>): String {
        val header = listOf(
            "timestamp",
            "mode",
            "plmn",
            "carrier",
            "lte_band",
            "earfcn",
            "lte_pci",
            "lte_tac",
            "lte_ci",
            "enb_id",
            "lcid",
            "lte_bw_mhz",
            "lte_ta",
            "lte_rsrp_dbm",
            "lte_rsrq_db",
            "lte_sinr_db",
            "nr_band",
            "nrarfcn",
            "nr_pci",
            "nr_tac",
            "nr_nci",
            "nr_ss_rsrp_dbm",
            "nr_ss_rsrq_db",
            "nr_ss_sinr_db"
        ).joinToString(",")

        val timeFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val rows = samples.map { s ->
            val nr = s.nrData
            val bwStr = s.lteBandwidthKhz?.takeIf { it > 0 }?.let {
                String.format(Locale.US, "%.1f", it / 1000.0)
            }.orEmpty()
            listOf(
                CsvSanitizer.escapeRawCell(timeFormatter.format(Date(s.timestampMillis))),
                CsvSanitizer.escapeTextCell(s.connectionMode.shortLabel),
                CsvSanitizer.escapeTextCell(s.plmn.orEmpty()),
                CsvSanitizer.escapeTextCell(s.carrierHint ?: s.carrierName),
                CsvSanitizer.escapeRawCell(s.bandInfo?.bandCode.orEmpty()),
                s.earfcn?.toString().orEmpty(),
                s.ltePci?.toString().orEmpty(),
                s.lteTac?.toString().orEmpty(),
                s.lteCi?.toString().orEmpty(),
                s.lteEnbId?.toString().orEmpty(),
                s.lteLcid?.toString().orEmpty(),
                bwStr,
                s.lteTimingAdvance?.toString().orEmpty(),
                s.rsrpDbm?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                s.rsrqDb?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                s.sinrDb?.toString().orEmpty(),
                CsvSanitizer.escapeRawCell(nr?.bandInfo?.bandCode.orEmpty()),
                nr?.nrarfcn?.toString().orEmpty(),
                nr?.pci?.toString().orEmpty(),
                nr?.tac?.toString().orEmpty(),
                nr?.nci?.toString().orEmpty(),
                nr?.ssRsrpDbm?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                nr?.ssRsrqDb?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                nr?.ssSinrDb?.toString().orEmpty()
            ).joinToString(",")
        }

        return (listOf(header) + rows).joinToString("\n")
    }
}
