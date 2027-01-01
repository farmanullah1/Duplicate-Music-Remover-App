package com.example.data.settings

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class FontStylePreset(val label: String) {
    SIGNATURE("Signature Sans"),
    EDITORIAL("Editorial Serif"),
    ROUNDED("Soft Rounded"),
    TECH_MONO("Tech Mono")
}

enum class AmbientBackgroundStyle(val label: String) {
    HONEY_GLOW("Honey Glow"),
    AURORA_MESH("Aurora Mesh"),
    WARM_GRAIN("Warm Grain"),
    SUBTLE_GRID("Subtle Grid"),
    SOLID_CLEAN("Solid Clean")
}

enum class GlassTintLevel(val label: String, val glowMultiplier: Float, val tintAlphaBoost: Float) {
    SUBTLE("Subtle", 0.55f, 0.0f),
    BALANCED("Balanced", 1.0f, 0.05f),
    RICH("Rich", 1.45f, 0.12f)
}

enum class CardBorderStyle(val label: String, val strokeWidthDp: Float, val alphaMultiplier: Float) {
    HAIRLINE("Hairline", 1.0f, 1.0f),
    CRISP("Crisp", 1.5f, 1.35f),
    NONE("None", 0.0f, 0.0f)
}

enum class NavBarStyle(val label: String) {
    FLOATING_PILL("Floating Pill"),
    DOCKED_BAR("Docked Bar"),
    COMPACT_CAPSULE("Compact")
}

enum class NavLabelMode(val label: String) {
    ALWAYS("Always"),
    ACTIVE_ONLY("Active Only"),
    ICONS_ONLY("Icons Only")
}

enum class HomeHeroStyle(val label: String) {
    FULL_GAUGE("Full Gauge"),
    COMPACT_BAR("Compact Bar"),
    SPLIT_METRIC("Split Metric"),
    MINIMAL("Minimal")
}

enum class HomeQuickActionId(val label: String) {
    SMART_CLEAN("Smart Clean"),
    SPOTLIGHT("Search"),
    DUPLICATES("Duplicates"),
    SCREENSHOTS("Screenshots"),
    ANALYZER("Analyzer"),
    COMPRESSOR("Compressor"),
    VAULT("Vault"),
    JUNK("Junk")
}

enum class SwipeDirectionMapping(val label: String) {
    STANDARD("Left Trash · Right Keep"),
    INVERTED("Left Keep · Right Trash")
}

enum class UiSoundStyle(val label: String) {
    OFF("Off"),
    SOFT_CLICK("Soft Click"),
    WARM_CHIME("Warm Chime")
}

enum class HeroDoubleTapAction(val label: String) {
    NONE("Off"),
    SCAN_NOW("Scan Now"),
    SMART_CLEAN("Smart Clean"),
    SPOTLIGHT("Spotlight Search")
}

enum class ThumbnailSizePreset(val label: String, val sizeDp: Int) {
    COMPACT("Compact", 44),
    STANDARD("Standard", 56),
    LARGE("Large", 72)
}

enum class ReportCardTemplate(val label: String, val darkCard: Boolean) {
    HONEY_DARK("Honey Dark", true),
    EDITORIAL_CREAM("Editorial Cream", false),
    MIDNIGHT_SLATE("Midnight Slate", true),
    MINIMAL_OUTLINE("Minimal Outline", false)
}

enum class WidgetThemePreset(val label: String) {
    MATCH_APP("Match App"),
    HONEY_GLASS("Honey Glass"),
    MIDNIGHT_DARK("Midnight Dark"),
    CRISP_LIGHT("Crisp Light"),
    TRANSPARENT("Transparent")
}

data class SavedThemeProfile(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lightSurfaceStyle: LightSurfaceStyle = LightSurfaceStyle.CRISP_WHITE,
    val accentPalette: AccentPalette = AccentPalette.HONEY,
    val customAccentHex: Long? = null,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = false,
    val glassSurfacePreset: GlassSurfacePreset = GlassSurfacePreset.BALANCED,
    val cornerStylePreset: CornerStylePreset = CornerStylePreset.STANDARD,
    val listDensityPreset: ListDensityPreset = ListDensityPreset.COMFORTABLE,
    val fontStylePreset: FontStylePreset = FontStylePreset.SIGNATURE,
    val ambientBackgroundStyle: AmbientBackgroundStyle = AmbientBackgroundStyle.HONEY_GLOW,
    val glassTintLevel: GlassTintLevel = GlassTintLevel.BALANCED,
    val cardBorderStyle: CardBorderStyle = CardBorderStyle.HAIRLINE,
    val navBarStyle: NavBarStyle = NavBarStyle.FLOATING_PILL,
    val navLabelMode: NavLabelMode = NavLabelMode.ALWAYS,
    val homeHeroStyle: HomeHeroStyle = HomeHeroStyle.FULL_GAUGE,
    val reportCardTemplate: ReportCardTemplate = ReportCardTemplate.HONEY_DARK,
    val widgetThemePreset: WidgetThemePreset = WidgetThemePreset.MATCH_APP
) {
    fun applyTo(base: AppSettings): AppSettings = base.copy(
        themeMode = themeMode,
        lightSurfaceStyle = lightSurfaceStyle,
        accentPalette = accentPalette,
        customAccentHex = customAccentHex,
        amoledBlack = amoledBlack,
        dynamicColor = dynamicColor,
        glassSurfacePreset = glassSurfacePreset,
        cornerStylePreset = cornerStylePreset,
        listDensityPreset = listDensityPreset,
        fontStylePreset = fontStylePreset,
        ambientBackgroundStyle = ambientBackgroundStyle,
        glassTintLevel = glassTintLevel,
        cardBorderStyle = cardBorderStyle,
        navBarStyle = navBarStyle,
        navLabelMode = navLabelMode,
        homeHeroStyle = homeHeroStyle,
        reportCardTemplate = reportCardTemplate,
        widgetThemePreset = widgetThemePreset
    )

    companion object {
        const val MAX_SAVED_PROFILES = 12

        fun fromSettings(name: String, settings: AppSettings, id: String = UUID.randomUUID().toString()): SavedThemeProfile =
            SavedThemeProfile(
                id = id,
                name = name.trim().take(32),
                isBuiltIn = false,
                themeMode = settings.themeMode,
                lightSurfaceStyle = settings.lightSurfaceStyle,
                accentPalette = settings.accentPalette,
                customAccentHex = settings.customAccentHex,
                amoledBlack = settings.amoledBlack,
                dynamicColor = settings.dynamicColor,
                glassSurfacePreset = settings.glassSurfacePreset,
                cornerStylePreset = settings.cornerStylePreset,
                listDensityPreset = settings.listDensityPreset,
                fontStylePreset = settings.fontStylePreset,
                ambientBackgroundStyle = settings.ambientBackgroundStyle,
                glassTintLevel = settings.glassTintLevel,
                cardBorderStyle = settings.cardBorderStyle,
                navBarStyle = settings.navBarStyle,
                navLabelMode = settings.navLabelMode,
                homeHeroStyle = settings.homeHeroStyle,
                reportCardTemplate = settings.reportCardTemplate,
                widgetThemePreset = settings.widgetThemePreset
            )

        fun encodeList(items: List<SavedThemeProfile>): String = JSONArray().apply {
            items.filter { !it.isBuiltIn && it.name.isNotBlank() }.take(MAX_SAVED_PROFILES).forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("themeMode", p.themeMode.name)
                    put("lightSurfaceStyle", p.lightSurfaceStyle.name)
                    put("accentPalette", p.accentPalette.name)
                    if (p.customAccentHex != null) put("customAccentHex", p.customAccentHex)
                    put("amoledBlack", p.amoledBlack)
                    put("dynamicColor", p.dynamicColor)
                    put("glassSurfacePreset", p.glassSurfacePreset.name)
                    put("cornerStylePreset", p.cornerStylePreset.name)
                    put("listDensityPreset", p.listDensityPreset.name)
                    put("fontStylePreset", p.fontStylePreset.name)
                    put("ambientBackgroundStyle", p.ambientBackgroundStyle.name)
                    put("glassTintLevel", p.glassTintLevel.name)
                    put("cardBorderStyle", p.cardBorderStyle.name)
                    put("navBarStyle", p.navBarStyle.name)
                    put("navLabelMode", p.navLabelMode.name)
                    put("homeHeroStyle", p.homeHeroStyle.name)
                    put("reportCardTemplate", p.reportCardTemplate.name)
                    put("widgetThemePreset", p.widgetThemePreset.name)
                })
            }
        }.toString()

        fun decodeList(raw: String?): List<SavedThemeProfile> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<SavedThemeProfile>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isEmpty()) continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: "custom_$i"
                    out.add(
                        SavedThemeProfile(
                            id = id,
                            name = name.take(32),
                            isBuiltIn = false,
                            themeMode = enumOr(o.optString("themeMode"), ThemeMode.SYSTEM),
                            lightSurfaceStyle = enumOr(o.optString("lightSurfaceStyle"), LightSurfaceStyle.CRISP_WHITE),
                            accentPalette = enumOr(o.optString("accentPalette"), AccentPalette.HONEY),
                            customAccentHex = if (o.has("customAccentHex") && !o.isNull("customAccentHex")) o.optLong("customAccentHex") else null,
                            amoledBlack = o.optBoolean("amoledBlack", false),
                            dynamicColor = o.optBoolean("dynamicColor", false),
                            glassSurfacePreset = enumOr(o.optString("glassSurfacePreset"), GlassSurfacePreset.BALANCED),
                            cornerStylePreset = enumOr(o.optString("cornerStylePreset"), CornerStylePreset.STANDARD),
                            listDensityPreset = enumOr(o.optString("listDensityPreset"), ListDensityPreset.COMFORTABLE),
                            fontStylePreset = enumOr(o.optString("fontStylePreset"), FontStylePreset.SIGNATURE),
                            ambientBackgroundStyle = enumOr(o.optString("ambientBackgroundStyle"), AmbientBackgroundStyle.HONEY_GLOW),
                            glassTintLevel = enumOr(o.optString("glassTintLevel"), GlassTintLevel.BALANCED),
                            cardBorderStyle = enumOr(o.optString("cardBorderStyle"), CardBorderStyle.HAIRLINE),
                            navBarStyle = enumOr(o.optString("navBarStyle"), NavBarStyle.FLOATING_PILL),
                            navLabelMode = enumOr(o.optString("navLabelMode"), NavLabelMode.ALWAYS),
                            homeHeroStyle = enumOr(o.optString("homeHeroStyle"), HomeHeroStyle.FULL_GAUGE),
                            reportCardTemplate = enumOr(o.optString("reportCardTemplate"), ReportCardTemplate.HONEY_DARK),
                            widgetThemePreset = enumOr(o.optString("widgetThemePreset"), WidgetThemePreset.MATCH_APP)
                        )
                    )
                    if (out.size >= MAX_SAVED_PROFILES) break
                }
                out
            }.getOrDefault(emptyList())
        }

        private inline fun <reified T : Enum<T>> enumOr(raw: String, fallback: T): T =
            runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}

object StudioCustomizationDefaults {
    val DEFAULT_NAV_TAB_ORDER: List<String> = listOf("home", "clean", "storage", "tools")

    val DEFAULT_QUICK_ACTIONS: List<HomeQuickActionId> = listOf(
        HomeQuickActionId.SPOTLIGHT,
        HomeQuickActionId.DUPLICATES,
        HomeQuickActionId.SCREENSHOTS,
        HomeQuickActionId.ANALYZER
    )

    const val MAX_QUICK_ACTIONS = HyperCustomizationDefaults.MAX_QUICK_ACTIONS
    const val MAX_GREETING_NAME_LEN = 24
    const val MAX_REPORT_NAME_LEN = 28

    fun normalizeNavTabOrder(raw: List<String>): List<String> {
        val valid = raw.filter { it in DEFAULT_NAV_TAB_ORDER }.distinct()
        val missing = DEFAULT_NAV_TAB_ORDER.filter { it !in valid }
        return valid + missing
    }

    fun normalizeQuickActions(raw: List<HomeQuickActionId>): List<HomeQuickActionId> {
        val distinct = raw.distinct().take(MAX_QUICK_ACTIONS)
        return distinct.ifEmpty { DEFAULT_QUICK_ACTIONS }
    }

    val BUILT_IN_THEME_PACKS: List<SavedThemeProfile> = listOf(
        SavedThemeProfile(
            id = "pack_honey_glass",
            name = "Honey Glass",
            isBuiltIn = true,
            themeMode = ThemeMode.SYSTEM,
            lightSurfaceStyle = LightSurfaceStyle.WARM_PAPER,
            accentPalette = AccentPalette.HONEY,
            glassSurfacePreset = GlassSurfacePreset.BALANCED,
            cornerStylePreset = CornerStylePreset.STANDARD,
            listDensityPreset = ListDensityPreset.COMFORTABLE,
            fontStylePreset = FontStylePreset.SIGNATURE,
            ambientBackgroundStyle = AmbientBackgroundStyle.HONEY_GLOW,
            glassTintLevel = GlassTintLevel.BALANCED,
            cardBorderStyle = CardBorderStyle.HAIRLINE,
            navBarStyle = NavBarStyle.FLOATING_PILL,
            navLabelMode = NavLabelMode.ALWAYS,
            homeHeroStyle = HomeHeroStyle.FULL_GAUGE,
            reportCardTemplate = ReportCardTemplate.HONEY_DARK,
            widgetThemePreset = WidgetThemePreset.HONEY_GLASS
        ),
        SavedThemeProfile(
            id = "pack_midnight_oled",
            name = "Midnight OLED",
            isBuiltIn = true,
            themeMode = ThemeMode.DARK,
            accentPalette = AccentPalette.TEAL,
            amoledBlack = true,
            glassSurfacePreset = GlassSurfacePreset.FROSTED,
            cornerStylePreset = CornerStylePreset.SOFT,
            listDensityPreset = ListDensityPreset.COMFORTABLE,
            fontStylePreset = FontStylePreset.ROUNDED,
            ambientBackgroundStyle = AmbientBackgroundStyle.AURORA_MESH,
            glassTintLevel = GlassTintLevel.RICH,
            cardBorderStyle = CardBorderStyle.HAIRLINE,
            navBarStyle = NavBarStyle.COMPACT_CAPSULE,
            navLabelMode = NavLabelMode.ACTIVE_ONLY,
            homeHeroStyle = HomeHeroStyle.SPLIT_METRIC,
            reportCardTemplate = ReportCardTemplate.MIDNIGHT_SLATE,
            widgetThemePreset = WidgetThemePreset.MIDNIGHT_DARK
        ),
        SavedThemeProfile(
            id = "pack_warm_editorial",
            name = "Warm Editorial",
            isBuiltIn = true,
            themeMode = ThemeMode.LIGHT,
            lightSurfaceStyle = LightSurfaceStyle.WARM_PAPER,
            accentPalette = AccentPalette.AMBER,
            glassSurfacePreset = GlassSurfacePreset.FROSTED,
            cornerStylePreset = CornerStylePreset.SOFT,
            listDensityPreset = ListDensityPreset.COMFORTABLE,
            fontStylePreset = FontStylePreset.EDITORIAL,
            ambientBackgroundStyle = AmbientBackgroundStyle.WARM_GRAIN,
            glassTintLevel = GlassTintLevel.SUBTLE,
            cardBorderStyle = CardBorderStyle.CRISP,
            navBarStyle = NavBarStyle.DOCKED_BAR,
            navLabelMode = NavLabelMode.ALWAYS,
            homeHeroStyle = HomeHeroStyle.FULL_GAUGE,
            reportCardTemplate = ReportCardTemplate.EDITORIAL_CREAM,
            widgetThemePreset = WidgetThemePreset.CRISP_LIGHT
        ),
        SavedThemeProfile(
            id = "pack_arctic_minimal",
            name = "Arctic Minimal",
            isBuiltIn = true,
            themeMode = ThemeMode.LIGHT,
            lightSurfaceStyle = LightSurfaceStyle.CRISP_WHITE,
            accentPalette = AccentPalette.MONOCHROME,
            glassSurfacePreset = GlassSurfacePreset.SOLID,
            cornerStylePreset = CornerStylePreset.SHARP,
            listDensityPreset = ListDensityPreset.COMPACT,
            fontStylePreset = FontStylePreset.ROUNDED,
            ambientBackgroundStyle = AmbientBackgroundStyle.SOLID_CLEAN,
            glassTintLevel = GlassTintLevel.SUBTLE,
            cardBorderStyle = CardBorderStyle.HAIRLINE,
            navBarStyle = NavBarStyle.DOCKED_BAR,
            navLabelMode = NavLabelMode.ICONS_ONLY,
            homeHeroStyle = HomeHeroStyle.MINIMAL,
            reportCardTemplate = ReportCardTemplate.MINIMAL_OUTLINE,
            widgetThemePreset = WidgetThemePreset.TRANSPARENT
        ),
        SavedThemeProfile(
            id = "pack_compact_pro",
            name = "Compact Pro",
            isBuiltIn = true,
            themeMode = ThemeMode.DARK,
            accentPalette = AccentPalette.INDIGO,
            glassSurfacePreset = GlassSurfacePreset.FROSTED,
            cornerStylePreset = CornerStylePreset.SHARP,
            listDensityPreset = ListDensityPreset.COMPACT,
            fontStylePreset = FontStylePreset.TECH_MONO,
            ambientBackgroundStyle = AmbientBackgroundStyle.SUBTLE_GRID,
            glassTintLevel = GlassTintLevel.BALANCED,
            cardBorderStyle = CardBorderStyle.CRISP,
            navBarStyle = NavBarStyle.COMPACT_CAPSULE,
            navLabelMode = NavLabelMode.ACTIVE_ONLY,
            homeHeroStyle = HomeHeroStyle.COMPACT_BAR,
            reportCardTemplate = ReportCardTemplate.MIDNIGHT_SLATE,
            widgetThemePreset = WidgetThemePreset.MATCH_APP
        )
    )
}
