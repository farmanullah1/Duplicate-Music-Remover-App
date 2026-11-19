package com.example.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticsSubsystem(val label: String) {
    SCAN("Scan"),
    TRASH("Recycle Bin"),
    VAULT("Private Vault"),
    COMPRESS("Compressor"),
    STORAGE("Storage"),
    INTENT("File Actions"),
    WORKER("Background"),
    PERMISSIONS("Permissions")
}

enum class DiagnosticsSeverity { INFO, WARNING, ERROR }

data class DiagnosticsEntry(
    val id: Long,
    val timestampMs: Long,
    val subsystem: DiagnosticsSubsystem,
    val severity: DiagnosticsSeverity,
    val message: String,
    val detail: String? = null
)

data class UiError(
    val subsystem: DiagnosticsSubsystem,
    val title: String,
    val message: String,
    val detail: String? = null,
    val canRetry: Boolean = false
)

/**
 * Thread-safe local ring-buffered diagnostics logger backed by filesDir/diagnostics.log.
 * Captures recoverable operational errors and warnings so nothing fails silently.
 */
class DiagnosticsLogger(private val logDir: File) {

    private val lock = Any()
    private val maxEntries = 120
    private val maxFileBytes = 150_000L
    private var seq = System.currentTimeMillis()
    private val entriesList = ArrayDeque<DiagnosticsEntry>()

    private val _entries = MutableStateFlow<List<DiagnosticsEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticsEntry>> = _entries.asStateFlow()

    private val logFile: File
        get() = File(logDir, "diagnostics.log")

    init {
        loadFromDisk()
    }

    fun logInfo(subsystem: DiagnosticsSubsystem, message: String, detail: String? = null) =
        record(subsystem, DiagnosticsSeverity.INFO, message, detail)

    fun logWarning(subsystem: DiagnosticsSubsystem, message: String, detail: String? = null) =
        record(subsystem, DiagnosticsSeverity.WARNING, message, detail)

    fun logError(
        subsystem: DiagnosticsSubsystem,
        message: String,
        throwable: Throwable? = null,
        detail: String? = throwable?.localizedMessage ?: throwable?.javaClass?.simpleName
    ): UiError {
        record(subsystem, DiagnosticsSeverity.ERROR, message, detail)
        return UiError(
            subsystem = subsystem,
            title = "${subsystem.label} Issue",
            message = message,
            detail = detail,
            canRetry = true
        )
    }

    fun record(
        subsystem: DiagnosticsSubsystem,
        severity: DiagnosticsSeverity,
        message: String,
        detail: String? = null
    ) {
        synchronized(lock) {
            val entry = DiagnosticsEntry(
                id = ++seq,
                timestampMs = System.currentTimeMillis(),
                subsystem = subsystem,
                severity = severity,
                message = message,
                detail = detail?.takeIf { it.isNotBlank() }
            )
            entriesList.addFirst(entry)
            while (entriesList.size > maxEntries) {
                entriesList.removeLast()
            }
            _entries.value = entriesList.toList()
            appendToDisk(entry)
        }
    }

    fun clear() {
        synchronized(lock) {
            entriesList.clear()
            _entries.value = emptyList()
            runCatching {
                if (logFile.exists()) logFile.writeText("")
            }
        }
    }

    fun exportText(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val snapshot = synchronized(lock) { entriesList.toList() }
        if (snapshot.isEmpty()) return "Safai Diagnostics Log — No issues recorded."
        return buildString {
            appendLine("Safai Diagnostics Log (${snapshot.size} entries)")
            appendLine("=".repeat(44))
            snapshot.forEach { e ->
                val ts = fmt.format(Date(e.timestampMs))
                append("[$ts] [${e.severity.name}] [${e.subsystem.label}] ${e.message}")
                if (!e.detail.isNullOrBlank()) {
                    append(" — ${e.detail}")
                }
                appendLine()
            }
        }
    }

    private fun appendToDisk(entry: DiagnosticsEntry) {
        runCatching {
            if (!logDir.exists()) logDir.mkdirs()
            val f = logFile
            if (f.exists() && f.length() > maxFileBytes) {
                val tail = f.readLines().takeLast(60).joinToString("\n")
                f.writeText(if (tail.isBlank()) "" else "$tail\n")
            }
            val safeMsg = entry.message.replace('\n', ' ').replace('|', '/')
            val safeDetail = (entry.detail ?: "").replace('\n', ' ').replace('|', '/')
            f.appendText("${entry.timestampMs}|${entry.subsystem.name}|${entry.severity.name}|$safeMsg|$safeDetail\n")
        }
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            val f = logFile
            if (!f.exists()) return
            runCatching {
                val lines = f.readLines().takeLast(maxEntries)
                for (line in lines.asReversed()) {
                    val parts = line.split('|', limit = 5)
                    if (parts.size >= 4) {
                        val ts = parts[0].toLongOrNull() ?: continue
                        val sub = runCatching { DiagnosticsSubsystem.valueOf(parts[1]) }.getOrDefault(DiagnosticsSubsystem.STORAGE)
                        val sev = runCatching { DiagnosticsSeverity.valueOf(parts[2]) }.getOrDefault(DiagnosticsSeverity.INFO)
                        val msg = parts[3]
                        val det = parts.getOrNull(4)?.takeIf { it.isNotBlank() }
                        entriesList.addLast(
                            DiagnosticsEntry(
                                id = ++seq,
                                timestampMs = ts,
                                subsystem = sub,
                                severity = sev,
                                message = msg,
                                detail = det
                            )
                        )
                    }
                }
                _entries.value = entriesList.toList()
            }
        }
    }
}
