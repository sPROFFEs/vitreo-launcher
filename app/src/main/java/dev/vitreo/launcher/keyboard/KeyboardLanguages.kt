package dev.vitreo.launcher.keyboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal data class Profile(val tag: String, val layout: String, val title: String, val mapping: String) {
    val id = "$tag/$layout"
    val locale = Locale.forLanguageTag(tag)
    val dictionary = when {
        tag == "pt-BR" -> "pt_br"
        locale.language == "nb" -> "no"
        locale.language == "fil" -> "tl"
        locale.language == "sr" && locale.script != "Latn" -> null
        else -> tag.substringBefore('-')
    }
    val name by lazy {
        when {
            tag == "und-fonipa" -> "International Phonetic Alphabet"
            tag.startsWith("zh-") -> "中文 · Zhengma"
            else -> locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
        }
    }
}

internal fun JSONArray.strings() = List(length()) { getString(it) }

internal fun parseProfiles(data: String, extra: JSONObject): List<Profile> =
    profiles(JSONArray(data)) + profiles(extra.getJSONArray("profiles"))

private fun profiles(source: JSONArray): List<Profile> {
    return List(source.length()) { index ->
        val p = source.getJSONArray(index)
        Profile(p.getString(0), p.getString(1), p.getString(2), p.getString(3))
    }
}

internal fun List<Profile>.match(locale: Locale): Profile {
    // Regional defaults precede alternate layouts such as Dvorak and Colemak.
    val language = when (locale.language) {
        "no" -> "nb"
        "tl" -> "fil"
        else -> locale.language
    }
    val all = filter { it.locale.language == language }
    val matches = all.filter { it.locale.script == locale.script }.ifEmpty { all }
    return matches.firstOrNull { locale.country.isNotEmpty() && it.locale.country == locale.country }
        ?: matches.firstOrNull() ?: first()
}

internal class Language(val profile: Profile, data: JSONObject, mappings: JSONObject) {
    val rows = data.getJSONArray("rows").let { lines -> List(lines.length()) { lines.getJSONArray(it).strings() } }
    val supportsCaps = profile.locale.language !in listOf("zh", "ja", "ko") &&
        rows.any { row -> row.any { it.first().isLowerCase() } }
    private val shift = data.getJSONObject("shift")
    private val popup = data.getJSONObject("popup")
    private val local = mappings.optJSONObject(profile.mapping)
    private val defaults = mappings.optJSONObject("default")

    fun upper(key: String) = shift.optString(key, key.uppercase(profile.locale))
    fun alternatives(key: String): List<String> {
        val mapped = popup.optJSONArray(key) ?: local?.optJSONArray(key) ?: defaults?.optJSONArray(key)
        return mapped?.strings()?.takeIf { it.isNotEmpty() } ?: variants(key).map(Char::toString)
    }
}

internal fun Context.keyboardAsset(name: String) =
    assets.open("keyboard/$name.json").bufferedReader().use { it.readText() }

internal class KeyboardCatalog(private val context: Context) {
    private val extra by lazy { JSONObject(context.keyboardAsset("extra")) }
    val profiles by lazy { parseProfiles(context.keyboardAsset("profiles"), extra) }
    private val dictionaries by lazy { extra.getJSONArray("dictionaries").strings().toSet() }
    fun hasDictionary(profile: Profile) = profile.dictionary in dictionaries
    private val layouts by lazy { JSONObject(context.keyboardAsset("layouts")) }
    private val popups by lazy {
        JSONObject(context.keyboardAsset("popups")).apply {
            val mappings = extra.getJSONObject("popups")
            for (key in mappings.keys()) put(key, mappings.getJSONObject(key))
        }
    }
    val telex by lazy { JSONObject(context.keyboardAsset("telex")) }
    fun language(profile: Profile) = Language(profile,
        layouts.optJSONObject(profile.layout) ?: extra.getJSONObject("layouts").getJSONObject(profile.layout), popups)
}

internal fun Context.selectedProfiles(): List<String> = with(keyboardPrefs()) {
    val legacy = when (getInt("language", 0)) {
        1 -> "en-US/qwerty"
        2 -> "es-ES/spanish"
        else -> ""
    }
    getString("profiles", legacy).orEmpty().split(',').filter(String::isNotBlank).distinct()
}
