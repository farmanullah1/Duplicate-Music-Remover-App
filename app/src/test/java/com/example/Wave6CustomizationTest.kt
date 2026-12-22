package com.example

import android.app.Application
import com.example.core.Formatters
import com.example.data.db.SmartRuleEntity
import com.example.data.settings.AppSettings
import com.example.data.settings.CornerStylePreset
import com.example.data.settings.CustomizationDefaults
import com.example.data.settings.GlassSurfacePreset
import com.example.data.settings.HapticStrength
import com.example.data.settings.ListDensityPreset
import com.example.data.settings.SettingsBackupJsonCodec
import com.example.data.settings.SettingsBackupParseResult
import com.example.data.settings.SettingsRepository
import com.example.ui.theme.CustomAccentColorMath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave6CustomizationTest {

    @After
    fun tearDown() {
        Formatters.useBinaryUnits = false
    }

    @Test
    fun formatBytes_respectsDecimalAndBinaryModes() {
        assertEquals("0 B", Formatters.formatBytes(0L, binary = false))
        assertEquals("0 B", Formatters.formatBytes(0L, binary = true))
        assertEquals("1.00 GB", Formatters.formatBytes(1_000_000_000L, binary = false))
        assertEquals("954 MiB", Formatters.formatBytes(1_000_000_000L, binary = true))
        assertEquals("1.00 KiB", Formatters.formatBytes(1024L, binary = true))
        assertEquals("1.00 KB", Formatters.formatBytes(1000L, binary = false))

        Formatters.useBinaryUnits = true
        assertEquals("1.00 KiB", Formatters.formatBytes(1024L))
        Formatters.useBinaryUnits = false
        assertEquals("1.00 KB", Formatters.formatBytes(1000L))
    }

    @Test
    fun customAccentColorMath_hsvRoundTripAndContrastChecks() {
        val sampleColors = listOf(0xFF0EA5E9L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFF7C3AEDL)
        sampleColors.forEach { argb ->
            val (h, s, v) = CustomAccentColorMath.argbToHsv(argb)
            val reconstructed = CustomAccentColorMath.hsvToArgb(h, s, v)
            val origR = ((argb shr 16) and 0xFF).toInt()
            val origG = ((argb shr 8) and 0xFF).toInt()
            val origB = (argb and 0xFF).toInt()
            val recR = ((reconstructed shr 16) and 0xFF).toInt()
            val recG = ((reconstructed shr 8) and 0xFF).toInt()
            val recB = (reconstructed and 0xFF).toInt()
            assertTrue("R drift too high for ${CustomAccentColorMath.formatHex(argb)}", kotlin.math.abs(origR - recR) <= 2)
            assertTrue("G drift too high for ${CustomAccentColorMath.formatHex(argb)}", kotlin.math.abs(origG - recG) <= 2)
            assertTrue("B drift too high for ${CustomAccentColorMath.formatHex(argb)}", kotlin.math.abs(origB - recB) <= 2)

            val onColor = CustomAccentColorMath.bestOnColorArgb(argb)
            val ratio = CustomAccentColorMath.contrastRatio(argb, onColor)
            assertTrue("Expected readable contrast >= 4.5 for ${CustomAccentColorMath.formatHex(argb)}, got $ratio", ratio >= 4.5)
        }
        assertEquals("#0EA5E9", CustomAccentColorMath.formatHex(0xFF0EA5E9L))
    }

    @Test
    fun customizationDefaults_normalizeAndEvaluateOvernightQuietHours() {
        val normalizedCards = CustomizationDefaults.normalizeHomeCardOrder(
            listOf(CustomizationDefaults.CARD_INSIGHTS, "unknown_card", CustomizationDefaults.CARD_INSIGHTS, CustomizationDefaults.CARD_HERO)
        )
        assertEquals(CustomizationDefaults.DEFAULT_HOME_CARD_ORDER.size, normalizedCards.size)
        assertEquals(CustomizationDefaults.CARD_INSIGHTS, normalizedCards[0])
        assertEquals(CustomizationDefaults.CARD_HERO, normalizedCards[1])
        assertTrue(normalizedCards.containsAll(CustomizationDefaults.DEFAULT_HOME_CARD_ORDER))

        assertEquals("clean_hub", CustomizationDefaults.normalizeStartTabRoute("clean_hub"))
        assertEquals("home", CustomizationDefaults.normalizeStartTabRoute("bogus_route"))
        assertEquals("home", CustomizationDefaults.normalizeStartTabRoute(null))

        assertEquals(30, CustomizationDefaults.normalizeVaultAutoLockSeconds(30))
        assertEquals(-1, CustomizationDefaults.normalizeVaultAutoLockSeconds(-1))
        assertEquals(120, CustomizationDefaults.normalizeVaultAutoLockSeconds(999))

        assertTrue(CustomizationDefaults.isQuietHourActive(23, startHour = 22, endHour = 7))
        assertTrue(CustomizationDefaults.isQuietHourActive(0, startHour = 22, endHour = 7))
        assertTrue(CustomizationDefaults.isQuietHourActive(6, startHour = 22, endHour = 7))
        assertFalse(CustomizationDefaults.isQuietHourActive(7, startHour = 22, endHour = 7))
        assertFalse(CustomizationDefaults.isQuietHourActive(14, startHour = 22, endHour = 7))

        val quietSettings = AppSettings(quietHoursEnabled = true, quietStartHour = 22, quietEndHour = 7)
        assertTrue(CustomizationDefaults.isNotificationSuppressedByQuietHours(quietSettings, hourOfDay = 23))
        assertFalse(CustomizationDefaults.isNotificationSuppressedByQuietHours(quietSettings, hourOfDay = 12))
        assertFalse(CustomizationDefaults.isNotificationSuppressedByQuietHours(quietSettings.copy(quietHoursEnabled = false), hourOfDay = 23))
    }

    @Test
    fun settingsRepository_encodeDecodeRoundTripsAllWave6Fields() {
        val original = AppSettings(
            glassSurfacePreset = GlassSurfacePreset.FROSTED,
            cornerStylePreset = CornerStylePreset.SOFT,
            listDensityPreset = ListDensityPreset.COMPACT,
            customAccentHex = 0xFF7C3AEDL,
            startTabRoute = "storage",
            homeCardOrder = listOf(
                CustomizationDefaults.CARD_INSIGHTS,
                CustomizationDefaults.CARD_QUICK_TOOLS,
                CustomizationDefaults.CARD_HERO,
                CustomizationDefaults.CARD_CATEGORIES,
                CustomizationDefaults.CARD_ALERTS
            ),
            hiddenHomeCards = setOf(CustomizationDefaults.CARD_ALERTS),
            quietHoursEnabled = true,
            quietStartHour = 23,
            quietEndHour = 6,
            alertLowSpaceEnabled = false,
            alertBloatSpikeEnabled = false,
            weeklyDigestEnabled = false,
            alertVaultBackupEnabled = false,
            vaultAutoLockSeconds = 300,
            useBinaryByteUnits = true,
            hapticStrength = HapticStrength.STRONG,
            haptics = true
        )

        val decoded = SettingsRepository.decode(SettingsRepository.encode(original))
        assertEquals(GlassSurfacePreset.FROSTED, decoded.glassSurfacePreset)
        assertEquals(CornerStylePreset.SOFT, decoded.cornerStylePreset)
        assertEquals(ListDensityPreset.COMPACT, decoded.listDensityPreset)
        assertEquals(0xFF7C3AEDL, decoded.customAccentHex)
        assertEquals("storage", decoded.startTabRoute)
        assertEquals(original.homeCardOrder, decoded.homeCardOrder)
        assertEquals(setOf(CustomizationDefaults.CARD_ALERTS), decoded.hiddenHomeCards)
        assertTrue(decoded.quietHoursEnabled)
        assertEquals(23, decoded.quietStartHour)
        assertEquals(6, decoded.quietEndHour)
        assertFalse(decoded.alertLowSpaceEnabled)
        assertFalse(decoded.alertBloatSpikeEnabled)
        assertFalse(decoded.weeklyDigestEnabled)
        assertFalse(decoded.alertVaultBackupEnabled)
        assertEquals(300, decoded.vaultAutoLockSeconds)
        assertTrue(decoded.useBinaryByteUnits)
        assertEquals(HapticStrength.STRONG, decoded.hapticStrength)
    }

    @Test
    fun settingsBackupJsonCodec_excludesSecretsAndPreservesLocalSecretsOnImport() {
        val sourceSettings = AppSettings(
            glassSurfacePreset = GlassSurfacePreset.SOLID,
            cornerStylePreset = CornerStylePreset.SHARP,
            listDensityPreset = ListDensityPreset.SPACIOUS,
            customAccentHex = 0xFF10B981L,
            startTabRoute = "duplicates",
            useBinaryByteUnits = true,
            hapticStrength = HapticStrength.LIGHT,
            vaultDisguiseEnabled = true,
            vaultPinHash = "SECRET_SOURCE_HASH",
            vaultPinSalt = "SECRET_SOURCE_SALT",
            vaultDecoyPinHash = "SECRET_DECOY_HASH",
            vaultDecoyPinSalt = "SECRET_DECOY_SALT",
            cloudAiEnabled = true,
            cloudAiConsentGrantedAtMs = 123456789L
        )
        val rules = listOf(
            SmartRuleEntity(
                name = "Old Downloads",
                sourceType = "DOWNLOADS",
                minAgeDays = 60,
                minSizeMb = 50,
                nameContains = "installer",
                actionType = "RECYCLE_BIN",
                enabled = true,
                includeInAutoClean = false,
                createdAtMs = 1L
            )
        )

        val json = SettingsBackupJsonCodec.exportJson(sourceSettings, rules, exportedAtMs = 999L)
        assertFalse(json.contains("SECRET_SOURCE_HASH"))
        assertFalse(json.contains("SECRET_SOURCE_SALT"))
        assertFalse(json.contains("SECRET_DECOY_HASH"))
        assertFalse(json.contains("SECRET_DECOY_SALT"))
        assertFalse(json.contains("cloudAiEnabled"))

        val targetDeviceSettings = AppSettings(
            vaultDisguiseEnabled = true,
            vaultPinHash = "LOCAL_DEVICE_HASH",
            vaultPinSalt = "LOCAL_DEVICE_SALT",
            vaultDecoyPinHash = "LOCAL_DECOY_HASH",
            vaultDecoyPinSalt = "LOCAL_DECOY_SALT",
            cloudAiEnabled = false,
            cloudAiConsentGrantedAtMs = 0L
        )

        val parsed = SettingsBackupJsonCodec.parseBackup(json, targetDeviceSettings)
        assertTrue(parsed is SettingsBackupParseResult.Valid)
        val valid = parsed as SettingsBackupParseResult.Valid
        assertEquals(GlassSurfacePreset.SOLID, valid.bundle.settings.glassSurfacePreset)
        assertEquals(CornerStylePreset.SHARP, valid.bundle.settings.cornerStylePreset)
        assertEquals(ListDensityPreset.SPACIOUS, valid.bundle.settings.listDensityPreset)
        assertEquals(0xFF10B981L, valid.bundle.settings.customAccentHex)
        assertEquals("duplicates", valid.bundle.settings.startTabRoute)
        assertTrue(valid.bundle.settings.useBinaryByteUnits)
        assertEquals(HapticStrength.LIGHT, valid.bundle.settings.hapticStrength)
        // Local secrets stay untouched
        assertEquals("LOCAL_DEVICE_HASH", valid.bundle.settings.vaultPinHash)
        assertEquals("LOCAL_DEVICE_SALT", valid.bundle.settings.vaultPinSalt)
        assertEquals("LOCAL_DECOY_HASH", valid.bundle.settings.vaultDecoyPinHash)
        assertEquals("LOCAL_DECOY_SALT", valid.bundle.settings.vaultDecoyPinSalt)
        assertFalse(valid.bundle.settings.cloudAiEnabled)
        assertEquals(1, valid.bundle.smartRules.size)
        assertEquals("Old Downloads", valid.bundle.smartRules[0].name)

        // Reject invalid inputs cleanly
        assertTrue(SettingsBackupJsonCodec.parseBackup("", targetDeviceSettings) is SettingsBackupParseResult.Invalid)
        assertTrue(SettingsBackupJsonCodec.parseBackup("{not valid json", targetDeviceSettings) is SettingsBackupParseResult.Invalid)
        assertTrue(
            SettingsBackupJsonCodec.parseBackup("""{"version":99,"settings":{}}""", targetDeviceSettings)
                is SettingsBackupParseResult.Invalid
        )
    }

    @Test
    fun wave6FormatStrings_resolveCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        assertTrue(ctx.getString(R.string.custom_accent_contrast_summary, 4.8f, 6.2f).contains("4.8"))
        assertTrue(ctx.getString(R.string.custom_quiet_window_label, 22, 7).contains("22:00"))
        assertTrue(ctx.getString(R.string.custom_byte_units_sample, "953.7 MiB").contains("953.7 MiB"))
        assertTrue(ctx.getString(R.string.custom_backup_import_body, 12, 3).contains("12"))
        assertTrue(ctx.getString(R.string.custom_backup_export_ok, 4).contains("4"))
    }
}
