package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalDocumentsTest {

    @Test
    fun parseTypeFallsBackToTermsOfUse() {
        assertEquals(LegalDocuments.DocType.TERMS_OF_USE, LegalDocuments.parseType(null))
        assertEquals(LegalDocuments.DocType.TERMS_OF_USE, LegalDocuments.parseType("invalid"))
        assertEquals(LegalDocuments.DocType.PRIVACY_POLICY, LegalDocuments.parseType("privacy"))
        assertEquals(LegalDocuments.DocType.OPEN_SOURCE_LICENSES, LegalDocuments.parseType("licenses"))
    }

    @Test
    fun allDocumentsContainNonEmptySections() {
        LegalDocuments.DocType.values().forEach { type ->
            val doc = LegalDocuments.getDocument(type)
            assertTrue(doc.title.isNotBlank())
            assertTrue(doc.sections.isNotEmpty())
            doc.sections.forEach { section ->
                assertTrue(section.title.isNotBlank())
                assertTrue(section.body.isNotBlank())
            }
        }
    }

    @Test
    fun privacyPolicyMentionsLgpdAndFutureOptIn() {
        val privacy = LegalDocuments.getDocument(LegalDocuments.DocType.PRIVACY_POLICY)
        val fullText = privacy.subtitle + "\n" + privacy.sections.joinToString("\n") { it.body }
        assertTrue(fullText.contains("LGPD"))
        assertTrue(fullText.contains("nuvem", ignoreCase = true))
        assertTrue(fullText.contains("consentimento", ignoreCase = true))
    }
}
