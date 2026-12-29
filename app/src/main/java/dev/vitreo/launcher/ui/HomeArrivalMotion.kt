package dev.vitreo.launcher.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import dev.vitreo.launcher.core.homeArrivalOffset
import dev.vitreo.launcher.core.homeArrivalProgress

data class HomeArrivalEnvironment(
    val progress: State<Float>, val width: Float, val height: Float, val enabled: Boolean,
    val appDepth: State<Float>, val launchOrigin: String?,
)
val LocalHomeArrival = staticCompositionLocalOf {
    HomeArrivalEnvironment(mutableStateOf(1f), 0f, 0f, false, mutableStateOf(0f), null)
}

@Composable
fun homeArrival(center: Offset, iconSize: Float, entryId: String, origin: State<Offset>? = null): Modifier {
    val motion = LocalHomeArrival.current
    if (!motion.enabled) return Modifier
    return Modifier.graphicsLayer {
        // Observe the page position only during an unlock. A settled workspace
        // does not need to recompose its tiles on every frame of a page swipe.
        val timeline = motion.progress.value
        val p = if (timeline < 1f) {
            val point = center + (origin?.value ?: Offset.Zero)
            val progress = homeArrivalProgress(point.x, point.y, motion.width, motion.height, timeline)
            val offset = homeArrivalOffset(point.x, point.y, motion.width, motion.height, iconSize, progress)
            translationX = offset.x
            translationY = offset.y
            progress
        } else {
            translationX = 0f
            translationY = 0f
            1f
        }
        val appSettle = if (entryId == motion.launchOrigin) motion.appDepth.value * .045f else 0f
        scaleX = .9f + .1f * p - appSettle
        scaleY = scaleX
        alpha = (p * 5f).coerceIn(0f, 1f)
    }
}
