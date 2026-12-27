package com.example.ltesignalmonitor.data

/**
 * CSV インジェクション（数式実行）およびログ改行インジェクションを防ぐ共通サニタイザ。
 */
internal object CsvSanitizer {

    private val formulaTriggerChars = charArrayOf('=', '+', '-', '@', '\t', '\r')

    fun sanitizeInlineLogText(value: String): String {
        return value.replace('\r', ' ').replace('\n', ' ').trim()
    }

    /**
     * 文字列セル（キャリア名・ホスト名・エラー文等）を CSV 出力用に無害化してエスケープする。
     * 先頭が数式トリガー文字（=, +, -, @, Tab, CR）の場合はシングルクォートを付与する。
     */
    fun escapeTextCell(value: String): String {
        if (value.isEmpty()) return ""
        val singleLine = sanitizeInlineLogText(value)
        val trimmedLeading = singleLine.trimStart()
        val neutralized = if (trimmedLeading.isNotEmpty() && trimmedLeading[0] in formulaTriggerChars) {
            "'$singleLine"
        } else {
            singleLine
        }
        return escapeRawCell(neutralized)
    }

    fun escapeRawCell(value: String): String {
        if (value.isEmpty()) return ""
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
