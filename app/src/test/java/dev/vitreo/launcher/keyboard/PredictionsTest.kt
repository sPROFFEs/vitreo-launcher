package dev.vitreo.launcher.keyboard

import android.text.InputType as T
import android.view.inputmethod.EditorInfo
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class PredictionsTest {
    @Test fun completionPreservesPrefixAndContext() {
        val es = Locale.forLanguageTag("es")
        assertEquals(Suggestion("Hola", "Ho"), Predictions.suggest("Ho", es).first())
        assertEquals("gracias", Predictions.suggest("Muchas ", es).first().word)
        assertEquals("morning", Predictions.suggest("good m", Locale.ENGLISH).first().word)
        assertEquals("TECLADO", Predictions.suggest("TECL", es).first().word)
        assertEquals("Vitreo", Predictions.suggest("Vitreo Vi", es).first().word)
    }

    @Test fun skipPrivateAndStructuredEditors() {
        assertTrue(allowsPredictions(T.TYPE_CLASS_TEXT, 0))
        assertFalse(allowsPredictions(T.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        for (flag in listOf(T.TYPE_TEXT_FLAG_NO_SUGGESTIONS, T.TYPE_TEXT_FLAG_AUTO_COMPLETE,
            T.TYPE_TEXT_VARIATION_PASSWORD, T.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, T.TYPE_TEXT_VARIATION_URI)) {
            assertFalse(allowsPredictions(T.TYPE_CLASS_TEXT or flag, 0))
        }
    }

    @Test fun correctionsRespectCaseAndExclusions() {
        val options = KeyboardOptions(autocorrect = true)
        val es = Locale.forLanguageTag("es")
        fun correct(input: String) = Predictions.automaticEdit(input, es, options, emptyList())?.replacement
        assertEquals("Hola", correct("¿Hloa"))
        assertEquals("gracias", correct("muchas gracais"))
        assertEquals("también", correct("tambien"))
        assertEquals("the", Predictions.automaticEdit("teh", Locale.ENGLISH, options, emptyList())?.replacement)
        for (input in listOf("HLOA", "TeClado", "mail@hloa", "abc.com/hloa", "hola", "123hloa")) {
            assertNull(correct(input))
        }
        assertNull(Predictions.automaticEdit("hloa", es, options, listOf("Hloa")))
        assertNull(Predictions.automaticEdit("hloa", es, options.copy(predictions = false), emptyList()))
        assertNull(Predictions.automaticEdit("hloa", es, KeyboardOptions(), emptyList()))
    }

    @Test fun uniqueCompletionsAndCustomVocabulary() {
        val words = personalWords("  Vitreo  \nvitreo\n\nVitruvio")
        val options = KeyboardOptions(autocomplete = true, completionLength = 4)
        assertEquals(listOf("Vitreo", "Vitruvio"), words)
        assertEquals("Vitreo", Predictions.suggest("Vi", Locale.ENGLISH, words).first().word)
        assertTrue(Predictions.suggest("thank ", Locale.ENGLISH, nextWords = false).isEmpty())
        fun complete(prefix: String) = Predictions.automaticEdit(prefix, Locale.ENGLISH, options, words)?.replacement
        assertNull(complete("Vit"))
        assertNull(complete("Vitr"))
        assertEquals("Vitreo", complete("vitre"))
        assertNull(complete("Vitreo"))
        assertNull(complete("teh"))
        assertEquals("keyboard", complete("keybo"))
    }
    @Test fun correctsOnTapWithoutOverwritingFollowingText() {
        val es = Locale.forLanguageTag("es")
        val item = Predictions.suggest("¡Hloa", es).first()
        assertEquals(Suggestion("Hola", "Hloa"), item)
        assertEquals(WordEdit("Hloa", "Hola "), PredictionCursor("¡Hloa", 5, null).accept(item))
        for (next in listOf(' ', ',', '!')) {
            assertEquals(WordEdit("Hloa", "Hola"), PredictionCursor("¡Hloa", 5, next).accept(item))
        }
        assertNull(PredictionCursor("hola", 4, null).accept(item))
        assertTrue(Predictions.suggest("user@hloa", es).isEmpty())
    }

    @Test fun accentsEditsAndContextInMoreLanguages() {
        val index = WordIndex(listOf("café", "cafetería", "palabra", "pelota", "pelotas", "palabras"))
        val es = Locale.forLanguageTag("es")
        fun guesses(text: String) = Predictions.suggest(text, es, index = index).map { it.word }
        assertTrue("Café" in guesses("Cafe"))
        for (typo in listOf("palbra", "palabraa", "palabraq", "palabrs", "palabraá")) {
            assertTrue(typo, "palabra" in guesses(typo))
        }
        assertEquals("beaucoup", Predictions.suggest("merci ", Locale.FRENCH).first().word)
        assertEquals("عليكم", Predictions.suggest("السلام ", Locale.forLanguageTag("ar")).first().word)
        assertTrue(isDictionaryWord("l’école"))
        assertTrue(isDictionaryWord("नमस्ते"))
        assertFalse(isDictionaryWord("bad@word"))
        assertEquals("İzmir", Predictions.suggest("İz", Locale.forLanguageTag("tr"),
            index = WordIndex(listOf("izmir"))).first().word)
    }

    @Test fun extendedIndexNeverAutoAppliesAmbiguousFuzzyChoices() {
        val index = WordIndex(listOf("journey", "journal", "journeys", "form", "from"))
        val options = KeyboardOptions(autocorrect = true, autocomplete = true, completionLength = 4)
        fun edit(word: String) = Predictions.automaticEdit(word, Locale.ENGLISH, options, emptyList(), index)?.replacement
        assertNull(edit("jour"))
        assertNull(edit("from"))
        assertNull(edit("journel"))
        assertEquals("journal", edit("journa"))
        assertEquals("journey", edit("joureny"))
        assertNull(edit("foo/joureny"))
    }

    @Test fun actualSpanishDictionaryProtectsValidWordsAndOffersAccents() {
        val words = java.io.File("src/main/assets/keyboard/words/es.txt").readLines()
        val index = WordIndex(words)
        val locale = Locale.forLanguageTag("es")
        for (valid in listOf("esta", "como", "estas", "si", "porque")) {
            assertNull(Predictions.automaticEdit(valid, locale, KeyboardOptions(autocorrect = true), emptyList(), index))
        }
        assertEquals("también", Predictions.suggest("tambien", locale, index = index).first().word)
        assertTrue(Predictions.suggest("tambi", locale, index = index).none { it.word == "tambien" })
        fun corrected(word: String) = Predictions.automaticEdit(word, locale,
            KeyboardOptions(autocorrect = true), emptyList(), index)?.replacement
        assertEquals("gracias", corrected("graciass"))
        assertEquals("teclado", corrected("tecllado"))
        assertEquals("Corazón", corrected("Corazon"))
        assertNull(corrected("graciasss"))
        assertNull(corrected("perro"))
        assertTrue(Predictions.suggest("corazo", locale, index = index).any { it.word == "corazón" })
        assertTrue(Predictions.suggest("hloa", locale, listOf("Hloa"), index = index).none { it.word == "hola" })
    }
}
