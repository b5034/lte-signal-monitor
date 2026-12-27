package com.example.ltesignalmonitor.data

import android.content.Context
import android.net.Uri
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.PingSample
import com.example.ltesignalmonitor.model.SavedLogFile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 4G/5G 電波測定ログおよび Ping ログのアプリ内 CSV ファイル保存・読込・SAF エクスポート管理。
 */
class LogFileRepository(private val context: Context) {

    private val logsDir: File
        get() = File(context.filesDir, LOGS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun saveSignalLog(samples: List<LteSignalSnapshot>): SavedLogFile? {
        if (samples.isEmpty()) return null
        val fileName = resolveUniqueFileName(SIGNAL_PREFIX, System.currentTimeMillis())
        val csv = SignalLogFormatter.formatCsv(samples)
        return writeLogFile(fileName = fileName, content = csv, rowCount = samples.size, isPing = false)
    }

    fun savePingLog(samples: List<PingSample>): SavedLogFile? {
        if (samples.isEmpty()) return null
        val fileName = resolveUniqueFileName(PING_PREFIX, System.currentTimeMillis())
        val csv = PingLogFormatter.formatCsv(samples)
        return writeLogFile(fileName = fileName, content = csv, rowCount = samples.size, isPing = true)
    }

    fun listSavedLogs(prefix: String? = null): List<SavedLogFile> {
        val dir = logsDir
        val files = dir.listFiles { file ->
            file.isFile &&
                file.name.endsWith(".csv") &&
                (prefix == null || file.name.startsWith(prefix))
        } ?: return emptyList()

        return files
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val lineCount = runCatching {
                    file.bufferedReader().useLines { lines ->
                        (lines.count() - 1).coerceAtLeast(0)
                    }
                }.getOrDefault(0)
                SavedLogFile(
                    fileName = file.name,
                    lastModifiedMillis = file.lastModified(),
                    sizeBytes = file.length(),
                    rowCount = lineCount,
                    isPingLog = file.name.startsWith(PING_PREFIX)
                )
            }
    }

    fun readLogText(fileName: String): String? {
        val target = resolveSafeFile(fileName) ?: return null
        if (!target.exists() || !target.isFile) return null
        return runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun deleteLog(fileName: String): Boolean {
        val target = resolveSafeFile(fileName) ?: return false
        return runCatching { target.exists() && target.delete() }.getOrDefault(false)
    }

    fun writeTextToUri(uri: Uri, content: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } != null
        }.getOrDefault(false)
    }

    private fun writeLogFile(
        fileName: String,
        content: String,
        rowCount: Int,
        isPing: Boolean
    ): SavedLogFile? {
        val file = resolveSafeFile(fileName) ?: return null
        return runCatching {
            file.writeText(content, Charsets.UTF_8)
            SavedLogFile(
                fileName = file.name,
                lastModifiedMillis = file.lastModified(),
                sizeBytes = file.length(),
                rowCount = rowCount,
                isPingLog = isPing
            )
        }.getOrNull()
    }

    private fun resolveUniqueFileName(prefix: String, timestampMillis: Long): String {
        val base = buildLogFileName(prefix, timestampMillis).removeSuffix(".csv")
        var candidate = "$base.csv"
        var index = 1
        while (File(logsDir, candidate).exists()) {
            candidate = "${base}_$index.csv"
            index++
        }
        return candidate
    }

    private fun resolveSafeFile(fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        return File(logsDir, fileName)
    }

    companion object {
        private const val LOGS_DIR_NAME = "logs"
        const val SIGNAL_PREFIX = "signal_"
        const val PING_PREFIX = "ping_"

        fun buildLogFileName(prefix: String, timestampMillis: Long): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
            return "${prefix}${stamp}.csv"
        }
    }
}
