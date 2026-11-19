package com.example

import com.example.core.HealthGuardLevel
import com.example.core.PermissionHealthGuard
import com.example.core.StorageAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionHealthGuardTest {

    private val plentyBytes = 2L * 1024L * 1024L * 1024L

    @Test
    fun `none storage mode is blocked`() {
        val report = PermissionHealthGuard.evaluate(
            storageMode = StorageAccess.Mode.NONE,
            isPartialMedia = false,
            availableBytes = plentyBytes,
            notificationsGranted = true
        )
        assertEquals(HealthGuardLevel.BLOCKED, report.level)
        assertFalse(report.isLowHeadroom)
    }

    @Test
    fun `low storage headroom triggers advisory`() {
        val report = PermissionHealthGuard.evaluate(
            storageMode = StorageAccess.Mode.FULL,
            isPartialMedia = false,
            availableBytes = 10L * 1024L * 1024L,
            notificationsGranted = true
        )
        assertEquals(HealthGuardLevel.ADVISORY, report.level)
        assertTrue(report.isLowHeadroom)
    }

    @Test
    fun `partial photo access triggers advisory even with media mode`() {
        val report = PermissionHealthGuard.evaluate(
            storageMode = StorageAccess.Mode.MEDIA_ONLY,
            isPartialMedia = true,
            availableBytes = plentyBytes,
            notificationsGranted = true
        )
        assertEquals(HealthGuardLevel.ADVISORY, report.level)
        assertTrue(report.isPartialMedia)
    }

    @Test
    fun `media only access triggers advisory`() {
        val report = PermissionHealthGuard.evaluate(
            storageMode = StorageAccess.Mode.MEDIA_ONLY,
            isPartialMedia = false,
            availableBytes = plentyBytes,
            notificationsGranted = true
        )
        assertEquals(HealthGuardLevel.ADVISORY, report.level)
    }

    @Test
    fun `full access with plenty of storage is ready`() {
        val report = PermissionHealthGuard.evaluate(
            storageMode = StorageAccess.Mode.FULL,
            isPartialMedia = false,
            availableBytes = plentyBytes,
            notificationsGranted = true
        )
        assertEquals(HealthGuardLevel.READY, report.level)
    }
}
