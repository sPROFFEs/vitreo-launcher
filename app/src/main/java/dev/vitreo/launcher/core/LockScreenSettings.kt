package dev.vitreo.launcher.core

/** Portable appearance only. Activation and authentication never belong in a layout backup. */
data class LockScreenSettings(
    val theme: Int = 0, // Follow Home, iOS, Cyberpunk
    val clockSize: Float = 104f,
    val clockStyle: Int = 0, // Rounded, light, bold, serif, mono, condensed; append-only IDs
    val clockHeight: Float = 1f,
    val clockColor: Int = 0xfff5f8ff.toInt(),
    val glassClock: Boolean = true,
    val showDate: Boolean = true,
    val showBattery: Boolean = true,
    val showAlarm: Boolean = true,
    val notificationCount: Boolean = false,
    val showNotifications: Boolean = true,
    val idleTimeoutSeconds: Int = 10,
    val wallpaper: Int = -1, // Follow Home or a built-in collection item
    val dim: Float = .18f,
    val immersive: Boolean = false,
    val showSystemUnlock: Boolean = false, // Optional shortcut to the real keyguard; never app authentication.
    val depthEffect: Boolean = false, // Experimental, local person segmentation; safe fallback to the normal clock.
    val widgetPlacement: Int = 0, // Automatic, below clock, bottom; append-only IDs.
    val widgetsReversed: Boolean = false,
    val showFlashlight: Boolean = true,
    val showCamera: Boolean = true,
) {
    fun sanitized() = copy(theme = theme.coerceIn(0, 2),
        idleTimeoutSeconds = idleTimeoutSeconds.takeIf { it in listOf(5, 10, 15, 30) } ?: 10,
        clockSize = if (clockSize.isFinite()) clockSize.coerceIn(72f, 132f) else 104f,
        clockStyle = clockStyle.coerceIn(0, 5),
        widgetPlacement = widgetPlacement.coerceIn(0, 2),
        clockHeight = if (clockHeight.isFinite()) clockHeight.coerceIn(1f, 2.4f) else 1f,
        clockColor = clockColor or 0xff000000.toInt(),
        wallpaper = wallpaper.coerceIn(-1, WALLPAPER_NAMES.lastIndex), dim = if (dim.isFinite()) dim.coerceIn(0f, .65f) else .18f)

    fun appearance(home: Appearance): Appearance = home.copy(
        themePreset = when (theme) { 1 -> 0; 2 -> 1; else -> home.themePreset },
        usePhoto = wallpaper == -1 && home.usePhoto,
        palette = if (wallpaper == -1) home.palette else wallpaper,
        wallpaperDim = dim, cyberImmersive = immersive,
    )

    /** Classic renders a solid, unstretched clock without overwriting modern preferences. */
    fun presentation(home: Appearance): LockScreenSettings {
        val safe = sanitized()
        return if (safe.appearance(home).let { it.themePreset == 0 && it.iosClassic })
            safe.copy(glassClock = false, clockHeight = 1f) else safe
    }
}

/** A deliberate upward drag; distance/velocity in dp so every Pixel has the same threshold. */
object LockScreenGesture {
    const val TOP_GAP_DP = 22
    const val MAX_DRAG_DP = 300f

    // Ease out into the last stretch of a swipe. Never push the date or clock
    // through the top of the scroll viewport, even if Android freezes this frame.
    fun progress(distance: Float): Float {
        val remaining = 1f - (distance / MAX_DRAG_DP).coerceIn(0f, 1f)
        return 1f - remaining * remaining * remaining
    }

    // A card stack borrows only the extra stretch selected in the editor when
    // possible. Keep the date fixed and reserve room for at least one full row.
    fun clockHeightPx(natural: Int, preferred: Int, available: Int, rows: Float, density: Float): Int {
        val n = rows.coerceIn(0f, 2f)
        if (n == 0f) return preferred
        val relaxed = preferred - (preferred - natural).coerceAtLeast(0) * (.34f * n)
        val room = available - 88f * density * n
        val minimum = minOf(natural.toFloat(), 76f * density, preferred.toFloat())
        return minOf(relaxed, room).coerceAtLeast(minimum).toInt()
    }

    fun liftDp(progress: Float) = (TOP_GAP_DP - 6) * progress

    enum class Handoff { Reset, Hold, Restore }

    fun handoff(interactive: Boolean, resumed: Boolean, authenticating: Boolean) = when {
        !interactive -> Handoff.Reset
        authenticating || !resumed -> Handoff.Hold
        else -> Handoff.Restore
    }

    fun commits(distance: Float, velocity: Float): Boolean = distance.isFinite() && velocity.isFinite() && velocity > -450f &&
        (distance >= 112f || distance >= 48f && velocity >= 850f)
}
