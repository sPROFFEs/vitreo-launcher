package dev.vitreo.launcher.keyboard

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Locale

class LanguageTest {
    private fun data(name: String) = File("src/main/assets/keyboard/$name.json").readText()
    private val extra = JSONObject(data("extra"))
    private val catalog = parseProfiles(data("profiles"), extra)
    private val layouts = JSONObject(data("layouts"))
    private val popups = JSONObject(data("popups")).apply {
        val added = extra.getJSONObject("popups")
        for (k in added.keys()) put(k, added.getJSONObject(k))
    }
    private fun language(p: Profile) = Language(p, layouts.optJSONObject(p.layout) ?: extra.getJSONObject("layouts").getJSONObject(p.layout), popups)

    @Test fun allProfilesHavePrintableKeysAndControls() {
        assertEquals(294, catalog.map { it.id }.distinct().size)
        assertEquals(135, catalog.map { it.layout }.distinct().size)
        catalog.forEach { p ->
            val lang = language(p)
            assertTrue(lang.rows.size in 3..4)
            assertTrue(lang.rows.all { it.isNotEmpty() })
            val keys = rows(Layer.Letters, false, false, 1, lang).flatten()
            listOf(SHIFT, DELETE, RETURN, PICKER, SPACE).forEach { control ->
                assertEquals(p.id, 1, keys.count { it == control })
            }
            lang.rows.flatten().forEach {
                assertTrue(p.id, it.isNotEmpty() && lang.upper(it).isNotEmpty())
                assertFalse(lang.alternatives(it).contains(""))
            }
        }
    }

    @Test fun regionalDefaultsAndFallback() {
        fun match(tag: String) = catalog.match(Locale.forLanguageTag(tag))
        assertEquals("sr-Latn", match("sr-Latn-RS").tag)
        assertNull(match("sr-Cyrl").dictionary)
        assertEquals("pt_br", match("pt-BR").dictionary)
        assertEquals("fil", match("tl").tag)
        assertEquals("no", match("no").dictionary)
        assertEquals("nl", match("nl-BE").tag)
        assertTrue("ẹ" in language(match("yo")).alternatives("e"))
        assertTrue(language(match("ml")).rows.flatten().contains("്"))
        assertTrue("ሁ" in language(match("am")).alternatives("ሀ"))
        assertEquals("spanish", match("es-MX").layout)
        assertEquals("azerty", match("fr-FR").layout)
        assertEquals("swiss_german", match("de-CH").layout)
        assertEquals("qwerty", match("zz-ZZ").layout)
        assertEquals("İ", language(match("tr")).upper("i"))
        assertEquals("ア", language(match("ja")).upper("あ"))
        assertEquals("á", language(match("es")).alternatives("a").first())
        assertEquals("ض", language(match("ar")).rows.first().first())
    }

    @Test fun dictionariesAreReachableAndPackaged() {
        val names = extra.getJSONArray("dictionaries").strings()
        assertEquals(54, names.distinct().size)
        for (code in names) {
            assertTrue(code, catalog.any { it.dictionary == code })
            val words = File("src/main/assets/keyboard/words/$code.txt").readLines()
            assertTrue(code, words.size in 100..20000)
            assertEquals(code, words.size, words.distinct().size)
            assertTrue(code, words.all { it.isNotBlank() })
        }
    }

    @Test fun composition() {
        assertEquals("가", hangul('ㄱ', 'ㅏ')?.text)
        assertEquals("한", hangul('하', 'ㄴ')?.text)
        assertEquals("과", hangul('고', 'ㅏ')?.text)
        assertEquals("하나", hangul('한', 'ㅏ')?.text)
        assertEquals("が", kana('か', "\u3099")?.text)
        assertEquals("ấ", telex("â", "s", JSONObject(data("telex")))?.text)
        assertEquals("一", JSONObject(data("zh-a")).getJSONArray("a").getString(0))
    }
}
