package com.example.data.settings

import com.example.data.db.SmartRuleEntity
import org.json.JSONArray
import org.json.JSONObject

data class SettingsBackupBundle(
    val version: Int,
    val exportedAtMs: Long,
    val settings: AppSettings,
    val smartRules: List<SmartRuleEntity>
)

sealed interface SettingsBackupParseResult {
    data class Valid(
        val bundle: SettingsBackupBundle,
        val settingsKeyCount: Int
    ) : SettingsBackupParseResult

    data class Invalid(val reason: String) : SettingsBackupParseResult
}

/**
 * Exports and parses non-sensitive Safai preferences and Smart Clean rules as versioned JSON.
 * Intentionally excludes Private Vault PIN hashes, salts, decoy credentials, Cloud AI consent
 * state, and device-specific scan watermarks.
 */
object SettingsBackupJsonCodec {
    const val SCHEMA_VERSION = 1

    private val EXCLUDED_SECRET_KEYS: Set<String> = setOf(
        "vaultPinHash",
        "vaultPinSalt",
        "vaultDecoyPinHash",
        "vaultDecoyPinSalt",
        "lastVaultBackupAtMs",
        "lastVaultItemAddedAtMs",
        "vaultBackupBannerDismissedAtMs",
        "lastVaultBackupReminderNotifiedAtMs",
        "cloudAiEnabled",
        "cloudAiConsentGrantedAtMs",
        "lastScanAccessMode",
        "dismissedUpgradePromptScanAtMs",
        "mediaStoreDeltaWatermarkSec"
    )

    fun exportJson(
        settings: AppSettings,
        smartRules: List<SmartRuleEntity>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val rawSettings = JSONObject(SettingsRepository.encode(settings))
        EXCLUDED_SECRET_KEYS.forEach { rawSettings.remove(it) }

        val rulesArray = JSONArray()
        for (rule in smartRules) {
            rulesArray.put(
                JSONObject().apply {
                    put("name", rule.name)
                    put("sourceType", rule.sourceType)
                    put("minAgeDays", rule.minAgeDays)
                    put("minSizeMb", rule.minSizeMb)
                    put("nameContains", rule.nameContains)
                    put("actionType", rule.actionType)
                    put("enabled", rule.enabled)
                    put("includeInAutoClean", rule.includeInAutoClean)
                }
            )
        }

        return JSONObject().apply {
            put("app", "Safai")
            put("version", SCHEMA_VERSION)
            put("exportedAtMs", exportedAtMs)
            put("settings", rawSettings)
            put("smartRules", rulesArray)
        }.toString(2)
    }

    /**
     * Parses and validates a backup JSON document, merging safe keys onto [baseSettings]
     * so current device secrets (Vault PINs, decoy hashes, Cloud AI consent) are always preserved.
     */
    fun parseBackup(
        rawJson: String,
        baseSettings: AppSettings
    ): SettingsBackupParseResult {
        if (rawJson.isBlank()) {
            return SettingsBackupParseResult.Invalid("Backup file is empty")
        }
        return runCatching {
            val root = JSONObject(rawJson)
            val version = root.optInt("version", -1)
            if (version != SCHEMA_VERSION) {
                return SettingsBackupParseResult.Invalid("Unsupported backup version ($version)")
            }
            val settingsObj = root.optJSONObject("settings")
                ?: return SettingsBackupParseResult.Invalid("Missing settings section in backup")

            // Strip any unexpected secret keys before decoding even if tampered
            EXCLUDED_SECRET_KEYS.forEach { settingsObj.remove(it) }
            val importedSettings = SettingsRepository.decode(settingsObj.toString()).copy(
                vaultDisguiseEnabled = baseSettings.vaultDisguiseEnabled,
                vaultPinHash = baseSettings.vaultPinHash,
                vaultPinSalt = baseSettings.vaultPinSalt,
                vaultDecoyPinHash = baseSettings.vaultDecoyPinHash,
                vaultDecoyPinSalt = baseSettings.vaultDecoyPinSalt,
                lastVaultBackupAtMs = baseSettings.lastVaultBackupAtMs,
                lastVaultItemAddedAtMs = baseSettings.lastVaultItemAddedAtMs,
                vaultBackupBannerDismissedAtMs = baseSettings.vaultBackupBannerDismissedAtMs,
                lastVaultBackupReminderNotifiedAtMs = baseSettings.lastVaultBackupReminderNotifiedAtMs,
                cloudAiEnabled = baseSettings.cloudAiEnabled,
                cloudAiConsentGrantedAtMs = baseSettings.cloudAiConsentGrantedAtMs,
                lastScanAccessMode = baseSettings.lastScanAccessMode,
                dismissedUpgradePromptScanAtMs = baseSettings.dismissedUpgradePromptScanAtMs
            )

            val rulesOut = mutableListOf<SmartRuleEntity>()
            val rulesArr = root.optJSONArray("smartRules") ?: JSONArray()
            for (i in 0 until rulesArr.length()) {
                val r = rulesArr.optJSONObject(i) ?: continue
                val name = r.optString("name").trim()
                if (name.isEmpty()) continue
                rulesOut.add(
                    SmartRuleEntity(
                        name = name,
                        sourceType = r.optString("sourceType", "DOWNLOADS"),
                        minAgeDays = r.optInt("minAgeDays", 30).coerceAtLeast(0),
                        minSizeMb = r.optInt("minSizeMb", 0).coerceAtLeast(0),
                        nameContains = r.optString("nameContains", ""),
                        actionType = r.optString("actionType", "RECYCLE_BIN"),
                        enabled = r.optBoolean("enabled", true),
                        includeInAutoClean = r.optBoolean("includeInAutoClean", false),
                        lastMatchCount = 0,
                        lastMatchedBytes = 0L,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            }

            SettingsBackupParseResult.Valid(
                bundle = SettingsBackupBundle(
                    version = version,
                    exportedAtMs = root.optLong("exportedAtMs", 0L),
                    settings = importedSettings,
                    smartRules = rulesOut
                ),
                settingsKeyCount = settingsObj.length()
            )
        }.getOrElse { err ->
            SettingsBackupParseResult.Invalid(err.localizedMessage ?: "Invalid JSON format")
        }
    }
}
