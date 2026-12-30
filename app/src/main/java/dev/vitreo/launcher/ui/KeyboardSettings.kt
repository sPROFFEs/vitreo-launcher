package dev.vitreo.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import dev.vitreo.launcher.keyboard.KeyboardSizing
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions as FieldOptions
import dev.vitreo.launcher.keyboard.personalWords
import dev.vitreo.launcher.keyboard.isDictionaryWord
import dev.vitreo.launcher.keyboard.lookupKey
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import dev.vitreo.launcher.keyboard.KeyboardCatalog
import dev.vitreo.launcher.keyboard.keyboardPrefs
import dev.vitreo.launcher.keyboard.selectedProfiles
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.vitreo.launcher.keyboard.KeyboardOptions
import dev.vitreo.launcher.keyboard.VitreoKeyboard
import kotlin.math.roundToInt

@Composable
internal fun KeyboardSettings() {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(InputMethodManager::class.java) }
    val component = remember(context) { ComponentName(context, VitreoKeyboard::class.java) }
    var enabled by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(KeyboardOptions.read(context)) }
    fun save(next: KeyboardOptions) {
        if (next != config) {
            config = next
            next.save(context)
        }
    }
    LifecycleResumeEffect(context) {
        fun refresh() {
            enabled = manager.enabledInputMethodList.any { it.component == component }
            val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            selected = id != null && ComponentName.unflattenFromString(id) == component
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, observer)
        refresh()
        onPauseOrDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    IosSectionLabel("Vitreo Keyboard")
    IosGroup {
        IosRow("Manage keyboards", if (enabled) "Enabled" else "Enable") {
            runCatching { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                .onFailure { Toast.makeText(context, "Open Keyboard settings in Android", Toast.LENGTH_LONG).show() }
        }
        IosDivider()
        IosRow("Choose keyboard", if (selected) "Vitreo" else "Select", enabled = enabled) {
            manager.showInputMethodPicker()
        }
    }
    SettingsFootnote("Enable Vitreo Keyboard in Android, then choose it for all apps. To turn it off, choose another keyboard and disable Vitreo in Manage keyboards. Typing stays on this device. Vitreo stores recent emoji and words you save explicitly.")
    if (selected) {
        var sample by remember { mutableStateOf("") }
        OutlinedTextField(sample, { sample = it.take(160) }, label = { Text("Try your keyboard") },
            modifier = Modifier.fillMaxWidth(), maxLines = 3)
    }
    IosSectionLabel("Appearance")
    IosGroup {
        IosSegmented(listOf("Home", "Light", "Dark", "Cyber"), config.style, Modifier.padding(12.dp)) {
            save(config.copy(style = it))
        }
    }
    SettingsFootnote("Home follows your launcher theme. Reopen the keyboard to apply changes.")
    IosSectionLabel("Language & layout")
    IosGroup {
        KeyboardLanguages()
        IosDivider()
        IosToggleRow("Number row", config.digits) { save(config.copy(digits = it)) }
        IosToggleRow("Full-screen landscape editor", config.fullscreen) { save(config.copy(fullscreen = it)) }
    }
    var orientation by remember { mutableIntStateOf(0) }
    val sizing = if (orientation == 0) config.portrait else config.landscape
    fun resize(value: KeyboardSizing) {
        save(if (orientation == 0) config.copy(portrait = value) else config.copy(landscape = value))
    }
    IosSectionLabel("Size & position")
    IosGroup {
        IosSegmented(listOf("Portrait", "Landscape"), orientation, Modifier.padding(12.dp)) { orientation = it }
        SettingsSlider("Height", sizing.height.toFloat(), "${sizing.height}%", 50f..150f) {
            resize(sizing.copy(height = it.roundToInt()))
        }
        SettingsSlider("Letter size", sizing.font.toFloat(), "${sizing.font}%", 50f..150f) {
            resize(sizing.copy(font = it.roundToInt()))
        }
        SettingsSlider("Bottom offset", sizing.bottom.toFloat(), "${sizing.bottom} dp", 0f..60f) {
            resize(sizing.copy(bottom = it.roundToInt()))
        }
        IosRow("Reset this orientation") { resize(KeyboardSizing()) }
    }
    SettingsFootnote("Height and letter size are limited to fit the screen. The bottom offset adds space above Android navigation.")
    IosSectionLabel("Key spacing")
    IosGroup {
        SettingsSlider("Horizontal", config.gap.toFloat(), "${config.gap} dp", 0f..10f) {
            save(config.copy(gap = it.roundToInt()))
        }
        SettingsSlider("Vertical", config.vertical.toFloat(), "${config.vertical} dp", 0f..10f) {
            save(config.copy(vertical = it.roundToInt()))
        }
    }
    IosSectionLabel("One-handed mode")
    IosGroup {
        IosSegmented(listOf("Full", "Left", "Right"), config.hand, Modifier.padding(12.dp)) { save(config.copy(hand = it)) }
        if (config.hand != 0) SettingsSlider("Width", config.width.toFloat(), "${config.width}%", 70f..90f) {
            save(config.copy(width = it.roundToInt()))
        }
    }
    IosSectionLabel("Offline typing")
    IosGroup {
        IosToggleRow("Offline word suggestions", config.predictions) { save(config.copy(predictions = it)) }
        if (config.predictions) {
            IosToggleRow("Next word suggestions", config.nextWords) { save(config.copy(nextWords = it)) }
            IosToggleRow("Auto-correct on Space", config.autocorrect) { save(config.copy(autocorrect = it)) }
            IosToggleRow("Complete on Space", config.autocomplete) { save(config.copy(autocomplete = it)) }
            if (config.autocomplete) {
                SettingsSlider("Minimum letters", config.completionLength.toFloat(), config.completionLength.toString(), 3f..8f) {
                    save(config.copy(completionLength = it.roundToInt()))
                }
            }
        }
        PersonalDictionary()
    }
    SettingsFootnote("Tap a suggestion to replace or finish a word. Space edits are optional. Press Backspace immediately to undo. Turning off offline suggestions also stops automatic edits. Vitreo suppresses Android’s spell-check underlines while active. Some apps check spelling themselves.")
    IosSectionLabel("Space bar label")
    IosGroup {
        IosSegmented(listOf("Language", "Space", "Blank"), config.spaceLabel, Modifier.padding(12.dp)) { save(config.copy(spaceLabel = it)) }
        IosToggleRow("Space returns to letters", config.spaceReturns) { save(config.copy(spaceReturns = it)) }
        IosToggleRow("Private field indicator", config.privateIndicator) { save(config.copy(privateIndicator = it)) }
    }
    IosSectionLabel("Utility key")
    IosGroup {
        IosSegmented(listOf("Emoji", "Comma", "Off"), config.utility, Modifier.padding(12.dp)) { save(config.copy(utility = it)) }
    }
    IosSectionLabel("Key hints & feedback")
    IosGroup {
        if (!config.digits) IosToggleRow("Number hints", config.numberHints) { save(config.copy(numberHints = it)) }
        IosToggleRow("Symbol hints", config.symbolHints) { save(config.copy(symbolHints = it)) }
        IosToggleRow("Include accents with hints", config.mergeHints) { save(config.copy(mergeHints = it)) }
        IosToggleRow("Key previews", config.preview) { save(config.copy(preview = it)) }
        IosToggleRow("Key sounds", config.sounds) { save(config.copy(sounds = it)) }
        IosToggleRow("Haptic feedback", config.haptic) { save(config.copy(haptic = it)) }
        SettingsSlider("Long press", config.delay.toFloat(), "${config.delay} ms", 100f..700f) {
            save(config.copy(delay = it.roundToInt()))
        }
    }
    IosSectionLabel("Typing")
    IosGroup {
        IosToggleRow("Always show capital letters", config.fixedCaps) { save(config.copy(fixedCaps = it)) }
        IosToggleRow("Auto-capitalization", config.autoCaps) { save(config.copy(autoCaps = it)) }
        IosToggleRow("Double-space period", config.doubleSpace) { save(config.copy(doubleSpace = it)) }
        IosRow("Reset keyboard appearance & typing") { save(KeyboardOptions()) }
    }
    SettingsFootnote("Hold Space and slide to move the cursor. Hold a letter for accents. Double-tap Shift for Caps Lock. Tap the globe to cycle languages. Hold it for the Android keyboard picker.")
}

@Composable
private fun KeyboardLanguages() {
    val context = LocalContext.current
    val keyboard = remember(context) { KeyboardCatalog(context) }
    val catalog = keyboard.profiles
    var selected by remember { mutableStateOf(context.selectedProfiles()) }
    var open by remember { mutableStateOf(false) }
    val titles = catalog.filter { it.id in selected }.joinToString(", ") { it.name }
    IosRow("Languages", titles.ifBlank { "System" }) { open = true }
    if (!open) return
    var query by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(selected) }
    val local = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val searchable = remember(catalog, local) {
        catalog.sortedBy { it.locale.getDisplayName(java.util.Locale.ENGLISH) }.associateWith {
            listOf(it.name, it.locale.getDisplayName(java.util.Locale.ENGLISH), it.locale.getDisplayName(local),
                it.title, it.tag).joinToString(" ") { label -> lookupKey(label.lowercase()) }
        }
    }
    val results = remember(query, searchable) {
        val term = lookupKey(query.trim().lowercase())
        searchable.filterValues { term in it }.keys.toList()
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Keyboard languages") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true,
                    label = { Text("Search languages or layouts") })
                TextButton(onClick = { pending = emptyList() }) {
                    Text(if (pending.isEmpty()) "Following system" else "Use system language")
                }
                LazyColumn(Modifier.heightIn(max = 350.dp)) {
                    items(results, key = { it.id }) { profile ->
                        val checked = profile.id in pending
                        Row(Modifier.fillMaxWidth().toggleable(checked) {
                            pending = if (checked) pending - profile.id else pending + profile.id
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked, null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(profile.name)
                                val detail = if (keyboard.hasDictionary(profile)) " · Offline dictionary" else ""
                                Text(profile.title + detail, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                selected = pending
                context.keyboardPrefs().edit().putString("profiles", selected.joinToString(","))
                    .remove("currentProfile").apply()
                open = false
            }) { Text("Done (${pending.size})") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}

@Composable
private fun PersonalDictionary() {
    val context = LocalContext.current
    val prefs = remember(context) { context.keyboardPrefs() }
    var saved by remember { mutableStateOf(prefs.getString("personalWords", "").orEmpty()) }
    var open by remember { mutableStateOf(false) }
    IosRow("Personal dictionary", personalWords(saved).size.toString()) { open = true }
    if (!open) return
    var draft by remember { mutableStateOf(saved) }
    val words = remember(draft) { personalWords(draft) }
    val invalid = words.size > 500 || words.any { it.length > 40 || !isDictionaryWord(it) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Personal dictionary") },
        text = {
            OutlinedTextField(
                value = draft, onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
                keyboardOptions = FieldOptions(autoCorrectEnabled = false),
                label = { Text("One word per line") }, isError = invalid,
                supportingText = {
                    Text(if (invalid) "Use up to 500 words, up to 40 characters each. Letters, accents and apostrophes are allowed."
                         else "Add or edit words here. Delete a line to remove a word.")
                }
            )
        },
        confirmButton = {
            TextButton(enabled = !invalid, onClick = {
                saved = words.joinToString("\n")
                prefs.edit().putString("personalWords", saved).apply()
                open = false
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
