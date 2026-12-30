package dev.vitreo.launcher.keyboard

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType as T
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo as E
import android.view.inputmethod.InputMethodManager
import org.json.JSONObject
import android.view.inputmethod.InputConnection
import java.io.IOException
import kotlinx.coroutines.*

internal fun initialLayer(type: Int) = when (type and T.TYPE_MASK_CLASS) {
    T.TYPE_CLASS_NUMBER, T.TYPE_CLASS_PHONE, T.TYPE_CLASS_DATETIME -> Layer.Pad
    else -> Layer.Letters
}

internal fun plainProse(type: Int) = type and T.TYPE_MASK_CLASS == T.TYPE_CLASS_TEXT &&
    type and T.TYPE_MASK_VARIATION in listOf(T.TYPE_TEXT_VARIATION_NORMAL, T.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        T.TYPE_TEXT_VARIATION_LONG_MESSAGE, T.TYPE_TEXT_VARIATION_EMAIL_SUBJECT, T.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT)

internal fun enterAction(options: Int): Int {
    if (options and E.IME_FLAG_NO_ENTER_ACTION != 0) return E.IME_ACTION_NONE
    return options and E.IME_MASK_ACTION
}

internal fun privateEditor(type: Int, options: Int): Boolean {
    if (options and E.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return true
    val variation = type and T.TYPE_MASK_VARIATION
    return when (type and T.TYPE_MASK_CLASS) {
        T.TYPE_CLASS_NUMBER -> variation == T.TYPE_NUMBER_VARIATION_PASSWORD
        T.TYPE_CLASS_TEXT -> variation in listOf(T.TYPE_TEXT_VARIATION_PASSWORD,
            T.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, T.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        else -> false
    }
}

class VitreoKeyboard : InputMethodService() {
    private var board: KeyboardView? = null
    private var visibleEditor: E? = null
    private lateinit var config: KeyboardOptions
    private var layer = Layer.Letters
    private var shift = Shift.Off
    private val catalog by lazy { KeyboardCatalog(this) }
    private lateinit var language: Language
    private val spanish get() = language.profile.locale.language == "es"
    private var rotation = emptyList<Profile>()
    private var code = ""
    private var dictionary: Pair<Char, JSONObject>? = null
    private var lastShift = 0L
    private val doubleSpace = DoubleSpaceShortcut()
    private var sensitive = false
    private var type = 0
    private var action = E.IME_ACTION_NONE

    override fun onEvaluateFullscreenMode() =
        keyboardPrefs().getBoolean("fullscreen", false) && super.onEvaluateFullscreenMode()

    override fun onCreateInputView(): View = KeyboardView(this).also {
        board = it
        visibleEditor = null
        it.input = { key ->
            press(key)
            scheduleSuggestions()
        }
        // Emoji such as 🌐 are also keyboard control labels. Commit them literally.
        it.insertEmoji = { emoji ->
            doubleSpace.reset()
            layer == Layer.Emoji && currentInputConnection?.commitText(emoji, 1) == true
        }
        it.picker = ::picker
        it.chooseCandidate = { word ->
            if (code.isNotEmpty()) {
                currentInputConnection?.commitText(word, 1)
                clearCode()
            } else acceptSuggestion(word)
        }
        it.moveCursor = { delta ->
            doubleSpace.reset()
            undo = null
            skipNextSpace = false
            finishCode()
            repeat(kotlin.math.abs(delta)) {
                sendDownUpKeyEvents(if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
            }
        }
    }.inputSurface()

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val view = board ?: return
        if (!view.isShown || isFullscreenMode) return
        outInsets.contentTopInsets += view.previewRoom
        outInsets.visibleTopInsets += view.previewRoom
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_VISIBLE
    }

    override fun onStartInputView(info: E, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val options = KeyboardOptions.read(this)
        personal = personalWords(keyboardPrefs().getString("personalWords", "").orEmpty())
        val previous = visibleEditor
        visibleEditor = info
        // Never carry cursor-relative edits or space timing across editor connections.
        undo = null
        skipNextSpace = false
        doubleSpace.reset()
        if (restarting && previous != null && previous.packageName == info.packageName &&
            previous.fieldId == info.fieldId && previous.inputType == info.inputType &&
            previous.imeOptions == info.imeOptions && config == options) {
            // Some editors restart their connection during typing. Keep the existing key views
            // and the active gesture while resetting composition for the new connection.
            clearCode()
            updateCaps()
            scheduleSuggestions()
            return
        }
        config = options
        type = info.inputType
        sensitive = privateEditor(type, info.imeOptions)
        action = enterAction(info.imeOptions)
        layer = initialLayer(type)
        lastShift = 0
        shift = Shift.Off
        clearCode()
        val byId = catalog.profiles.associateBy { it.id }
        rotation = selectedProfiles().mapNotNull { byId[it] }.ifEmpty {
            listOf(catalog.profiles.match(resources.configuration.locales[0]))
        }
        val id = keyboardPrefs().getString("currentProfile", null)
        language = catalog.language(rotation.find { it.id == id } ?: rotation.first())
        updateCaps()
        render()
    }

    private fun clearCode() {
        code = ""
        displayed = null
        board?.showCandidates(emptyList())
    }

    private fun finishCode() {
        if (code.isNotEmpty()) currentInputConnection?.finishComposingText()
        clearCode()
    }

    private fun showCode(value: String) {
        code = value
        currentInputConnection?.setComposingText(value, 1)
        if (value.isEmpty()) {
            clearCode()
            return
        }
        val prefix = value.first()
        if (dictionary?.first != prefix) dictionary = prefix to JSONObject(keyboardAsset("zh-$prefix"))
        board?.showCandidates(dictionary?.second?.optJSONArray(value)?.strings().orEmpty())
    }

    private fun picker() {
        finishCode()
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }

    private fun nextLanguage() {
        if (rotation.size < 2) return picker()
        finishCode()
        val next = rotation[(rotation.indexOf(language.profile) + 1) % rotation.size]
        language = catalog.language(next)
        keyboardPrefs().edit().putString("currentProfile", next.id).apply()
        layer = Layer.Letters
        shift = Shift.Off
        updateCaps()
        render()
    }

    private fun compose(text: String): Boolean {
        if (layer != Layer.Letters || !plainProse(type) || text.length != 1) return false
        val connection = currentInputConnection ?: return false
        val locale = language.profile.locale.language
        if (locale == "zh" && text[0] in 'a'..'z') {
            if (code.length == 4) finishCode()
            showCode(code + text)
            return true
        }
        if (locale !in listOf("vi", "ko", "ja")) return false
        val before = connection.getTextBeforeCursor(if (locale == "vi") 3 else 1, 0)?.toString() ?: return false
        val edit = when (locale) {
            "vi" -> telex(before, text, catalog.telex)
            "ko" -> hangul(before.lastOrNull() ?: return false, text[0])
            else -> kana(before.lastOrNull() ?: return false, text)
        } ?: return false
        if (!connection.getSelectedText(0).isNullOrEmpty()) return false
        if (edit.count > before.length) return false
        return connection.replaceBeforeCursor(WordEdit(before.takeLast(edit.count), edit.text))
    }

    private var personal = emptyList<String>()
    private data class Undo(val edit: WordEdit, val cursor: Int, val insertedSpace: Boolean = false)
    private var undo: Undo? = null
    private var skipNextSpace = false
    private val predictionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pendingSuggestions: Job? = null

    private fun predictionsEnabled(): Boolean {
        val editor = visibleEditor ?: return false
        return layer == Layer.Letters && config.predictions && allowsPredictions(type, editor.imeOptions) &&
            language.profile.locale.language !in listOf("zh", "ja")
    }

    private var activeDictionary: String? = null
    private var index: WordIndex? = null
    private var loading: Job? = null
    private data class Candidates(val cursor: PredictionCursor, val words: List<Suggestion>)
    private var displayed: Candidates? = null

    private fun prepareDictionary() {
        val profile = language.profile
        val id = profile.dictionary.takeIf { catalog.hasDictionary(profile) }
        if (id == activeDictionary) return
        loading?.cancel()
        index = null
        activeDictionary = id
        if (id == null) return
        loading = predictionScope.launch {
            index = withContext(Dispatchers.IO) {
                try {
                    assets.open("keyboard/words/$id.txt").bufferedReader().use { WordIndex(it.readLines()) }
                } catch (_: IOException) { null }
            }
        }
    }

    private fun scheduleSuggestions() {
        pendingSuggestions?.cancel()
        if (!predictionsEnabled()) return
        val connection = currentInputConnection ?: return
        prepareDictionary()
        val locale = language.profile.locale
        val saved = personal
        val nextWords = config.nextWords
        pendingSuggestions = predictionScope.launch {
            delay(50)
            loading?.join()
            val loaded = index
            val result = withContext(Dispatchers.IO) {
                connection.predictionCursor()?.let { cursor ->
                    Candidates(cursor, Predictions.suggest(cursor.before, locale, saved, nextWords, loaded))
                }
            }
            displayed = result
            board?.showCandidates(result?.words.orEmpty().map { it.word })
        }
    }

    private fun acceptSuggestion(word: String) {
        if (!predictionsEnabled()) return
        val connection = currentInputConnection ?: return
        val shown = displayed ?: return
        val suggestion = shown.words.find { it.word == word } ?: return
        // A slow editor can still show the last result after typing or moving the cursor.
        if (connection.predictionCursor() != shown.cursor) return
        val edit = shown.cursor.accept(suggestion) ?: return
        if (!connection.replaceBeforeCursor(edit)) return
        doubleSpace.reset()
        skipNextSpace = false
        undo = Undo(edit, shown.cursor.position + edit.replacement.length - edit.original.length,
            insertedSpace = shown.cursor.following == null)
        displayed = null
        updateCaps()
        scheduleSuggestions()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
                                   candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        scheduleSuggestions()
    }

    override fun onDestroy() {
        predictionScope.cancel()
        super.onDestroy()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        pendingSuggestions?.cancel()
        undo = null
        visibleEditor = null
        clearCode()
        board?.cancelGestures()
        super.onFinishInputView(finishingInput)
    }

    private fun render() {
        val label = when (action) {
            E.IME_ACTION_GO -> if (spanish) "Ir" else "Go"
            E.IME_ACTION_SEARCH -> if (spanish) "Buscar" else "Search"
            E.IME_ACTION_SEND -> if (spanish) "Enviar" else "Send"
            E.IME_ACTION_NEXT -> if (spanish) "Sig." else "Next"
            E.IME_ACTION_PREVIOUS -> if (spanish) "Ant." else "Prev"
            E.IME_ACTION_DONE -> if (spanish) "OK" else "Done"
            else -> if (spanish) "intro" else "return"
        }
        board?.render(config, language, layer, type, label, shift, sensitive, predictionsEnabled())
        scheduleSuggestions()
    }

    private fun updateCaps() {
        if (shift == Shift.Locked) return
        val flags = type and (T.TYPE_TEXT_FLAG_CAP_SENTENCES or T.TYPE_TEXT_FLAG_CAP_WORDS or T.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        shift = if (language.supportsCaps && plainProse(type) && config.autoCaps && flags != 0 &&
            (currentInputConnection?.getCursorCapsMode(flags) ?: 0) != 0) Shift.Once else Shift.Off
        board?.updateShift(shift)
    }

    private fun editAtCursor(connection: InputConnection, previous: Undo?): Boolean {
        val text = try { connection.getSurroundingText(64, 1, 0) } catch (_: RuntimeException) { null }
            ?: return false
        if (text.selectionStart !in 0..text.text.length || text.selectionStart != text.selectionEnd) return false
        val following = text.text.getOrNull(text.selectionEnd)
        if (previous == null && following != null && !following.isWhitespace()) return false
        val before = text.text.take(text.selectionStart).toString()
        val edit = if (previous != null) {
            if (previous.cursor != text.offset + text.selectionStart || !before.endsWith(previous.edit.replacement)) return false
            WordEdit(previous.edit.replacement, previous.edit.original)
        } else {
            // An incomplete index could make a common prefix look unique.
            if (loading?.isActive == true) return false
            val match = Predictions.automaticEdit(before, language.profile.locale, config, personal, index) ?: return false
            WordEdit(match.original, match.replacement + " ")
        }
        if (!connection.replaceBeforeCursor(edit)) return false
        if (previous == null) {
            undo = Undo(edit, text.offset + text.selectionStart + edit.replacement.length - edit.original.length)
        } else {
            skipNextSpace = true
            doubleSpace.reset()
        }
        updateCaps()
        return true
    }

    private fun press(key: String) {
        val connection = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val secondShift = now - lastShift < 350 && lastShift != 0L
        val secondSpace = doubleSpace.onKey(key, now)
        lastShift = if (key == SHIFT && !secondShift) now else 0
        val previous = undo
        undo = null
        val shouldEdit = key == SPACE && !skipNextSpace && !secondSpace && (config.autocorrect || config.autocomplete)
        skipNextSpace = false
        if (predictionsEnabled()) {
            // A tap on a suggestion may already have supplied the separator.
            if (key == SPACE && previous?.insertedSpace == true) {
                val cursor = connection.predictionCursor()
                if (cursor?.position == previous.cursor && cursor.before.endsWith(previous.edit.replacement)) {
                    doubleSpace.reset()
                    return
                }
            }
            if (key == DELETE && previous != null && editAtCursor(connection, previous)) return
            if (shouldEdit && editAtCursor(connection, null)) return
        }
        when (key) {
            PICKER -> nextLanguage()
            SHIFT -> {
                shift = when {
                    secondShift -> Shift.Locked
                    shift == Shift.Off -> Shift.Once
                    else -> Shift.Off
                }
                board?.updateShift(shift)
            }
            "123", "ABC", "#+=", EMOJI -> {
                finishCode()
                layer = when (key) {
                    "123" -> Layer.Numbers
                    "ABC" -> Layer.Letters
                    "#+=" -> Layer.Symbols
                    else -> Layer.Emoji
                }
                render()
            }
            DELETE -> if (code.isNotEmpty()) showCode(code.dropLast(1)) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            RETURN -> {
                finishCode()
                if (action !in E.IME_ACTION_GO..E.IME_ACTION_PREVIOUS || !connection.performEditorAction(action)) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                }
                updateCaps()
            }
            else -> {
                val text = when {
                    key == SPACE -> " "
                    shift != Shift.Off && layer == Layer.Letters -> language.upper(key)
                    else -> key
                }
                if (compose(text)) {
                    updateCaps()
                    return
                }
                if (code.isNotEmpty()) finishCode()
                val shortcut = secondSpace && config.doubleSpace && plainProse(type) && connection.tryPeriod()
                if (!shortcut) connection.commitText(text, 1)
                updateCaps()
                if (config.spaceReturns && key == SPACE && layer in listOf(Layer.Numbers, Layer.Symbols)) {
                    layer = Layer.Letters
                    render()
                }
            }
        }
    }
}
