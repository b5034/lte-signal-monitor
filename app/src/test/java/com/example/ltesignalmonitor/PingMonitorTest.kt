package com.example.ltesignalmonitor

import com.example.ltesignalmonitor.data.LteSignalRepository
import com.example.ltesignalmonitor.data.PingEngine
import com.example.ltesignalmonitor.data.PingLogFormatter
import com.example.ltesignalmonitor.data.PingQualityEvaluator
import com.example.ltesignalmonitor.model.PingProtocol
import com.example.ltesignalmonitor.model.PingSample
import com.example.ltesignalmonitor.model.PingSessionStats
import com.example.ltesignalmonitor.model.PingUsabilityGrade
import com.example.ltesignalmonitor.ui.LteMonitorViewModel
import com.example.ltesignalmonitor.ui.MeasurementIntervalConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class PingMonitorTest {

    @Test
    fun parsesAndroidIcmpPingOutput() {
        val output = """
            PING 8.8.8.8 (8.8.8.8) 56(84) bytes of data.
            64 bytes from 8.8.8.8: icmp_seq=1 ttl=118 time=24.3 ms
        """.trimIndent()

        val (rtt, ttl) = PingEngine.parseIcmpOutput(output)
        assertNotNull(rtt)
        assertEquals(24.3, rtt!!, 0.01)
        assertEquals(118, ttl)
    }

    @Test
    fun ignoresParsedRttWhenWrongDataByteIsReported() {
        val corruptedOutput = """
            PING 8.8.8.8 (8.8.8.8) 56(84) bytes of data.
            64 bytes from 8.8.8.8: icmp_seq=0 ttl=255 time=0.0 ms
            wrong data byte #16 should be 0x10 but was 0x0
        """.trimIndent()

        val (rtt, ttl) = PingEngine.parseIcmpOutput(corruptedOutput)
        assertEquals(null, rtt)
        assertEquals(255, ttl)
    }

    @Test
    fun fallsBackToWallElapsedWhenIcmpRttIsCorrupted() {
        // 正常値はそのま採用
        assertEquals(24.3, PingEngine.selectSaneRtt(24.3, wallElapsedMs = 35.0, timeoutMs = 2000), 0.01)
        // NAT/エミュレータのペイロード破損による異常値 (10^15 ms) は実測時間へフォールバック
        assertEquals(42.6, PingEngine.selectSaneRtt(3169921862245771.0, wallElapsedMs = 42.6, timeoutMs = 2000), 0.01)
        // null も実測時間へフォールバック
        assertEquals(18.2, PingEngine.selectSaneRtt(null, wallElapsedMs = 18.2, timeoutMs = 2000), 0.01)
    }

    @Test
    fun extractsHostFromUrlOrHostPort() {
        assertEquals("google.com", PingEngine.extractHost("https://google.com/search?q=1"))
        assertEquals("google.com", PingEngine.extractHost("HTTPS://google.com/path"))
        assertEquals("2001:4860:4860::8888", PingEngine.extractHost("[2001:4860:4860::8888]:443"))
        assertEquals("1.1.1.1", PingEngine.extractHost("1.1.1.1:443"))
        assertEquals("8.8.8.8", PingEngine.extractHost("  8.8.8.8  "))
        assertEquals("", PingEngine.extractHost("https://"))
    }

    @Test
    fun computesStatsJitterAndPacketLoss() {
        var stats = PingSessionStats()
        stats = stats.record(sample(1, true, 20.0))
        stats = stats.record(sample(2, true, 30.0))
        stats = stats.record(sample(3, false, null))
        stats = stats.record(sample(4, true, 25.0))

        assertEquals(4, stats.sentCount)
        assertEquals(3, stats.receivedCount)
        assertEquals(1, stats.lostCount)
        assertEquals(25.0, stats.packetLossPercent, 0.01)
        assertEquals(20.0, stats.minRttMs!!, 0.01)
        assertEquals(30.0, stats.maxRttMs!!, 0.01)
        assertEquals(25.0, stats.avgRttMs!!, 0.01)
        // Jitter deltas: |30-20|=10, |25-30|=5 -> avg 7.5
        assertEquals(7.5, stats.avgJitterMs!!, 0.01)
    }

    @Test
    fun evaluatesUsabilityGrades() {
        val excellentStats = PingSessionStats()
            .record(sample(1, true, 18.0))
            .record(sample(2, true, 20.0))
        val assessment = PingQualityEvaluator.evaluate(excellentStats)
        assertEquals(PingUsabilityGrade.EXCELLENT, assessment.overall)
        assertEquals(PingUsabilityGrade.EXCELLENT, assessment.gaming)
        assertEquals(PingUsabilityGrade.EXCELLENT, assessment.voip)
        assertEquals(PingUsabilityGrade.EXCELLENT, assessment.streaming)

        val allLostStats = PingSessionStats().record(sample(1, false, null))
        val unusable = PingQualityEvaluator.evaluate(allLostStats)
        assertEquals(PingUsabilityGrade.UNUSABLE, unusable.overall)
    }

    @Test
    fun formatsPlainTextAndCsvLogs() {
        val ok = sample(1, true, 24.3).copy(ttl = 118)
        val fail = sample(2, false, null).copy(errorMessage = "TIMEOUT")

        val line = PingLogFormatter.formatLine(ok)
        assert(line.contains("#1"))
        assert(line.contains("24.3 ms"))
        assert(line.contains("TTL=118"))

        val csv = PingLogFormatter.formatCsv(listOf(ok, fail))
        val lines = csv.trim().lines()
        assertEquals(3, lines.size)
        assertEquals("seq,timestamp,protocol,target,status,rtt_ms,ttl,http_status,error", lines[0])
        assert(lines[1].contains(",OK,24.3,118,"))
        assert(lines[2].contains(",FAIL,,,,TIMEOUT"))
    }

    @Test
    fun formatsCommonNetworkErrorsConcisely() {
        assertEquals(
            "タイムアウト (2000 ms)",
            PingEngine.formatNetworkError(SocketTimeoutException("failed to connect to /8.8.8.8 after 2000ms"), 2000, "fallback")
        )
        assertEquals(
            "名前解決エラー",
            PingEngine.formatNetworkError(UnknownHostException("Unable to resolve host"), 2000, "fallback")
        )
        assertEquals(
            "接続拒否 / 到達不可",
            PingEngine.formatNetworkError(ConnectException("ECONNREFUSED"), 2000, "fallback")
        )
    }

    @Test
    fun blocksArgumentInjectionAndCleartextHttp() {
        assertFalse(PingEngine.isValidHost("-f"))
        assertFalse(PingEngine.isValidHost("--help"))
        assertFalse(PingEngine.isValidHost("8.8.8.8;id"))
        assertTrue(PingEngine.isValidHost("8.8.8.8"))
        assertTrue(PingEngine.isValidHost("2001:4860:4860::8888"))

        runBlocking {
            val icmpArgInj = PingEngine.pingOnce(1, "-f", PingProtocol.ICMP)
            assertFalse(icmpArgInj.success)
            assertEquals("無効なホスト名またはIPアドレスです", icmpArgInj.errorMessage)

            val httpCleartext = PingEngine.pingOnce(2, "http://example.com", PingProtocol.HTTP)
            assertFalse(httpCleartext.success)
            assertTrue(httpCleartext.errorMessage!!.contains("平文 HTTP"))

            val httpUserInfo = PingEngine.pingOnce(3, "https://user:pass@example.com", PingProtocol.HTTP)
            assertFalse(httpUserInfo.success)
            assertTrue(httpUserInfo.errorMessage!!.contains("無効な URL"))
        }
    }

    @Test
    fun neutralizesCsvFormulaAndLogNewlineInjection() {
        val malicious = sample(1, false, null).copy(
            target = "=CMD|'/C calc'!A0\n#2 FORGED",
            errorMessage = "@SUM(1+1)\r\nnextline"
        )
        val csv = PingLogFormatter.formatCsv(listOf(malicious))
        assertTrue(csv.contains("'=CMD|'/C calc'!A0 #2 FORGED"))
        assertTrue(csv.contains("'@SUM(1+1)  nextline"))

        val line = PingLogFormatter.formatLine(malicious)
        assertFalse(line.contains('\n'))
        assertFalse(line.contains('\r'))
    }

    @Test
    fun supportsHalfSecondMeasurementIntervals() {
        assertEquals(500L, MeasurementIntervalConfig.DEFAULT_MILLIS)
        assertEquals(500L, LteSignalRepository.MIN_POLL_INTERVAL_MILLIS)
        assertEquals(500L, MeasurementIntervalConfig.normalizeHalfSecondMillis(200L))
        assertEquals(1500L, MeasurementIntervalConfig.normalizeHalfSecondMillis(1400L))
        assertEquals(10_000L, MeasurementIntervalConfig.normalizeHalfSecondMillis(15_000L))
        assertEquals(1000L, MeasurementIntervalConfig.stepUp(500L))
        assertEquals(500L, MeasurementIntervalConfig.stepDown(500L))
        assertEquals(1000L, MeasurementIntervalConfig.stepDown(1500L))
        assertEquals("0.5秒", MeasurementIntervalConfig.formatLabel(500L))
        assertEquals("1.5秒", MeasurementIntervalConfig.formatLabel(1500L))
        assertTrue(MeasurementIntervalConfig.formatTimestampTenths(1700000000500L).endsWith(".5"))

        assertEquals("8.8.8.8", LteMonitorViewModel.KEEP_ALIVE_PING_HOST)
        assertEquals(500L, LteMonitorViewModel.computeKeepAliveCadenceMillis(500L))
        assertEquals(1500L, LteMonitorViewModel.computeKeepAliveCadenceMillis(1500L))
        assertEquals(2000L, LteMonitorViewModel.computeKeepAliveCadenceMillis(2000L))
        assertEquals(2000L, LteMonitorViewModel.computeKeepAliveCadenceMillis(5000L))
    }

    private fun sample(seq: Int, success: Boolean, rtt: Double?): PingSample = PingSample(
        sequence = seq,
        timestampMillis = seq * 1000L,
        target = "8.8.8.8",
        protocol = PingProtocol.ICMP,
        success = success,
        rttMs = rtt
    )
}
