package com.mathamorim.hidratese.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import com.mathamorim.hidratese.R

object ThemeManager {

    enum class ThemeMode(val key: String) {
        DARK("dark"),
        LIGHT("light"),
        SYSTEM("system")
    }

    enum class AccentPalette(
        val key: String,
        val primaryColor: Int,
        val primaryLight: Int,
        val primaryDark: Int
    ) {
        OCEAN(
            key = "ocean",
            primaryColor = 0xFF06B6D4.toInt(),
            primaryLight = 0xFF22D3EE.toInt(),
            primaryDark = 0xFF0E7490.toInt()
        ),
        EMERALD(
            key = "emerald",
            primaryColor = 0xFF10B981.toInt(),
            primaryLight = 0xFF34D399.toInt(),
            primaryDark = 0xFF047857.toInt()
        ),
        VIOLET(
            key = "violet",
            primaryColor = 0xFF8B5CF6.toInt(),
            primaryLight = 0xFFA78BFA.toInt(),
            primaryDark = 0xFF6D28D9.toInt()
        )
    }

    private const val PREFS_NAME = "hidrate_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ACCENT_PALETTE = "accent_palette"

    fun parseThemeMode(key: String?): ThemeMode =
        ThemeMode.values().firstOrNull { it.key == key } ?: ThemeMode.DARK

    fun parseAccentPalette(key: String?): AccentPalette =
        AccentPalette.values().firstOrNull { it.key == key } ?: AccentPalette.OCEAN

    fun resolveNightMode(mode: ThemeMode): Int = when (mode) {
        ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    fun getThemeMode(context: Context): ThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return parseThemeMode(prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.key))
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.key)
            .apply()
        AppCompatDelegate.setDefaultNightMode(resolveNightMode(mode))
    }

    fun applySavedThemeMode(context: Context) {
        AppCompatDelegate.setDefaultNightMode(resolveNightMode(getThemeMode(context)))
    }

    fun getAccentPalette(context: Context): AccentPalette {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return parseAccentPalette(prefs.getString(KEY_ACCENT_PALETTE, AccentPalette.OCEAN.key))
    }

    fun setAccentPalette(context: Context, palette: AccentPalette) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACCENT_PALETTE, palette.key)
            .apply()
    }

    fun applyAccentOverlay(activity: Activity) {
        val overlayRes = when (getAccentPalette(activity)) {
            AccentPalette.OCEAN -> R.style.ThemeOverlay_Hidratese_Accent_Ocean
            AccentPalette.EMERALD -> R.style.ThemeOverlay_Hidratese_Accent_Emerald
            AccentPalette.VIOLET -> R.style.ThemeOverlay_Hidratese_Accent_Violet
        }
        activity.theme.applyStyle(overlayRes, true)
    }

    fun isLightMode(context: Context): Boolean {
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMask != Configuration.UI_MODE_NIGHT_YES
    }
}
