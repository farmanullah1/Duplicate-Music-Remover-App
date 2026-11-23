package com.example

import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.settings.isNightScheduleActive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsGoalAndRuleTest {

    @Test
    fun goalStreakAndAutoCleanDaysRoundTripViaJson() {
        val settings = AppSettings(
            autoCleanOldApksDays = 14,
            autoCleanQuickFoldersDays = 90,
            storageSavingsGoalBytes = 5_000_000_000L,
            weeklyGoalProgressBytes = 1_750_000_000L,
            weeklyGoalWeekIndex = 2945L,
            cleanupStreakWeeks = 4
        )

        val decoded = SettingsRepository.decode(SettingsRepository.encode(settings))

        assertEquals(14, decoded.autoCleanOldApksDays)
        assertEquals(90, decoded.autoCleanQuickFoldersDays)
        assertEquals(5_000_000_000L, decoded.storageSavingsGoalBytes)
        assertEquals(1_750_000_000L, decoded.weeklyGoalProgressBytes)
        assertEquals(2945L, decoded.weeklyGoalWeekIndex)
        assertEquals(4, decoded.cleanupStreakWeeks)
    }

    @Test
    fun nightScheduleHandlesOvernightDaytimeAndEqualBounds() {
        // Overnight schedule: 20:00 -> 07:00
        assertTrue(isNightScheduleActive(hourOfDay = 20, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 23, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 0, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 6, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 7, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 14, startHour = 20, endHour = 7))

        // Same-day range: 09:00 -> 17:00
        assertTrue(isNightScheduleActive(hourOfDay = 12, startHour = 9, endHour = 17))
        assertFalse(isNightScheduleActive(hourOfDay = 17, startHour = 9, endHour = 17))
        assertFalse(isNightScheduleActive(hourOfDay = 8, startHour = 9, endHour = 17))

        // Degenerate range: start == end is never active
        assertFalse(isNightScheduleActive(hourOfDay = 20, startHour = 20, endHour = 20))
    }
}
