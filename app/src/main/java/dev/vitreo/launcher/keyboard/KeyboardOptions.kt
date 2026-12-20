package dev.vitreo.launcher.keyboard

import android.content.Context
import android.content.res.Configuration

internal fun Context.keyboardPrefs() = getSharedPreferences("keyboard", Context.MODE_PRIVATE)

internal data class KeyboardOptions(
    val style: Int, val height: Int, val gap: Int, val delay: Int,
    val digits: Boolean, val haptic: Boolean, val autoCaps: Boolean, val doubleSpace: Boolean
) {
    companion object {
        fun read(context: Context) = with(context.keyboardPrefs()) {
            KeyboardOptions(getInt("style", 0).coerceIn(0, 3),
                getInt("height", 54).coerceIn(44, 66), getInt("gap", 5).coerceIn(2, 9),
                getInt("delay", 340).coerceIn(200, 600), getBoolean("digits", false),
                getBoolean("haptic", true), getBoolean("autoCaps", true), getBoolean("doubleSpace", true))
        }
    }

    fun save(context: Context) {
        context.keyboardPrefs().edit().putInt("style", style)
            .putInt("height", height).putInt("gap", gap).putInt("delay", delay)
            .putBoolean("digits", digits).putBoolean("haptic", haptic)
            .putBoolean("autoCaps", autoCaps).putBoolean("doubleSpace", doubleSpace).apply()
    }

    fun resolvedStyle(context: Context): Int {
        if (style != 0) return style
        val prefs = context.keyboardPrefs()
        if (prefs.getBoolean("cyber", false)) return 3
        val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return prefs.getInt("interface", 0).takeIf { it in 1..2 } ?: if (dark) 2 else 1
    }
}
