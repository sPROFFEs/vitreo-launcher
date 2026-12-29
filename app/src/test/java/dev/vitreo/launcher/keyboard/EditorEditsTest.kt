package dev.vitreo.launcher.keyboard

import android.view.inputmethod.InputConnection
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class EditorEditsTest {
    private val calls = mutableListOf<String>()

    private fun editor(delete: Boolean, commit: Boolean) = Proxy.newProxyInstance(
        javaClass.classLoader, arrayOf(InputConnection::class.java)
    ) { _, method, args ->
        when (method.name) {
            "beginBatchEdit", "endBatchEdit" -> { calls.add(method.name); true }
            "deleteSurroundingText" -> { calls.add("delete ${args[0]}"); delete }
            "commitText" -> { calls.add("commit ${args[0]}"); commit }
            else -> error(method.name)
        }
    } as InputConnection

    @Test fun failedDeleteNeverAppendsAReplacement() {
        assertFalse(editor(false, true).replaceBeforeCursor(WordEdit("teh", "the ")))
        assertEquals(listOf("beginBatchEdit", "delete 3", "endBatchEdit"), calls)
    }

    @Test fun rejectedReplacementAttemptsToRestoreOriginalInSameBatch() {
        assertFalse(editor(true, false).replaceBeforeCursor(WordEdit("teh", "the ")))
        assertEquals(listOf("beginBatchEdit", "delete 3", "commit the ", "commit teh", "endBatchEdit"), calls)
    }

    @Test fun insertionDoesNotDeleteAnything() {
        assertTrue(editor(false, true).replaceBeforeCursor(WordEdit("", "가")))
        assertEquals(listOf("beginBatchEdit", "commit 가", "endBatchEdit"), calls)
    }
}
