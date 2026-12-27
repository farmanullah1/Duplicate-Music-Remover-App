package com.example.data.settings

/**
 * Controls the translucency and backdrop softness of Safai's glass surfaces.
 */
enum class GlassSurfacePreset(val label: String, val alphaDelta: Float, val allowBlur: Boolean) {
    FROSTED("Frosted", -0.10f, true),
    BALANCED("Balanced", 0.0f, true),
    SOLID("Solid", 0.18f, false)
}

/**
 * Controls corner roundness multiplier across cards, sheets, and inset containers.
 */
enum class CornerStylePreset(val label: String, val radiusScale: Float) {
    SHARP("Sharp", 0.55f),
    STANDARD("Standard", 1.0f),
    SOFT("Soft", 1.32f)
}

/**
 * Controls global spacing density across lists and cards.
 */
enum class ListDensityPreset(val label: String, val spacingScale: Float) {
    COMPACT("Compact", 0.78f),
    COMFORTABLE("Comfortable", 1.0f),
    SPACIOUS("Spacious", 1.24f)
}

/**
 * Controls tactile feedback intensity throughout interactive controls.
 */
enum class HapticStrength(val label: String) {
    OFF("Off"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    STRONG("Strong")
}

object CustomizationDefaults {
    const val CARD_ALERTS = "alerts"
    const val CARD_HERO = "hero"
    const val CARD_QUICK_TOOLS = "quick_tools"
    const val CARD_CATEGORIES = "categories"
    const val CARD_INSIGHTS = "insights"

    val DEFAULT_HOME_CARD_ORDER: List<String> = listOf(
        CARD_ALERTS,
        CARD_HERO,
        CARD_QUICK_TOOLS,
        CARD_CATEGORIES,
        CARD_INSIGHTS
    )

    val DEFAULT_HIDDEN_HOME_CARDS: Set<String> = setOf(
        CARD_CATEGORIES,
        CARD_INSIGHTS
    )

    val START_TAB_OPTIONS: List<Pair<String, String>> = listOf(
        "home" to "Home",
        "clean_hub" to "Clean Hub",
        "storage" to "Storage",
        "duplicates" to "Duplicates"
    )

    val VALID_START_TABS: Set<String> = START_TAB_OPTIONS.map { it.first }.toSet()

    /** Auto-lock timeout choices in seconds; -1 keeps Vault open until explicitly locked. */
    val VAULT_AUTO_LOCK_OPTIONS: List<Int> = listOf(0, 30, 120, 300, -1)

    const val DEFAULT_QUIET_START_HOUR = 22
    const val DEFAULT_QUIET_END_HOUR = 7

    fun normalizeHomeCardOrder(raw: List<String>): List<String> {
        val valid = raw.filter { it in DEFAULT_HOME_CARD_ORDER }.distinct()
        val missing = DEFAULT_HOME_CARD_ORDER.filter { it !in valid }
        return valid + missing
    }

    fun normalizeStartTabRoute(route: String?): String =
        if (route != null && route in VALID_START_TABS) route else "home"

    fun normalizeVaultAutoLockSeconds(seconds: Int): Int =
        if (seconds in VAULT_AUTO_LOCK_OPTIONS) seconds else 120

    fun isQuietHourActive(
        hourOfDay: Int,
        startHour: Int = DEFAULT_QUIET_START_HOUR,
        endHour: Int = DEFAULT_QUIET_END_HOUR
    ): Boolean = isNightScheduleActive(hourOfDay, startHour, endHour)

    fun isNotificationSuppressedByQuietHours(
        settings: AppSettings,
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    ): Boolean = settings.quietHoursEnabled &&
        isQuietHourActive(hourOfDay, settings.quietStartHour, settings.quietEndHour)
}
