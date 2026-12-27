package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageManagerTest {

    @Test
    fun fromTagMapsSupportedLocalesAndFallbackToSystem() {
        assertEquals(LanguageManager.AppLanguage.SYSTEM, LanguageManager.AppLanguage.fromTag(null))
        assertEquals(LanguageManager.AppLanguage.SYSTEM, LanguageManager.AppLanguage.fromTag(""))
        assertEquals(LanguageManager.AppLanguage.PORTUGUESE, LanguageManager.AppLanguage.fromTag("pt"))
        assertEquals(LanguageManager.AppLanguage.PORTUGUESE, LanguageManager.AppLanguage.fromTag("pt-BR"))
        assertEquals(LanguageManager.AppLanguage.ENGLISH, LanguageManager.AppLanguage.fromTag("en-US"))
        assertEquals(LanguageManager.AppLanguage.SPANISH, LanguageManager.AppLanguage.fromTag("es-ES"))
        assertEquals(LanguageManager.AppLanguage.SYSTEM, LanguageManager.AppLanguage.fromTag("fr-FR"))
    }
}
