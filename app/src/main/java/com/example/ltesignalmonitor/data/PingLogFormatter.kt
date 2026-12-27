package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.PingSample
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ping ログを人間向けテキスト / CSV 形式へ整形するユーティリティ。
 */
object PingLogFormatter {

    fun formatLine(sample: PingSample): String {
        val time = formatTimestamp(sample.timestampMillis)
        val safeTarget = CsvSanitizer.sanitizeInlineLogText(sample.target)
        val safeErr = sample.errorMessage?.let { CsvSanitizer.sanitizeInlineLogText(it) }
        val result = if (sample.success && sample.rttMs != null) {
            buildString {
                append(String.format(Locale.US, "%.1f ms", sample.rttMs))
                sample.ttl?.let { append(" TTL=$it") }
                sample.httpStatusCode?.let { append(" HTTP=$it") }
            }
        } else {
            "FAIL (${safeErr ?: "TIMEOUT"})"
        }
        return "#${sample.sequence} [$time] ${sample.protocol.label} $safeTarget -> $result"
    }

    fun formatPlainText(samples: List<PingSample>): String {
        if (samples.isEmpty()) return ""
        return samples.joinToString("\n") { formatLine(it) }
    }

    fun formatCsv(samples: List<PingSample>): String {
        val sb = StringBuilder()
        sb.appendLine("seq,timestamp,protocol,target,status,rtt_ms,ttl,http_status,error")
        samples.forEach { s ->
            val ts = formatIsoTimestamp(s.timestampMillis)
            val status = if (s.success) "OK" else "FAIL"
            val rtt = s.rttMs?.let { String.format(Locale.US, "%.1f", it) } ?: ""
            val ttl = s.ttl?.toString() ?: ""
            val http = s.httpStatusCode?.toString() ?: ""
            val err = CsvSanitizer.escapeTextCell(s.errorMessage.orEmpty())
            val target = CsvSanitizer.escapeTextCell(s.target)
            sb.appendLine("${s.sequence},$ts,${s.protocol.label},$target,$status,$rtt,$ttl,$http,$err")
        }
        return sb.toString()
    }

    fun formatTimestamp(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return formatter.format(Date(timestampMillis))
    }

    private fun formatIsoTimestamp(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US)
        return formatter.format(Date(timestampMillis))
    }
}
