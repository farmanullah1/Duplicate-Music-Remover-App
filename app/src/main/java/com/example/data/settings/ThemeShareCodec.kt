package com.example.data.settings

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

sealed interface ThemeShareParseResult {
    data class Valid(
        val settings: AppSettings,
        val summary: String,
        val keysApplied: Int
    ) : ThemeShareParseResult

    data class Invalid(val reason: String) : ThemeShareParseResult
}

/**
 * Encodes and decodes strictly non-sensitive visual, color, navigation, layout, and
 * formatting settings as a compact copy-paste token: `SAFAI-THEME-v1:<base64url>`.
 *
 * Never includes Vault PINs, salts, excluded folders, personal greeting names, or backups.
 */
object ThemeShareCodec {
    const val PREFIX = "SAFAI-THEME-v1:"

    fun exportCode(settings: AppSettings): String {
        val obj = JSONObject().apply {
            put("v", 1)
            put("themeMode", settings.themeMode.name)
            put("lightSurfaceStyle", settings.lightSurfaceStyle.name)
            put("accentPalette", settings.accentPalette.name)
            if (settings.customAccentHex != null) put("customAccentHex", settings.customAccentHex)
            put("amoledBlack", settings.amoledBlack)
            put("glassSurfacePreset", settings.glassSurfacePreset.name)
            put("cornerStylePreset", settings.cornerStylePreset.name)
            put("listDensityPreset", settings.listDensityPreset.name)
            put("fontStylePreset", settings.fontStylePreset.name)
            put("fontScalePreset", settings.fontScalePreset.name)
            put("ambientBackgroundStyle", settings.ambientBackgroundStyle.name)
            put("glassTintLevel", settings.glassTintLevel.name)
            put("cardBorderStyle", settings.cardBorderStyle.name)
            put("navBarStyle", settings.navBarStyle.name)
            put("navLabelMode", settings.navLabelMode.name)
            put("navIconStyle", settings.navIconStyle.name)
            put("pinnedNavTabs", JSONArray(HyperCustomizationDefaults.normalizePinnedTabs(settings.pinnedNavTabs)))
            put("fabPosition", settings.fabPosition.name)
            put("homeHeroStyle", settings.homeHeroStyle.name)
            put("reportCardTemplate", settings.reportCardTemplate.name)
            put("widgetThemePreset", settings.widgetThemePreset.name)
            if (!settings.lightThemeOverride.isEmpty) put("lightOverride", settings.lightThemeOverride.toJson())
            if (!settings.darkThemeOverride.isEmpty) put("darkOverride", settings.darkThemeOverride.toJson())
            if (!settings.semanticStatusColors.isEmpty) put("semanticColors", settings.semanticStatusColors.toJson())
            put("glassOpacityScale", settings.glassOpacityScale.toDouble())
            put("glassBlurScale", settings.glassBlurScale.toDouble())
            put("cornerRadiusOverrideDp", settings.cornerRadiusOverrideDp.toDouble())
            put("spacingScaleOverride", settings.spacingScaleOverride.toDouble())
            put("elevationScale", settings.elevationScale.toDouble())
            put("animationSpeedScale", settings.animationSpeedScale.toDouble())
            put("toolsLayoutMode", settings.toolsLayoutMode.name)
            put("toolsShowCategories", settings.toolsShowCategories)
            put("cleanDefaultViewMode", settings.cleanDefaultViewMode.name)
            put("cleanBadgeStyle", settings.cleanBadgeStyle.name)
            put("storageChartStyle", settings.storageChartStyle.name)
            put("explorerGridColumns", settings.explorerGridColumns)
            put("dateFormatPreset", settings.dateFormatPreset.name)
            put("byteDecimals", settings.byteDecimals)
            put("useBinaryByteUnits", settings.useBinaryByteUnits)
        }
        val bytes = obj.toString().toByteArray(Charsets.UTF_8)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return PREFIX + encoded
    }

    fun parseCode(raw: String, base: AppSettings): ThemeShareParseResult {
        val trimmed = raw.trim().replace("\\s+".toRegex(), "")
        if (!trimmed.startsWith(PREFIX)) {
            return ThemeShareParseResult.Invalid("Code must start with $PREFIX")
        }
        val payload = trimmed.removePrefix(PREFIX)
        if (payload.isEmpty()) {
            return ThemeShareParseResult.Invalid("Theme code is empty")
        }
        return runCatching {
            val decodedBytes = Base64.getUrlDecoder().decode(payload)
            val o = JSONObject(String(decodedBytes, Charsets.UTF_8))
            val version = o.optInt("v", -1)
            if (version != 1) {
                return ThemeShareParseResult.Invalid("Unsupported theme code version ($version)")
            }

            var applied = 0
            fun hasKey(k: String): Boolean = if (o.has(k) && !o.isNull(k)) {
                applied++
                true
            } else false

            val tabs = if (hasKey("pinnedNavTabs")) {
                val arr = o.optJSONArray("pinnedNavTabs")
                val list = mutableListOf<String>()
                if (arr != null) for (i in 0 until arr.length()) list.add(arr.optString(i))
                HyperCustomizationDefaults.normalizePinnedTabs(list)
            } else base.pinnedNavTabs

            val next = base.copy(
                themeMode = if (hasKey("themeMode")) enumOr(o.optString("themeMode"), base.themeMode) else base.themeMode,
                lightSurfaceStyle = if (hasKey("lightSurfaceStyle")) enumOr(o.optString("lightSurfaceStyle"), base.lightSurfaceStyle) else base.lightSurfaceStyle,
                accentPalette = if (hasKey("accentPalette")) enumOr(o.optString("accentPalette"), base.accentPalette) else base.accentPalette,
                customAccentHex = if (o.has("customAccentHex") && !o.isNull("customAccentHex")) {
                    applied++
                    0xFF000000L or (o.optLong("customAccentHex") and 0x00FFFFFFL)
                } else null,
                amoledBlack = if (hasKey("amoledBlack")) o.optBoolean("amoledBlack", base.amoledBlack) else base.amoledBlack,
                glassSurfacePreset = if (hasKey("glassSurfacePreset")) enumOr(o.optString("glassSurfacePreset"), base.glassSurfacePreset) else base.glassSurfacePreset,
                cornerStylePreset = if (hasKey("cornerStylePreset")) enumOr(o.optString("cornerStylePreset"), base.cornerStylePreset) else base.cornerStylePreset,
                listDensityPreset = if (hasKey("listDensityPreset")) enumOr(o.optString("listDensityPreset"), base.listDensityPreset) else base.listDensityPreset,
                fontStylePreset = if (hasKey("fontStylePreset")) enumOr(o.optString("fontStylePreset"), base.fontStylePreset) else base.fontStylePreset,
                fontScalePreset = if (hasKey("fontScalePreset")) enumOr(o.optString("fontScalePreset"), base.fontScalePreset) else base.fontScalePreset,
                ambientBackgroundStyle = if (hasKey("ambientBackgroundStyle")) enumOr(o.optString("ambientBackgroundStyle"), base.ambientBackgroundStyle) else base.ambientBackgroundStyle,
                glassTintLevel = if (hasKey("glassTintLevel")) enumOr(o.optString("glassTintLevel"), base.glassTintLevel) else base.glassTintLevel,
                cardBorderStyle = if (hasKey("cardBorderStyle")) enumOr(o.optString("cardBorderStyle"), base.cardBorderStyle) else base.cardBorderStyle,
                navBarStyle = if (hasKey("navBarStyle")) enumOr(o.optString("navBarStyle"), base.navBarStyle) else base.navBarStyle,
                navLabelMode = if (hasKey("navLabelMode")) enumOr(o.optString("navLabelMode"), base.navLabelMode) else base.navLabelMode,
                navIconStyle = if (hasKey("navIconStyle")) enumOr(o.optString("navIconStyle"), base.navIconStyle) else base.navIconStyle,
                pinnedNavTabs = tabs,
                navTabOrder = StudioCustomizationDefaults.normalizeNavTabOrder(tabs),
                fabPosition = if (hasKey("fabPosition")) enumOr(o.optString("fabPosition"), base.fabPosition) else base.fabPosition,
                homeHeroStyle = if (hasKey("homeHeroStyle")) enumOr(o.optString("homeHeroStyle"), base.homeHeroStyle) else base.homeHeroStyle,
                reportCardTemplate = if (hasKey("reportCardTemplate")) enumOr(o.optString("reportCardTemplate"), base.reportCardTemplate) else base.reportCardTemplate,
                widgetThemePreset = if (hasKey("widgetThemePreset")) enumOr(o.optString("widgetThemePreset"), base.widgetThemePreset) else base.widgetThemePreset,
                lightThemeOverride = if (hasKey("lightOverride")) ColorThemeOverride.fromJson(o.optJSONObject("lightOverride")) else base.lightThemeOverride,
                darkThemeOverride = if (hasKey("darkOverride")) ColorThemeOverride.fromJson(o.optJSONObject("darkOverride")) else base.darkThemeOverride,
                semanticStatusColors = if (hasKey("semanticColors")) SemanticStatusColors.fromJson(o.optJSONObject("semanticColors")) else base.semanticStatusColors,
                glassOpacityScale = if (hasKey("glassOpacityScale")) HyperCustomizationDefaults.clampOpacity(o.optDouble("glassOpacityScale").toFloat()) else base.glassOpacityScale,
                glassBlurScale = if (hasKey("glassBlurScale")) HyperCustomizationDefaults.clampBlur(o.optDouble("glassBlurScale").toFloat()) else base.glassBlurScale,
                cornerRadiusOverrideDp = if (hasKey("cornerRadiusOverrideDp")) HyperCustomizationDefaults.clampCornerDp(o.optDouble("cornerRadiusOverrideDp").toFloat()) else base.cornerRadiusOverrideDp,
                spacingScaleOverride = if (hasKey("spacingScaleOverride")) HyperCustomizationDefaults.clampSpacing(o.optDouble("spacingScaleOverride").toFloat()) else base.spacingScaleOverride,
                elevationScale = if (hasKey("elevationScale")) HyperCustomizationDefaults.clampElevation(o.optDouble("elevationScale").toFloat()) else base.elevationScale,
                animationSpeedScale = if (hasKey("animationSpeedScale")) HyperCustomizationDefaults.clampAnimationSpeed(o.optDouble("animationSpeedScale").toFloat()) else base.animationSpeedScale,
                toolsLayoutMode = if (hasKey("toolsLayoutMode")) enumOr(o.optString("toolsLayoutMode"), base.toolsLayoutMode) else base.toolsLayoutMode,
                toolsShowCategories = if (hasKey("toolsShowCategories")) o.optBoolean("toolsShowCategories", base.toolsShowCategories) else base.toolsShowCategories,
                cleanDefaultViewMode = if (hasKey("cleanDefaultViewMode")) enumOr(o.optString("cleanDefaultViewMode"), base.cleanDefaultViewMode) else base.cleanDefaultViewMode,
                cleanBadgeStyle = if (hasKey("cleanBadgeStyle")) enumOr(o.optString("cleanBadgeStyle"), base.cleanBadgeStyle) else base.cleanBadgeStyle,
                storageChartStyle = if (hasKey("storageChartStyle")) enumOr(o.optString("storageChartStyle"), base.storageChartStyle) else base.storageChartStyle,
                explorerGridColumns = if (hasKey("explorerGridColumns")) HyperCustomizationDefaults.clampExplorerColumns(o.optInt("explorerGridColumns", base.explorerGridColumns)) else base.explorerGridColumns,
                dateFormatPreset = if (hasKey("dateFormatPreset")) enumOr(o.optString("dateFormatPreset"), base.dateFormatPreset) else base.dateFormatPreset,
                byteDecimals = if (hasKey("byteDecimals")) HyperCustomizationDefaults.clampByteDecimals(o.optInt("byteDecimals", base.byteDecimals)) else base.byteDecimals,
                useBinaryByteUnits = if (hasKey("useBinaryByteUnits")) o.optBoolean("useBinaryByteUnits", base.useBinaryByteUnits) else base.useBinaryByteUnits
            )
            val summary = "${next.themeMode.name.lowercase().replaceFirstChar { it.uppercase() }} · ${next.accentPalette.label} · ${next.fontStylePreset.label} · ${next.pinnedNavTabs.size} tabs"
            ThemeShareParseResult.Valid(settings = next, summary = summary, keysApplied = applied)
        }.getOrElse {
            ThemeShareParseResult.Invalid("Could not decode theme code")
        }
    }

    private inline fun <reified T : Enum<T>> enumOr(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
}
