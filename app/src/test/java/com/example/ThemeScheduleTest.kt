package com.example

import com.example.data.settings.FontScalePreset
import com.example.data.settings.ThemeMode
import com.example.data.settings.isNightScheduleActive
import com.example.ui.theme.resolveIsDarkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeScheduleTest {

    @Test
    fun `isNightScheduleActive handles wraparound night hours cleanly`() {
        assertTrue(isNightScheduleActive(hourOfDay = 20, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 23, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 0, startHour = 20, endHour = 7))
        assertTrue(isNightScheduleActive(hourOfDay = 6, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 7, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 14, startHour = 20, endHour = 7))
        assertFalse(isNightScheduleActive(hourOfDay = 19, startHour = 20, endHour = 7))
    }

    @Test
    fun `isNightScheduleActive handles same-day range and degenerate equal hours`() {
        assertTrue(isNightScheduleActive(hourOfDay = 10, startHour = 9, endHour = 17))
        assertFalse(isNightScheduleActive(hourOfDay = 17, startHour = 9, endHour = 17))
        assertFalse(isNightScheduleActive(hourOfDay = 12, startHour = 20, endHour = 20))
    }

    @Test
    fun `resolveIsDarkTheme respects Battery Saver override and theme modes`() {
        // Battery Saver forces dark when enabled
        assertTrue(
            resolveIsDarkTheme(
                mode = ThemeMode.LIGHT,
                systemDark = false,
                nightScheduleActive = false,
                autoDarkOnBatterySaver = true,
                isPowerSaveMode = true
            )
        )

        // When Battery Saver override is off, Light stays Light
        assertFalse(
            resolveIsDarkTheme(
                mode = ThemeMode.LIGHT,
                systemDark = true,
                nightScheduleActive = true,
                autoDarkOnBatterySaver = false,
                isPowerSaveMode = true
            )
        )

        // Schedule mode tracks night window
        assertTrue(
            resolveIsDarkTheme(
                mode = ThemeMode.SCHEDULE,
                systemDark = false,
                nightScheduleActive = true,
                autoDarkOnBatterySaver = false,
                isPowerSaveMode = false
            )
        )
        assertFalse(
            resolveIsDarkTheme(
                mode = ThemeMode.SCHEDULE,
                systemDark = true,
                nightScheduleActive = false,
                autoDarkOnBatterySaver = false,
                isPowerSaveMode = false
            )
        )

        // System mode mirrors system flag
        assertTrue(
            resolveIsDarkTheme(
                mode = ThemeMode.SYSTEM,
                systemDark = true,
                nightScheduleActive = false,
                autoDarkOnBatterySaver = false,
                isPowerSaveMode = false
            )
        )
    }

    @Test
    fun `font scale presets stay within readable bounds`() {
        assertEquals(0.92f, FontScalePreset.COMPACT.scale, 0.001f)
        assertEquals(1.0f, FontScalePreset.STANDARD.scale, 0.001f)
        assertEquals(1.12f, FontScalePreset.LARGE.scale, 0.001f)
    }
}
