package dev.vitreo.launcher.keyboard

import android.view.inputmethod.InputConnection

/** The caller has just verified the original text at the cursor. A rejected
 * deletion must never be followed by the replacement (which duplicates text). */
internal fun InputConnection.replaceBeforeCursor(edit: WordEdit): Boolean {
    beginBatchEdit()
    try {
        if (edit.original.isNotEmpty() && !deleteSurroundingText(edit.original.length, 0)) return false
        if (commitText(edit.replacement, 1)) return true
        if (edit.original.isNotEmpty()) commitText(edit.original, 1)
        return false
    } finally {
        endBatchEdit()
    }
}

internal fun InputConnection.tryPeriod(): Boolean {
    val context = try { getSurroundingText(2, 1, 0) } catch (_: RuntimeException) { null } ?: return false
    val cursor = context.selectionStart
    if (cursor != context.selectionEnd || cursor !in 2..context.text.length) return false
    val text = context.text
    if (!text[cursor - 2].isLetterOrDigit() || text[cursor - 1] != ' ') return false
    if (text.getOrNull(cursor)?.isWhitespace() == false) return false
    return replaceBeforeCursor(WordEdit(" ", ". "))
}

internal data class PredictionCursor(val before: String, val position: Int, val following: Char?) {
    fun accept(suggestion: Suggestion): WordEdit? {
        if (!before.endsWith(suggestion.original)) return null
        val space = if (following == null) " " else ""
        return WordEdit(suggestion.original, suggestion.word + space)
    }
}

internal fun InputConnection.predictionCursor(): PredictionCursor? {
    val context = try { getSurroundingText(192, 1, 0) } catch (_: RuntimeException) { null } ?: return null
    val cursor = context.selectionStart
    if (cursor != context.selectionEnd || cursor !in 0..context.text.length) return null
    val following = context.text.getOrNull(cursor)
    if (following != null && (following.isWordPart() || following.isDigit() || following in "_@/")) return null
    return PredictionCursor(context.text.take(cursor).toString(), context.offset + cursor, following)
}
