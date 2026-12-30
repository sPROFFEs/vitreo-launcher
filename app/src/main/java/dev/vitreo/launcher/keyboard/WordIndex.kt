package dev.vitreo.launcher.keyboard

import java.text.Normalizer
import java.util.Locale

internal fun Char.isWordPart() = isLetter() || category == CharCategory.NON_SPACING_MARK ||
    category == CharCategory.COMBINING_SPACING_MARK || this == '\'' || this == '’'

internal fun isDictionaryWord(value: String) = value.firstOrNull()?.isLetter() == true &&
    value.all { it.isWordPart() } && value.last() !in "'’"

private val accents = Regex("\\p{Mn}+")

// Folding is for ranking only. Never infer an automatic edit from a missing accent.
internal fun lookupKey(word: String): String {
    val key = word.replace('’', '\'')
    if (key.all { it.code < 128 }) return key
    if (key.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }) return key
    return Normalizer.normalize(key, Normalizer.Form.NFD).replace(accents, "")
}

/** Immutable per-language index. Construction and fuzzy matching run off the IME thread. */
internal class WordIndex(words: List<String>) {
    private val byFrequency = words.distinct()
    private val keys = byFrequency.map(::lookupKey)
    private val sorted = byFrequency.sorted()
    private val initials = keys.indices.groupBy { keys[it].first() }.mapValues { it.value.toIntArray() }

    operator fun contains(word: String) = sorted.binarySearch(word) >= 0

    // Space must only inspect the first two hits, even for a very common prefix.
    fun completions(prefix: String): Sequence<String> {
        val i = sorted.binarySearch(prefix)
        val start = if (i < 0) -i - 1 else i
        return sorted.subList(start, sorted.size).asSequence().takeWhile { it.startsWith(prefix) }.take(2)
    }

    fun nearby(lower: String, protectedWord: Boolean): List<String> {
        val query = lookupKey(lower)
        if (query.isEmpty()) return emptyList()
        val candidates = initials[query.first()] ?: return emptyList()
        val results = ArrayList<String>(3)
        val valid = protectedWord || lower in this
        var accent: String? = null
        var typo: String? = null
        for (i in candidates) {
            val word = byFrequency[i]
            if (word == lower) continue
            val key = keys[i]
            when {
                key == query && !protectedWord && accent == null && query == lower -> accent = word
                key.length > query.length && key.startsWith(query) -> if (results.size < 3) results.add(word)
                !valid && typo == null && query.length >= 4 &&
                    oneEdit(query, key) -> typo = word
            }
            if (results.size == 3 && (accent != null || query.length < 3)) break
        }
        if (typo != null) results.add(minOf(results.size, 2), typo)
        if (accent != null) results.add(0, accent)
        return results
    }

    private fun oneEdit(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
        return when {
            a.length > b.length -> a.regionMatches(i + 1, b, i, b.length - i)
            a.length < b.length -> b.regionMatches(i + 1, a, i, a.length - i)
            i == a.length -> false
            a.regionMatches(i + 1, b, i + 1, a.length - i - 1) -> true
            else -> i < a.lastIndex && a[i] == b[i + 1] && a[i + 1] == b[i] &&
                a.regionMatches(i + 2, b, i + 2, a.length - i - 2)
        }
    }
}

internal fun String.matchCase(prefix: String, locale: Locale): String = when {
    prefix.length > 1 && prefix.all { it.isUpperCase() } -> uppercase(locale)
    prefix.firstOrNull()?.isUpperCase() == true -> replaceFirstChar { it.titlecase(locale) }
    else -> this
}
