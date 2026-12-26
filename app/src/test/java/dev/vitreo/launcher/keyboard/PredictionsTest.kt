package dev.vitreo.launcher.keyboard

import android.text.InputType as T
import android.view.inputmethod.EditorInfo
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class PredictionsTest {
    @Test fun completionPreservesPrefixAndContext() {
        val es = Locale.forLanguageTag("es")
        assertEquals(Suggestion("Hola", "la"), Predictions.suggest("Ho", es).first())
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
}
