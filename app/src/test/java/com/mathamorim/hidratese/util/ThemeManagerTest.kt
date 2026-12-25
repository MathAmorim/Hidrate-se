package com.mathamorim.hidratese.util

import androidx.appcompat.app.AppCompatDelegate
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeManagerTest {

    @Test
    fun parseThemeModeDefaultsToDark() {
        assertEquals(ThemeManager.ThemeMode.DARK, ThemeManager.parseThemeMode(null))
        assertEquals(ThemeManager.ThemeMode.DARK, ThemeManager.parseThemeMode("unknown"))
        assertEquals(ThemeManager.ThemeMode.LIGHT, ThemeManager.parseThemeMode("light"))
        assertEquals(ThemeManager.ThemeMode.SYSTEM, ThemeManager.parseThemeMode("system"))
    }

    @Test
    fun resolveNightModeMapsToAppCompatConstants() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemeManager.resolveNightMode(ThemeManager.ThemeMode.DARK))
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemeManager.resolveNightMode(ThemeManager.ThemeMode.LIGHT))
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, ThemeManager.resolveNightMode(ThemeManager.ThemeMode.SYSTEM))
    }

    @Test
    fun parseAccentPaletteDefaultsToOcean() {
        assertEquals(ThemeManager.AccentPalette.OCEAN, ThemeManager.parseAccentPalette(null))
        assertEquals(ThemeManager.AccentPalette.OCEAN, ThemeManager.parseAccentPalette("invalid"))
        assertEquals(ThemeManager.AccentPalette.EMERALD, ThemeManager.parseAccentPalette("emerald"))
        assertEquals(ThemeManager.AccentPalette.VIOLET, ThemeManager.parseAccentPalette("violet"))
    }
}
