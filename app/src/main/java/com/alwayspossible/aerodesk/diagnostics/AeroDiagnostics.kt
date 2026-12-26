// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Environment
import com.alwayspossible.aerodesk.privilege.PrivilegeKind
import com.alwayspossible.aerodesk.privilege.PrivilegeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

enum class LogCategory(val label: String) {
    ERRORS_ONLY("Errors Only"),
    WINE_BOX64("Wine / Box64"),
    X11_ENGINE("X11 Engine"),
    LINUX_DEV("Linux Dev"),
    PACK_MANAGER("Pack Manager"),
    APP_CRASHES("App Crashes")
}

enum class LogLevel {
    INFO,
    WARN,
    ERROR
}

enum class HealthStatus {
    OK,
    WARN,
    FAIL
}

data class DiagnosticLogEntry(
    val timestampMs: Long,
    val category: LogCategory,
    val level: LogLevel,
    val message: String
) {
    fun formatLine(): String {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMs))
        val tag = when (level) {
            LogLevel.INFO -> "I"
            LogLevel.WARN -> "W"
            LogLevel.ERROR -> "E"
        }
        return "$ts [$tag/${category.label}] $message"
    }
}

data class HealthCheckItem(
    val label: String,
    val status: HealthStatus,
    val detail: String
)

data class DiagnosticsSnapshot(
    val entries: List<DiagnosticLogEntry> = emptyList(),
    val healthItems: List<HealthCheckItem> = emptyList(),
    val hasRecentErrors: Boolean = false
)

/**
 * Thread-safe structured diagnostics store with Java & native crash persistence
 * (surviving restart into the App Crashes tab) and 1-tap text report export.
 */
object AeroDiagnostics {
    private const val MAX_ENTRIES = 450
    private const val CRASH_FILE_NAME = "last-crash.log"
    private const val PREFS_NAME = "aerodesk_diagnostics"
    private const val KEY_LAST_EXIT_TS = "last_recorded_exit_ts"
    private const val KEY_CLEARED_AT_TS = "logs_cleared_at_ts"

    private fun appLastUpdateTimeMs(context: Context): Long {
        return runCatching {
            val pi = context.applicationContext.packageManager.getPackageInfo(context.packageName, 0)
            pi.lastUpdateTime
        }.getOrDefault(0L)
    }

    private val _state = MutableStateFlow(DiagnosticsSnapshot())
    val state: StateFlow<DiagnosticsSnapshot> = _state.asStateFlow()

    private val crashHandlerInstalled = AtomicBoolean(false)
    @Volatile
    private var crashLogFile: File? = null

    fun installCrashHandler(context: Context) {
        val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
        crashLogFile = file
        // Load persisted crash from previous run (if any)
        if (file.exists() && file.length() > 0L) {
            val saved = runCatching { file.readText().trim() }.getOrDefault("")
            if (saved.isNotEmpty()) {
                saved.lineSequence().take(12).forEach { line ->
                    log(LogCategory.APP_CRASHES, LogLevel.ERROR, line)
                }
            }
        }
        if (crashHandlerInstalled.compareAndSet(false, true)) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                    val text = buildString {
                        appendLine("Crash at $ts on thread=${thread.name}")
                        appendLine("${throwable.javaClass.name}: ${throwable.message}")
                        throwable.stackTrace.take(8).forEach { el ->
                            appendLine("  at $el")
                        }
                    }
                    file.writeText(text)
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    /**
     * Queries Android 11+ ApplicationExitInfo so silent native crashes (SIGABRT/SIGSEGV/_exit)
     * from the previous run are surfaced straight into Diagnostics & Logs -> App Crashes.
     */
    fun collectHistoricalExitReasons(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val appCtx = context.applicationContext
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val appUpdatedMs = appLastUpdateTimeMs(appCtx)
            val clearedAtMs = prefs.getLong(KEY_CLEARED_AT_TS, 0L)
            val minTs = maxOf(prefs.getLong(KEY_LAST_EXIT_TS, 0L), appUpdatedMs, clearedAtMs)
            var newestTs = minTs

            val exits = am.getHistoricalProcessExitReasons(appCtx.packageName, 0, 5)
            for (info in exits) {
                val ts = info.timestamp
                if (ts <= minTs) continue
                if (ts > newestTs) newestTs = ts

                val isCrash = info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    info.reason == ApplicationExitInfo.REASON_CRASH ||
                    info.reason == ApplicationExitInfo.REASON_SIGNALED ||
                    info.reason == ApplicationExitInfo.REASON_ANR ||
                    info.reason == ApplicationExitInfo.REASON_EXIT_SELF && info.status != 0

                if (!isCrash) continue

                val fmtTs = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ts))
                val reasonLabel = when (info.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
                    ApplicationExitInfo.REASON_CRASH -> "CRASH"
                    ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
                    ApplicationExitInfo.REASON_ANR -> "ANR"
                    ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
                    else -> "REASON_${info.reason}"
                }
                val sigLabel = decodeSignalOrStatus(info.reason, info.status)
                val desc = info.description?.trim().orEmpty().ifEmpty { "(no description)" }

                logError(
                    LogCategory.APP_CRASHES,
                    "Previous process exit [$fmtTs] reason=$reasonLabel status=$sigLabel desc=$desc"
                )

                runCatching {
                    info.traceInputStream?.bufferedReader()?.use { br ->
                        br.lineSequence()
                            .filter { it.isNotBlank() }
                            .take(12)
                            .forEach { line ->
                                logError(LogCategory.APP_CRASHES, "  trace: ${line.take(200)}")
                            }
                    }
                }
            }
            if (newestTs > minTs) {
                prefs.edit().putLong(KEY_LAST_EXIT_TS, newestTs).apply()
            }
        }
    }

    fun ingestNativeLogFile(logFile: File, category: LogCategory, maxLines: Int = 40) {
        if (!logFile.exists() || !logFile.isFile || logFile.length() <= 0L) return
        runCatching {
            val lines = logFile.readLines().takeLast(maxLines)
            lines.forEach { line ->
                val lvl = when {
                    line.contains("FATAL", true) || line.contains("CRASH", true) ||
                        line.contains("ERROR", true) || line.contains("abort", true) -> LogLevel.ERROR
                    line.contains("WARN", true) -> LogLevel.WARN
                    else -> LogLevel.INFO
                }
                log(category, lvl, "[native] $line")
            }
        }
    }

    suspend fun captureRootCrashLogcat(context: Context, provider: PrivilegeProvider) {
        if (provider.kind != PrivilegeKind.ROOT_SU) return
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cutoffMs = maxOf(appLastUpdateTimeMs(context), prefs.getLong(KEY_CLEARED_AT_TS, 0L))
            val res = provider.exec("logcat -d -b crash -t 40 2>/dev/null || true", timeoutMs = 6_000L)
            val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            val parser = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
            val tsRegex = Regex("^(\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3})")

            val freshLines = mutableListOf<String>()
            var keepLine = true
            for (raw in res.stdout.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("--------- beginning")) continue
                val m = tsRegex.find(line)
                if (m != null) {
                    val parsedMs = runCatching { parser.parse("$year-${m.groupValues[1]}")?.time }.getOrNull()
                    keepLine = parsedMs == null || parsedMs >= cutoffMs
                }
                if (keepLine) freshLines.add(line)
            }
            if (freshLines.isNotEmpty()) {
                logWarn(LogCategory.APP_CRASHES, "--- logcat -b crash (since install/clear: ${freshLines.size} lines) ---")
                freshLines.takeLast(40).forEach { line ->
                    val lvl = if (line.contains("FATAL", true) || line.contains("SIG") || line.contains("Abort", true)) {
                        LogLevel.ERROR
                    } else LogLevel.WARN
                    log(LogCategory.APP_CRASHES, lvl, line.take(220))
                }
            }
        }
    }

    suspend fun clearAllLogs(context: Context, provider: PrivilegeProvider? = null) {
        clearLogs()
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putLong(KEY_CLEARED_AT_TS, System.currentTimeMillis())
                .putLong(KEY_LAST_EXIT_TS, System.currentTimeMillis())
                .apply()
        }
        runCatching {
            val nativeLog = File(File(context.applicationContext.filesDir, "logs"), "xlorie-native.log")
            if (nativeLog.exists()) nativeLog.writeText("")
        }
        if (provider != null && provider.kind == PrivilegeKind.ROOT_SU) {
            runCatching { provider.exec("logcat -b crash -c", timeoutMs = 4_000L) }
        }
    }

    private fun decodeSignalOrStatus(reason: Int, status: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            (reason == ApplicationExitInfo.REASON_CRASH_NATIVE || reason == ApplicationExitInfo.REASON_SIGNALED)
        ) {
            return when (status) {
                6 -> "SIGABRT (6)"
                9 -> "SIGKILL (9)"
                11 -> "SIGSEGV (11)"
                7 -> "SIGBUS (7)"
                4 -> "SIGILL (4)"
                8 -> "SIGFPE (8)"
                13 -> "SIGPIPE (13)"
                15 -> "SIGTERM (15)"
                else -> "signal/status=$status"
            }
        }
        return when (status) {
            134 -> "134 (SIGABRT/_exit)"
            139 -> "139 (SIGSEGV/_exit)"
            137 -> "137 (SIGKILL)"
            else -> "$status"
        }
    }

    fun log(category: LogCategory, level: LogLevel, message: String) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        val entry = DiagnosticLogEntry(
            timestampMs = System.currentTimeMillis(),
            category = category,
            level = level,
            message = clean
        )
        _state.update { current ->
            val next = (current.entries + entry).takeLast(MAX_ENTRIES)
            current.copy(
                entries = next,
                hasRecentErrors = next.any { it.level == LogLevel.ERROR }
            )
        }
    }

    fun logInfo(category: LogCategory, message: String) = log(category, LogLevel.INFO, message)
    fun logWarn(category: LogCategory, message: String) = log(category, LogLevel.WARN, message)
    fun logError(category: LogCategory, message: String) = log(category, LogLevel.ERROR, message)

    fun updateHealthItems(items: List<HealthCheckItem>) {
        _state.update { current ->
            val hasErr = current.entries.any { it.level == LogLevel.ERROR } ||
                items.any { it.status == HealthStatus.FAIL }
            current.copy(healthItems = items, hasRecentErrors = hasErr)
        }
    }

    fun clearLogs() {
        runCatching { crashLogFile?.delete() }
        _state.update { current ->
            current.copy(
                entries = emptyList(),
                hasRecentErrors = current.healthItems.any { it.status == HealthStatus.FAIL }
            )
        }
    }

    fun filteredEntries(category: LogCategory): List<DiagnosticLogEntry> {
        val all = _state.value.entries
        return when (category) {
            LogCategory.ERRORS_ONLY -> all.filter { it.level == LogLevel.ERROR || it.level == LogLevel.WARN }
            else -> all.filter { it.category == category }
        }
    }

    fun buildPlainTextReport(): String {
        val snap = _state.value
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine("AeroDesk Diagnostics Report ($ts)")
            appendLine("Powered by Always Possible")
            appendLine("==========================================")
            appendLine("[HEALTH SUMMARY]")
            snap.healthItems.forEach { item ->
                appendLine("  [${item.status.name}] ${item.label}: ${item.detail}")
            }
            appendLine()
            appendLine("[RECENT ERRORS & WARNINGS]")
            val errs = snap.entries.filter { it.level == LogLevel.ERROR || it.level == LogLevel.WARN }.takeLast(40)
            if (errs.isEmpty()) {
                appendLine("  (none)")
            } else {
                errs.forEach { appendLine("  ${it.formatLine()}") }
            }
            appendLine()
            appendLine("[WINE / BOX64 (LAST 60)]")
            val wineLines = snap.entries.filter { it.category == LogCategory.WINE_BOX64 }.takeLast(60)
            if (wineLines.isEmpty()) {
                appendLine("  (none)")
            } else {
                wineLines.forEach { appendLine("  ${it.formatLine()}") }
            }
            appendLine()
            appendLine("[X11 ENGINE (LAST 60)]")
            val x11Lines = snap.entries.filter { it.category == LogCategory.X11_ENGINE }.takeLast(60)
            if (x11Lines.isEmpty()) {
                appendLine("  (none)")
            } else {
                x11Lines.forEach { appendLine("  ${it.formatLine()}") }
            }
            appendLine()
            appendLine("[ALL LOGS (LAST 80)]")
            snap.entries.takeLast(80).forEach { appendLine("  ${it.formatLine()}") }
        }
    }

    fun saveReportToDownloads(context: Context): Result<File> = runCatching {
        val report = buildPlainTextReport()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = "aerodesk-diagnostics-$stamp.txt"
        val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AeroDesk")
        val targetDir = if (runCatching { publicDir.mkdirs(); publicDir.canWrite() }.getOrDefault(false)) {
            publicDir
        } else {
            File(context.filesDir, "desktop-fs/Downloads").apply { mkdirs() }
        }
        val out = File(targetDir, name)
        out.writeText(report)
        out
    }
}
