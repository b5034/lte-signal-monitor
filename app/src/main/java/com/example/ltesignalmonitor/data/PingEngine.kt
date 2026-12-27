package com.example.ltesignalmonitor.data

import com.example.ltesignalmonitor.model.PingProtocol
import com.example.ltesignalmonitor.model.PingSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.math.round

/**
 * ICMP / TCP / HTTP の各方式で1回分の Ping 計測を行うエンジン。
 */
object PingEngine {

    private val rttRegex = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""", RegexOption.IGNORE_CASE)
    private val ttlRegex = Regex("""ttl=(\d+)""", RegexOption.IGNORE_CASE)
    private val schemePrefixRegex = Regex("""^https?://""", RegexOption.IGNORE_CASE)
    private val validHostRegex = Regex("""^[A-Za-z0-9._:\-]+$""")

    suspend fun pingOnce(
        sequence: Int,
        rawTarget: String,
        protocol: PingProtocol,
        tcpPort: Int = 443,
        timeoutMs: Int = 2000
    ): PingSample = runInterruptible(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val trimmed = rawTarget.trim()
        if (trimmed.isEmpty()) {
            return@runInterruptible PingSample(
                sequence = sequence,
                timestampMillis = now,
                target = rawTarget,
                protocol = protocol,
                success = false,
                errorMessage = "ターゲットが空です"
            )
        }

        when (protocol) {
            PingProtocol.ICMP -> pingIcmp(sequence, trimmed, timeoutMs, now)
            PingProtocol.TCP -> pingTcp(sequence, trimmed, tcpPort.coerceIn(1, 65535), timeoutMs, now)
            PingProtocol.HTTP -> pingHttp(sequence, trimmed, timeoutMs, now)
        }
    }

    internal fun parseIcmpOutput(output: String): Pair<Double?, Int?> {
        val corruptedPayload = output.contains("wrong data byte", ignoreCase = true)
        val rtt = if (corruptedPayload) {
            null
        } else {
            rttRegex.find(output)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        }
        val ttl = ttlRegex.find(output)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return rtt to ttl
    }

    internal fun extractHost(rawTarget: String): String {
        val authority = rawTarget
            .trim()
            .replaceFirst(schemePrefixRegex, "")
            .substringBefore("/")
            .substringBefore("?")
            .substringAfterLast("@")

        if (authority.startsWith("[")) {
            val closing = authority.indexOf(']')
            if (closing > 1) {
                return authority.substring(1, closing)
            }
        }
        // IPv6 リテラルでなければ :port を除去
        return if (authority.count { it == ':' } == 1) {
            authority.substringBefore(":")
        } else {
            authority
        }
    }

    internal fun isValidHost(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        // ハイフン先頭によるコマンドライン引数インジェクション (例: -i, -f) を拒否
        if (host.startsWith("-") || host.startsWith(".")) return false
        return validHostRegex.matches(host)
    }

    internal fun selectSaneRtt(
        parsedRttMs: Double?,
        wallElapsedMs: Double,
        timeoutMs: Int
    ): Double {
        val maxReasonable = maxOf(wallElapsedMs + 200.0, timeoutMs.toDouble() * 1.5)
        val validParsed = parsedRttMs?.takeIf {
            it.isFinite() && it >= 0.0 && it <= maxReasonable
        }
        return round1(validParsed ?: wallElapsedMs.coerceIn(0.1, maxReasonable))
    }

    private fun pingIcmp(
        sequence: Int,
        rawTarget: String,
        timeoutMs: Int,
        timestampMillis: Long
    ): PingSample {
        val host = extractHost(rawTarget)
        if (!isValidHost(host)) {
            return PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = CsvSanitizer.sanitizeInlineLogText(host.take(64)),
                protocol = PingProtocol.ICMP,
                success = false,
                errorMessage = "無効なホスト名またはIPアドレスです"
            )
        }

        val timeoutSec = ((timeoutMs + 999) / 1000).coerceAtLeast(1)
        val pingBinary = if (host.contains(':') && File("/system/bin/ping6").exists()) {
            "/system/bin/ping6"
        } else {
            "/system/bin/ping"
        }
        var process: Process? = null
        return try {
            val startNs = System.nanoTime()
            process = ProcessBuilder(pingBinary, "-c", "1", "-W", timeoutSec.toString(), host)
                .redirectErrorStream(true)
                .start()

            val finished = process.waitFor(timeoutMs.toLong() + 500L, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                return PingSample(
                    sequence = sequence,
                    timestampMillis = timestampMillis,
                    target = host,
                    protocol = PingProtocol.ICMP,
                    success = false,
                    errorMessage = "タイムアウト (${timeoutMs} ms)"
                )
            }

            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val wallElapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            val exitCode = process.exitValue()
            val (parsedRtt, parsedTtl) = parseIcmpOutput(output)

            if (exitCode == 0) {
                val measuredRtt = selectSaneRtt(parsedRtt, wallElapsedMs, timeoutMs)
                PingSample(
                    sequence = sequence,
                    timestampMillis = timestampMillis,
                    target = host,
                    protocol = PingProtocol.ICMP,
                    success = true,
                    rttMs = measuredRtt,
                    ttl = parsedTtl
                )
            } else {
                val errLine = output.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() && !it.startsWith("PING ") && !it.startsWith("---") }
                    ?: "応答なし (exit=$exitCode)"
                PingSample(
                    sequence = sequence,
                    timestampMillis = timestampMillis,
                    target = host,
                    protocol = PingProtocol.ICMP,
                    success = false,
                    errorMessage = errLine
                )
            }
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            throw e
        } catch (_: InterruptedException) {
            process?.destroyForcibly()
            Thread.currentThread().interrupt()
            throw CancellationException("ICMP ping cancelled")
        } catch (e: Exception) {
            process?.destroyForcibly()
            PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = host,
                protocol = PingProtocol.ICMP,
                success = false,
                errorMessage = formatNetworkError(e, timeoutMs, "ICMP 実行エラー")
            )
        } finally {
            closeProcessStreams(process)
        }
    }

    private fun pingTcp(
        sequence: Int,
        rawTarget: String,
        port: Int,
        timeoutMs: Int,
        timestampMillis: Long
    ): PingSample {
        val host = extractHost(rawTarget)
        if (!isValidHost(host)) {
            return PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = CsvSanitizer.sanitizeInlineLogText(rawTarget.take(64)),
                protocol = PingProtocol.TCP,
                success = false,
                errorMessage = "無効なホスト名またはIPアドレスです"
            )
        }
        val displayTarget = "$host:$port"
        return try {
            val startNs = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val elapsedMs = round1((System.nanoTime() - startNs) / 1_000_000.0)
            PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = displayTarget,
                protocol = PingProtocol.TCP,
                success = true,
                rttMs = elapsedMs
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = displayTarget,
                protocol = PingProtocol.TCP,
                success = false,
                errorMessage = formatNetworkError(e, timeoutMs, "TCP 接続失敗")
            )
        }
    }

    private fun pingHttp(
        sequence: Int,
        rawTarget: String,
        timeoutMs: Int,
        timestampMillis: Long
    ): PingSample {
        val sanitizedInput = CsvSanitizer.sanitizeInlineLogText(rawTarget)
        if (sanitizedInput.startsWith("http://", ignoreCase = true)) {
            return PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = sanitizedInput,
                protocol = PingProtocol.HTTP,
                success = false,
                errorMessage = "平文 HTTP はセキュリティ上無効です（https:// を使用してください）"
            )
        }

        val urlText = if (sanitizedInput.startsWith("https://", ignoreCase = true)) {
            sanitizedInput
        } else {
            "https://$sanitizedInput"
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlText)
            if (!url.protocol.equals("https", ignoreCase = true) ||
                url.host.isNullOrBlank() ||
                !url.userInfo.isNullOrEmpty()
            ) {
                return PingSample(
                    sequence = sequence,
                    timestampMillis = timestampMillis,
                    target = CsvSanitizer.sanitizeInlineLogText(url.host.orEmpty().ifBlank { urlText }),
                    protocol = PingProtocol.HTTP,
                    success = false,
                    errorMessage = "無効な URL です（https:// のみ対応）"
                )
            }
            val startNs = System.nanoTime()
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                // 任意リダイレクトによる HTTPS -> HTTP ダウングレードや意図しない転送を防止
                instanceFollowRedirects = false
                useCaches = false
            }
            val code = conn.responseCode
            val elapsedMs = round1((System.nanoTime() - startNs) / 1_000_000.0)
            PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = urlText,
                protocol = PingProtocol.HTTP,
                success = code in 100..499,
                rttMs = elapsedMs,
                httpStatusCode = code,
                errorMessage = if (code >= 500) "HTTP $code" else null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PingSample(
                sequence = sequence,
                timestampMillis = timestampMillis,
                target = urlText,
                protocol = PingProtocol.HTTP,
                success = false,
                errorMessage = formatNetworkError(e, timeoutMs, "HTTP 接続失敗")
            )
        } finally {
            conn?.disconnect()
        }
    }

    internal fun formatNetworkError(e: Exception, timeoutMs: Int, fallback: String): String = when (e) {
        is SocketTimeoutException -> "タイムアウト (${timeoutMs} ms)"
        is UnknownHostException -> "名前解決エラー"
        is ConnectException -> "接続拒否 / 到達不可"
        is SSLException -> "SSL/TLS エラー"
        else -> e.message
            ?.let { CsvSanitizer.sanitizeInlineLogText(it).take(48) }
            ?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    private fun closeProcessStreams(process: Process?) {
        if (process == null) return
        runCatching { process.inputStream.close() }
        runCatching { process.outputStream.close() }
        runCatching { process.errorStream.close() }
    }

    private fun round1(value: Double): Double = round(value * 10.0) / 10.0
}
