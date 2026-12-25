// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.diagnostics

import android.content.Context
import android.os.Environment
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
 * Thread-safe structured diagnostics store with crash persistence
 * (surviving restart into the App Crashes tab) and 1-tap text report export.
 */
object AeroDiagnostics {
    private const val MAX_ENTRIES = 400
    private const val CRASH_FILE_NAME = "last-crash.log"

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
