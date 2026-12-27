package com.example.ltesignalmonitor.data

import java.util.Locale
import kotlin.math.roundToInt

/**
 * PLMN (MCC-MNC) 解決および Timing Advance 概算距離の算出ヘルパー。
 */
object PlmnResolver {

    private val JAPAN_PLMN_NAMES: Map<String, String> = mapOf(
        "440-10" to "NTTドコモ",
        "440-11" to "楽天モバイル",
        "440-20" to "ソフトバンク",
        "441-00" to "ソフトバンク / WCP",
        "441-01" to "ソフトバンク",
        "440-50" to "KDDI / au",
        "440-51" to "KDDI / au",
        "440-52" to "KDDI / au",
        "440-53" to "KDDI / au",
        "440-54" to "KDDI / au",
        "440-70" to "KDDI / au",
        "440-71" to "KDDI / au",
        "440-72" to "KDDI / au",
        "440-73" to "KDDI / au",
        "440-74" to "KDDI / au",
        "440-75" to "KDDI / au",
        "440-76" to "KDDI / au",
        "440-07" to "KDDI / au",
        "440-08" to "KDDI / au"
    )

    fun formatPlmn(mcc: String?, mnc: String?): String? {
        val cleanMcc = mcc?.trim()?.takeIf { it.length == 3 && it.all(Char::isDigit) } ?: return null
        val cleanMnc = mnc?.trim()?.takeIf { it.length in 2..3 && it.all(Char::isDigit) } ?: return null
        return "$cleanMcc-$cleanMnc"
    }

    fun formatFromNumericOperator(operatorNumeric: String?): String? {
        val digits = operatorNumeric?.trim()?.filter(Char::isDigit) ?: return null
        if (digits.length !in 5..6) return null
        return "${digits.substring(0, 3)}-${digits.substring(3)}"
    }

    fun resolveCarrierHint(plmn: String?): String? {
        if (plmn.isNullOrBlank()) return null
        return JAPAN_PLMN_NAMES[plmn]
    }

    /**
     * LTE Timing Advance (1 step ≈ 78.12 m) から基地局までの概算距離文字列を返す。
     */
    fun formatTaApproxDistance(ta: Int): String {
        val meters = ta.coerceAtLeast(0) * 78.12
        return if (meters >= 1000.0) {
            String.format(Locale.US, "約 %.2f km", meters / 1000.0)
        } else {
            "約 ${meters.roundToInt()} m"
        }
    }
}
