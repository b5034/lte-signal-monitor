package com.example.ltesignalmonitor

import com.example.ltesignalmonitor.data.SignalQualityEvaluator
import com.example.ltesignalmonitor.model.SignalQualityRank
import org.junit.Assert.assertEquals
import org.junit.Test

class SignalQualityEvaluatorTest {

    @Test
    fun evaluatesRsrpThresholdsWithDecimalPrecision() {
        assertEquals(SignalQualityRank.EXCELLENT, SignalQualityEvaluator.evaluateRsrp(-75.5))
        assertEquals(SignalQualityRank.GOOD, SignalQualityEvaluator.evaluateRsrp(-85.0))
        assertEquals(SignalQualityRank.FAIR, SignalQualityEvaluator.evaluateRsrp(-95.3))
        assertEquals(SignalQualityRank.POOR, SignalQualityEvaluator.evaluateRsrp(-105.0))
        assertEquals(SignalQualityRank.VERY_POOR, SignalQualityEvaluator.evaluateRsrp(-118.2))
        assertEquals(SignalQualityRank.UNKNOWN, SignalQualityEvaluator.evaluateRsrp(null))
    }

    @Test
    fun evaluatesRsrqThresholdsWithDecimalPrecision() {
        assertEquals(SignalQualityRank.EXCELLENT, SignalQualityEvaluator.evaluateRsrq(-9.5))
        assertEquals(SignalQualityRank.GOOD, SignalQualityEvaluator.evaluateRsrq(-12.0))
        assertEquals(SignalQualityRank.FAIR, SignalQualityEvaluator.evaluateRsrq(-17.5))
        assertEquals(SignalQualityRank.POOR, SignalQualityEvaluator.evaluateRsrq(-21.0))
        assertEquals(SignalQualityRank.UNKNOWN, SignalQualityEvaluator.evaluateRsrq(null))
    }

    @Test
    fun evaluatesOverallWithWorstCaseGuard() {
        val overallGood = SignalQualityEvaluator.evaluateOverall(
            rsrpRank = SignalQualityRank.EXCELLENT,
            rsrqRank = SignalQualityRank.GOOD,
            sinrRank = SignalQualityRank.EXCELLENT
        )
        assertEquals(SignalQualityRank.EXCELLENT, overallGood)

        val overallGuarded = SignalQualityEvaluator.evaluateOverall(
            rsrpRank = SignalQualityRank.EXCELLENT,
            rsrqRank = SignalQualityRank.GOOD,
            sinrRank = SignalQualityRank.VERY_POOR
        )
        assertEquals(SignalQualityRank.POOR, overallGuarded)
    }
}
