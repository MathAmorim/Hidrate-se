package com.mathamorim.hidratese.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Manages Per-App Language selection via AndroidX AppCompatDelegate.
 * Supports following system language or explicitly selecting PT, EN, or ES.
 */
object LanguageManager {

    enum class AppLanguage(val languageTag: String) {
        SYSTEM(""),
        PORTUGUESE("pt"),
        ENGLISH("en"),
        SPANISH("es");

        companion object {
            fun fromTag(tag: String?): AppLanguage {
                val normalized = tag?.trim()?.lowercase().orEmpty()
                return when {
                    normalized.isEmpty() -> SYSTEM
                    normalized.startsWith("pt") -> PORTUGUESE
                    normalized.startsWith("en") -> ENGLISH
                    normalized.startsWith("es") -> SPANISH
                    else -> SYSTEM
                }
            }
        }
    }

    fun getCurrentLanguage(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return AppLanguage.SYSTEM
        return AppLanguage.fromTag(locales.toLanguageTags())
    }

    fun applyLanguage(language: AppLanguage) {
        val locales = if (language == AppLanguage.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.languageTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
