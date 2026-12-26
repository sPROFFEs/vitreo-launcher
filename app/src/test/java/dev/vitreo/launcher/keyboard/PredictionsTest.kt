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
}
