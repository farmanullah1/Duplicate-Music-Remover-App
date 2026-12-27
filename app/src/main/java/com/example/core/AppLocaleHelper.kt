package com.example.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val tag: String, val displayLabel: String) {
    SYSTEM("", "System"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
    SPANISH("es", "Español");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag.orEmpty(), ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Zero-dependency per-app language manager.
 * Uses Android 13+ platform LocaleManager when available and falls back to
 * persisted SharedPreferences + attachBaseContext Locale wrapping on API 26–32.
 */
object AppLocaleHelper {
    private const val PREFS_NAME = "safai_locale_prefs"
    private const val KEY_LANGUAGE_TAG = "app_language_tag"

    fun currentTag(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            val tags = lm?.applicationLocales?.toLanguageTags().orEmpty()
            if (tags.isNotBlank()) return tags.substringBefore(',').substringBefore('-')
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LANGUAGE_TAG, "").orEmpty()
    }

    fun applyLanguage(context: Context, tag: String) {
        val cleanTag = tag.trim()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_TAG, cleanTag)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            lm?.applicationLocales = if (cleanTag.isBlank()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(cleanTag)
            }
        } else {
            val locale = if (cleanTag.isBlank()) Locale.getDefault() else Locale.forLanguageTag(cleanTag)
            Locale.setDefault(locale)
            (context as? Activity)?.recreate()
        }
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_TAG, "").orEmpty()
        if (tag.isBlank()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
