package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Verifies 100% key and format-specifier parity across EN (default), PT, and ES strings.xml files.
 */
class StringResourcesConsistencyTest {

    private val formatSpecRegex = Regex("%(?:(\\d+)\\$)?[sd]")

    private fun resolveResDir(): File {
        val direct = File("src/main/res")
        if (direct.exists()) return direct
        val fromRoot = File("app/src/main/res")
        if (fromRoot.exists()) return fromRoot
        error("Could not locate app/src/main/res directory from ${File(".").absolutePath}")
    }

    private data class ParsedStrings(
        val strings: Map<String, String>,
        val plurals: Set<String>,
        val arrays: Map<String, Int>
    )

    private fun parseStringsFile(file: File): ParsedStrings {
        assertTrue("Missing strings file: ${file.path}", file.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()

        val strings = linkedMapOf<String, String>()
        val stringNodes = doc.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            val el = stringNodes.item(i) as Element
            strings[el.getAttribute("name")] = el.textContent
        }

        val plurals = linkedSetOf<String>()
        val pluralNodes = doc.getElementsByTagName("plurals")
        for (i in 0 until pluralNodes.length) {
            val el = pluralNodes.item(i) as Element
            plurals.add(el.getAttribute("name"))
        }

        val arrays = linkedMapOf<String, Int>()
        val arrayNodes = doc.getElementsByTagName("string-array")
        for (i in 0 until arrayNodes.length) {
            val el = arrayNodes.item(i) as Element
            val items = el.getElementsByTagName("item").length
            arrays[el.getAttribute("name")] = items
        }

        return ParsedStrings(strings, plurals, arrays)
    }

    private fun extractFormatSpecifiers(value: String): List<String> =
        formatSpecRegex.findAll(value).map { it.value }.sorted().toList()

    @Test
    fun allLocalesHaveExactSameKeysAndFormatPlaceholders() {
        val resDir = resolveResDir()
        val defaultEn = parseStringsFile(File(resDir, "values/strings.xml"))
        val locales = mapOf(
            "values-pt" to parseStringsFile(File(resDir, "values-pt/strings.xml")),
            "values-es" to parseStringsFile(File(resDir, "values-es/strings.xml"))
        )

        assertTrue("Default strings.xml should contain strings", defaultEn.strings.size > 150)

        locales.forEach { (localeName, parsed) ->
            val missingInLocale = defaultEn.strings.keys - parsed.strings.keys
            val extraInLocale = parsed.strings.keys - defaultEn.strings.keys
            assertTrue("Missing keys in $localeName: $missingInLocale", missingInLocale.isEmpty())
            assertTrue("Extra keys in $localeName: $extraInLocale", extraInLocale.isEmpty())

            assertEquals("Plurals mismatch in $localeName", defaultEn.plurals, parsed.plurals)
            assertEquals("String-array sizes mismatch in $localeName", defaultEn.arrays, parsed.arrays)

            defaultEn.strings.forEach { (key, enValue) ->
                val localizedValue = parsed.strings.getValue(key)
                assertEquals(
                    "Format specifiers mismatch for key '$key' in $localeName",
                    extractFormatSpecifiers(enValue),
                    extractFormatSpecifiers(localizedValue)
                )
            }
        }
    }
}
