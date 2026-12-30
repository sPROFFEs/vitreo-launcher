package dev.vitreo.launcher

import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.view.inputmethod.EditorInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vitreo.launcher.keyboard.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class KeyboardDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun androidRecognizesSpellCheckerSuppression() {
        val ime = context.getSystemService(InputMethodManager::class.java).inputMethodList
            .single { it.packageName == context.packageName }
        assertTrue(ime.suppressesSpellChecker())
    }

    @Test fun typingAtRealEditorBoundaries() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val field = EditText(context)
            field.setText("Hloa, Ana")
            field.setSelection(4)
            val connection = requireNotNull(field.onCreateInputConnection(EditorInfo()))
            val cursor = requireNotNull(connection.predictionCursor())
            val item = Predictions.suggest(cursor.before, Locale.forLanguageTag("es")).first()
            assertTrue(connection.replaceBeforeCursor(requireNotNull(cursor.accept(item))))
            assertEquals("Hola, Ana", field.text.toString())
            field.setSelection(1, 3)
            assertNull(connection.predictionCursor())
            field.setSelection(2)
            assertNull(connection.predictionCursor())
        }
    }

    @Test fun packagedDictionariesAndRegionalProfiles() {
        val catalog = KeyboardCatalog(context)
        val words = context.assets.open("keyboard/words/es.txt").bufferedReader().use { WordIndex(it.readLines()) }
        assertTrue(Predictions.suggest("corazo", Locale.forLanguageTag("es"), index = words).any { it.word == "corazón" })
        val profiles = catalog.profiles
        for (tag in listOf("id", "he", "nl", "pt-BR", "sr-Latn", "ko", "vi")) {
            assertTrue(tag, catalog.hasDictionary(profiles.match(Locale.forLanguageTag(tag))))
        }
        assertEquals(294, profiles.map { it.id }.distinct().size)
    }
}
