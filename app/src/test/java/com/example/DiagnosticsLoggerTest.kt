package com.example

import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSeverity
import com.example.core.DiagnosticsSubsystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiagnosticsLoggerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `logError returns UiError and records entry to disk`() {
        val dir = tempFolder.newFolder("diag1")
        val logger = DiagnosticsLogger(dir)

        val err = logger.logError(
            subsystem = DiagnosticsSubsystem.SCAN,
            message = "Scan failed unexpectedly",
            throwable = IllegalStateException("IO timeout")
        )

        assertEquals(DiagnosticsSubsystem.SCAN, err.subsystem)
        assertEquals("Scan failed unexpectedly", err.message)
        assertEquals("IO timeout", err.detail)
        assertTrue(err.canRetry)

        val recorded = logger.entries.value
        assertEquals(1, recorded.size)
        assertEquals(DiagnosticsSeverity.ERROR, recorded.first().severity)
        assertTrue(logger.exportText().contains("Scan failed unexpectedly"))

        // Reloading from disk preserves persisted entries
        val reloaded = DiagnosticsLogger(dir)
        assertEquals(1, reloaded.entries.value.size)
        assertEquals("Scan failed unexpectedly", reloaded.entries.value.first().message)
    }

    @Test
    fun `ring buffer caps at 120 entries and clear wipes disk log`() {
        val dir = tempFolder.newFolder("diag2")
        val logger = DiagnosticsLogger(dir)

        repeat(140) { idx ->
            logger.logWarning(DiagnosticsSubsystem.STORAGE, "Event #$idx")
        }

        val list = logger.entries.value
        assertEquals(120, list.size)
        assertEquals("Event #139", list.first().message)

        logger.clear()
        assertTrue(logger.entries.value.isEmpty())
        assertTrue(logger.exportText().contains("No issues recorded"))

        val reloaded = DiagnosticsLogger(dir)
        assertTrue(reloaded.entries.value.isEmpty())
    }
}
