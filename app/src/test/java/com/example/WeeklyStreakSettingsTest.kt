package com.example

import com.example.data.settings.AppSettings
import com.example.data.settings.DEFAULT_HOME_TOOL_ORDER
import com.example.data.settings.SettingsRepository
import com.example.data.settings.isNightScheduleActive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyStreakSettingsTest {

    @Test
    fun streakDigestAndHomeToolPreferencesRoundTripCorrectly() {
        val customOrder = listOf(
            "compressor",
            "duplicates",
            "photo_audit",
            "junk",
            "apk_inspector",
            "social_cleaner",
            "storage",
            "recycle_bin",
            "quick_folders",
            "file_explorer",
            "smart_rules"
        )
        val settings = AppSettings(
            weeklyDigestEnabled = false,
            cleanupStreakWeeks = 4,
            bestStreakWeeks = 9,
            lastDigestWeekIndex = 2945L,
            homeToolOrder = customOrder,
            hiddenHomeTools = setOf("social_cleaner", "quick_folders")
        )

        val encoded = SettingsRepository.encode(settings)
        val decoded = SettingsRepository.decode(encoded)

        assertEquals(settings.weeklyDigestEnabled, decoded.weeklyDigestEnabled)
        assertEquals(4, decoded.cleanupStreakWeeks)
        assertEquals(9, decoded.bestStreakWeeks)
        assertEquals(2945L, decoded.lastDigestWeekIndex)
        assertEquals(customOrder, decoded.homeToolOrder)
        assertEquals(setOf("social_cleaner", "quick_folders"), decoded.hiddenHomeTools)
    }

    @Test
    fun normalizeToolOrderDeduplicatesAndAppendsMissingDefaults() {
        val normalized = SettingsRepository.normalizeToolOrder(
            listOf("compressor", "unknown_tool", "compressor", "storage")
        )
        assertEquals("compressor", normalized[0])
        assertEquals("storage", normalized[1])
        assertEquals(DEFAULT_HOME_TOOL_ORDER.size, normalized.size)
        assertTrue(normalized.containsAll(DEFAULT_HOME_TOOL_ORDER))
    }

    @Test
    fun nightScheduleHandlesOvernightWrapAndDaytimeRanges() {
        assertTrue(isNightScheduleActive(hourOfDay = 23, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 4, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 13, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 10, startHour = 8, endHour = 8))
    }
}
