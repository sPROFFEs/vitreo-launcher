package dev.vitreo.launcher.ui

import android.app.AlarmManager
import android.content.*
import android.os.BatteryManager
import android.os.PowerManager
import android.text.format.DateFormat
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.vitreo.launcher.core.Appearance
import dev.vitreo.launcher.core.LockScreenGesture
import dev.vitreo.launcher.data.ControlCenterController
import dev.vitreo.launcher.data.SystemBridge
import dev.vitreo.launcher.graphics.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

private data class LockBackdrop(val frame: WallpaperFrame, val bitmap: android.graphics.Bitmap)

/** Also used by the editor: one layout, the same type sizing, materials and privacy in both modes. */
@Composable
fun LockScreenSurface(home: Appearance, preview: Boolean, busy: Boolean, message: String?,
    onUnlock: () -> Unit, onSystemLock: () -> Unit, onCamera: () -> Unit, onEmergency: () -> Unit,
    onEditClock: (() -> Unit)? = null, onClockHeight: ((Float) -> Unit)? = null,
    editorHeader: (@Composable () -> Unit)? = null, onSystemUnlock: (() -> Unit)? = null,
    onNotification: (String) -> Unit = {}, onEditWidgets: (() -> Unit)? = null,
    onRemoveWidget: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var interactive by remember { mutableStateOf(context.getSystemService(PowerManager::class.java).isInteractive) }
    var saving by remember { mutableStateOf(context.getSystemService(PowerManager::class.java).isPowerSaveMode) }
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val initialBattery = remember(context) { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    var battery by remember { mutableIntStateOf(((initialBattery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 /
        (initialBattery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)).coerceIn(0, 100)) }
    var charging by remember { mutableStateOf((initialBattery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0) }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                interactive = c.getSystemService(PowerManager::class.java).isInteractive
                saving = c.getSystemService(PowerManager::class.java).isPowerSaveMode
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    battery = (intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale).coerceIn(0, 100)
                    charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver); lifecycle.removeObserver(observer) }
    }
    val options = home.lockScreen.presentation(home)
    // Android pauses this activity while its last frame is still visible under Keyguard.
    // Stop background work via active, but keep the material until the display turns off.
    val appearance = options.appearance(home).copy(reducedEffects = home.reducedEffects || saving || !interactive)
    val cyber = appearance.themePreset == 1
    val active = resumed && interactive
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active) { now = System.currentTimeMillis(); delay(60_000L - now % 60_000L) }
    }
    val haptic = LocalHapticFeedback.current
    val metrics = LocalDensity.current
    var viewport by remember { mutableStateOf(Viewport()) }
    val ambient = cyberAmbientPhase(appearance, active)
    val store = remember(context) { WallpaperStore(context.applicationContext) }
    // Publish the glass source and rendered wallpaper together. During an editor
    // change the previous pair stays visible, including its matching depth mask.
    val backdrop by produceState<LockBackdrop?>(null, store, viewport, metrics.density,
        appearance.usePhoto, appearance.palette, appearance.photoTransform, appearance.wallpaperDim, cyber) {
        val width = viewport.width.toInt()
        val height = viewport.height.toInt()
        if (width <= 1 || height <= 1) return@produceState
        if (value != null) delay(100)
        value = try {
            withContext(Dispatchers.IO) {
                val source = store.load(appearance.usePhoto, appearance.palette, appearance.photoTransform, width, height)
                ensureActive()
                LockBackdrop(source, HomeBackground.render(source, appearance, width, height, metrics.density))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // The solid background must still leave the clock and unlock gesture usable.
        } catch (_: OutOfMemoryError) {
            null
        }
    }
    val frame = backdrop?.frame
    val background = backdrop?.bitmap
    val wallpaperAlpha = animateFloatAsState(if (background == null) 0f else 1f,
        tween(if (appearance.reducedEffects) 0 else 150), label = "lockWallpaper")
    val depthMask by key(options.depthEffect, frame) {
        produceState<android.graphics.Bitmap?>(null) {
            val source = frame?.sharp
            if (options.depthEffect && source != null)
                value = withTimeoutOrNull(5_000) { DepthWallpaper.mask(context, source) }
        }
    }
    val foreground by key(depthMask, background) {
        produceState<android.graphics.Bitmap?>(null) {
            val mask = depthMask; val source = frame?.sharp; val rendered = background
            if (mask != null && source != null && rendered != null)
                value = withContext(Dispatchers.Default) {
                    try { DepthWallpaper.foreground(mask, source, rendered) }
                    catch (_: RuntimeException) { null }
                    catch (_: OutOfMemoryError) { null }
                }
        }
    }
    var depthRoot by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var depthClock by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var clockRestBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val arrival = remember { Animatable(if (interactive && appearance.reducedEffects) 1f else 0f) }
    LaunchedEffect(interactive, resumed, home.reducedEffects, saving) {
        if (!interactive) arrival.snapTo(0f)
        else if (appearance.reducedEffects) arrival.snapTo(1f)
        else if (!resumed) return@LaunchedEffect
        else arrival.animateTo(1f, spring(dampingRatio = 1f, stiffness = 300f))
    }
    val drag = remember { mutableFloatStateOf(0f) }
    val progress = remember { derivedStateOf { LockScreenGesture.progress(drag.floatValue) } }
    fun wallpaperScale() = if (appearance.reducedEffects) 1f else
        1f + progress.value * .042f + (1f - arrival.value) * .025f
    val controlsMotion = Modifier.graphicsLayer {
        val p = progress.value
        alpha = arrival.value * (1f - p * .82f)
        if (!appearance.reducedEffects) translationY = -8.dp.toPx() * p
    }
    var dragSettle by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    fun settle(releaseVelocity: Float = 0f) {
        dragSettle?.cancel()
        dragSettle = scope.launch {
            val start = drag.floatValue
            // A critically damped spring cannot cross zero when v >= -sqrt(k) * x.
            val speed = releaseVelocity.coerceIn(-20f * start, 650f)
            animate(start, 0f, initialVelocity = speed, animationSpec =
                if (appearance.reducedEffects) tween(0) else spring(dampingRatio = 1f, stiffness = 500f)
            ) { value, _ -> drag.floatValue = value.coerceIn(0f, LockScreenGesture.MAX_DRAG_DP) }
        }
    }
    LaunchedEffect(interactive, resumed, busy, message) {
        when (LockScreenGesture.handoff(interactive, resumed, busy)) {
            LockScreenGesture.Handoff.Reset -> {
                dragSettle?.cancel()
                drag.floatValue = 0f
            }
            LockScreenGesture.Handoff.Hold -> dragSettle?.cancel()
            LockScreenGesture.Handoff.Restore -> if (drag.floatValue > 0f) settle()
        }
    }
    val glassShaderReady = rememberGlassShaderReadiness { active && !busy && arrival.value >= .999f && drag.floatValue <= .001f }
    // A dismissal request can open Android's credential entry directly. When the
    // fingerprint shortcut is enabled, let the native lock screen offer its sensors.
    val systemHandoff = onSystemUnlock.takeIf { options.showSystemUnlock }
    val onCurrentUnlock by rememberUpdatedState(systemHandoff ?: onUnlock)
    val unlockGesture = if (onEditClock != null || busy || !active) Modifier else Modifier.pointerInput(appearance.reducedEffects, metrics.density) {
        val velocity = VelocityTracker()
        var distance = 0f
        var startOffset = 0f
        detectVerticalDragGestures(
            onDragStart = {
                dragSettle?.cancel()
                distance = 0f
                velocity.resetTracking()
                startOffset = drag.floatValue
            },
            onVerticalDrag = { change, delta ->
                change.consume()
                // Resume the visual position if a spring is interrupted, but only
                // count movement from this gesture toward authentication.
                distance = (distance - delta / metrics.density).coerceIn(-startOffset, LockScreenGesture.MAX_DRAG_DP)
                velocity.addPosition(change.uptimeMillis, change.position)
                drag.floatValue = (startOffset + distance).coerceAtMost(LockScreenGesture.MAX_DRAG_DP)
            },
            onDragCancel = { settle() },
            onDragEnd = {
                val speed = -velocity.calculateVelocity().y / metrics.density
                if (LockScreenGesture.commits(distance, speed)) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    // Keep the swipe transform throughout the credential transition.
                    // A preview has no authentication callback to restore it.
                    onCurrentUnlock()
                    if (preview) settle(speed)
                } else settle(speed.takeIf { it.isFinite() } ?: 0f)
            })
    }
    val controller = remember(context) { ControlCenterController(context) }
    var cameraId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(active, preview) {
        if (active && !preview) {
            cameraId = withContext(Dispatchers.IO) { controller.discoverTorch() }
            controller.start(cameraId)
        } else controller.stop()
    }
    DisposableEffect(controller) { onDispose { controller.stop() } }
    val device = controller.state
    val lockNotices = remember {
        SystemBridge.state.map { it.copy(media = dev.vitreo.launcher.data.NowPlaying()) }.distinctUntilChanged()
    }
    val bridge by lockNotices.collectAsState(initial = dev.vitreo.launcher.data.BridgeState())
    val notices = remember(bridge.notices) { dev.vitreo.launcher.data.lockNotices(bridge.notices) }
    val hasNotices = bridge.access && bridge.connected && notices.isNotEmpty()
    val visibleRows = when {
        !hasNotices || onEditClock != null -> 0
        options.showNotifications -> minOf(2, notices.size)
        options.notificationCount -> 1
        else -> 0
    }
    val cardRows = animateFloatAsState(visibleRows.toFloat(),
        if (appearance.reducedEffects) snap() else spring(dampingRatio = 1f, stiffness = 330f),
        label = "Lock clock notification space")
    val alarm = remember(now / 60_000) { context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }
    var localMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { localMessage = message }
    val palette = CyberColors.forFaction(appearance.cyberFaction)
    VitreoTheme(style = 2, preset = appearance.themePreset, appearance = appearance) {
        CompositionLocalProvider(LocalGlass provides GlassEnvironment(frame, viewport, appearance, drag, glassShaderReady), LocalCyberPhase provides ambient, LocalCyberPalette provides palette, LocalGlassContentColor provides Color.White) {
            Box(Modifier.fillMaxSize().background(Color(0xff101b2b)).onGloballyPositioned { depthRoot = it }.onSizeChanged {
                viewport = Viewport(it.width.toFloat(), it.height.toFloat())
            }.testTag("lock_screen")) {
                background?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = wallpaperScale(); scaleY = scaleX
                    alpha = arrival.value * wallpaperAlpha.value
                }.testTag("lock_wallpaper"), contentScale = ContentScale.Crop) }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .40f), Color.Transparent, Color.Black.copy(alpha = .42f)))))
                if (cyber && options.immersive && active && !appearance.reducedEffects) CyberAmbient()
                Column(Modifier.fillMaxSize().windowInsetsPadding(if (appearance.homeStatusBar) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom) else WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (editorHeader != null) editorHeader()
                    else if (appearance.homeStatusBar) LockScreenStatusBar(preview, onSystemLock, Modifier.graphicsLayer { alpha = arrival.value })
                    else Box(Modifier.fillMaxWidth().height(32.dp).testTag("lock_header"), contentAlignment = Alignment.Center) {
                        if (preview) TextButton(onClick = onSystemLock, modifier = Modifier.testTag("lock_close")) { Text("Close preview", color = Color.White) }
                        else IconButton(onClick = onSystemLock, modifier = Modifier.size(44.dp, 32.dp).testTag("lock_close")) {
                            StatusLock(Modifier.size(16.dp, 21.dp).testTag("lock_glyph"), "Use system lock screen", Color.White)
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(unlockGesture).testTag("lock_swipe").padding(horizontal = 22.dp)) {
                      val lockContentHeight = maxHeight
                      val tall = !cyber && options.clockHeight > 1.05f
                      val editing = onEditClock != null
                      val bottomWidgets = options.widgetPlacement == 2 || options.widgetPlacement == 0 && tall
                      val widgetRoom = if (editing || !(options.showAlarm || options.showBattery)) 0.dp
                          else if (cyber) 76.dp else 70.dp
                      val clockLimit = (lockContentHeight - 56.dp - widgetRoom -
                          (if (editing) 0.dp else if (cyber) 58.dp else 16.dp)).coerceAtLeast(76.dp)
                      // Only the editor scrolls the entire column. On the lock screen
                      // the card list receives exactly the space left by the clock.
                      val contentArea = if (editing) Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                          else Modifier.fillMaxHeight()
                      Column(Modifier.fillMaxWidth().then(contentArea).graphicsLayer {
                          val p = progress.value
                          alpha = arrival.value * (1f - .78f * p)
                          if (!appearance.reducedEffects) {
                              transformOrigin = TransformOrigin(.5f, 0f)
                              translationY = ((1f - arrival.value) * 16f - LockScreenGesture.liftDp(p)) * density
                              scaleX = 1f - .045f * p
                              scaleY = scaleX
                          }
                      },
                          horizontalAlignment = Alignment.CenterHorizontally) {
                       Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(LockScreenGesture.TOP_GAP_DP.dp))
                        if (options.showDate) Text(SimpleDateFormat(if (cyber) "EEEE, MMMM d" else "EEE MMM d", Locale.ENGLISH).format(Date(now)),
                            color = Color(options.clockColor), fontSize = 19.sp, fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        val canStretch = onClockHeight != null && !cyber && !appearance.iosClassic
                        val outline = RoundedCornerShape(16.dp)
                        Box(Modifier.fillMaxWidth().then(if (onEditClock != null)
                            Modifier.border(1.dp, Color.White.copy(alpha = .56f), outline) else Modifier)) {
                            LockClock(now, appearance, Modifier.fillMaxWidth()
                                .then(if (onEditClock != null) Modifier
                                    .clickable(onClickLabel = "Edit clock font and color", onClick = onEditClock)
                                    .testTag("lock_edit_clock") else Modifier)
                                .padding(bottom = if (canStretch) 12.dp else 0.dp)
                                .heightIn(max = clockLimit)
                                .padding(vertical = 2.dp).onGloballyPositioned {
                                depthClock = it
                                depthRoot?.takeIf { root -> root.isAttached }?.let { root -> clockRestBounds = root.localBoundingBoxOf(it, clipBounds = false) }
                            }, notificationRows = cardRows)
                            if (canStretch) {
                                ClockResizeHandle(options.clockHeight, checkNotNull(onClockHeight), Modifier.align(Alignment.BottomEnd))
                            }
                        }
                       }
                       if (bottomWidgets) Spacer(Modifier.weight(1f))
                        if (options.showBattery || options.showAlarm || onEditWidgets != null) {
                            Box(Modifier.fillMaxWidth().padding(top = 12.dp)
                                .then(if (onEditWidgets != null) Modifier.border(1.dp, Color.White.copy(alpha = .45f), RoundedCornerShape(18.dp))
                                    .clickable(onClickLabel = "Edit lock screen widgets", onClick = onEditWidgets) else Modifier)
                                .testTag("lock_widget_area")) {
                                if (!options.showBattery && !options.showAlarm) TextButton(onClick = { onEditWidgets?.invoke() },
                                    modifier = Modifier.align(Alignment.Center).heightIn(min = 54.dp).testTag("lock_add_widgets")) {
                                    Text("Add Widgets", color = Color.White)
                                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                                    val order = if (options.widgetsReversed) listOf("alarm", "battery") else listOf("battery", "alarm")
                                    order.filter { if (it == "battery") options.showBattery else options.showAlarm }.forEach { kind ->
                                        Box(Modifier.weight(1f).testTag("lock_widget:$kind")) {
                                            if (kind == "battery") LockAccessory(if (charging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryFull,
                                                "$battery%", "${if (charging) "Charging, " else ""}$battery percent battery", Modifier.fillMaxWidth(), battery, charging, saving)
                                            else LockAccessory(Icons.Outlined.Alarm,
                                                alarm?.let { DateFormat.getTimeFormat(context).format(Date(it)) } ?: "No alarm",
                                                alarm?.let { "Next alarm ${DateFormat.getTimeFormat(context).format(Date(it))}" } ?: "No alarm set", Modifier.fillMaxWidth())
                                            if (onRemoveWidget != null) IconButton(onClick = { onRemoveWidget(kind) },
                                                modifier = Modifier.align(Alignment.TopStart).size(32.dp).testTag("lock_remove_widget:$kind")) {
                                                Icon(Icons.Outlined.RemoveCircle, "Remove $kind widget", Modifier.size(20.dp), tint = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (!bottomWidgets) Spacer(Modifier.weight(1f))
                        Column(Modifier.fillMaxWidth().then(if (appearance.reducedEffects) Modifier else
                            Modifier.animateContentSize(spring(dampingRatio = 1f, stiffness = 330f),
                                alignment = Alignment.BottomCenter))) {
                        if (visibleRows > 0) Spacer(Modifier.height(12.dp))
                        if (options.showNotifications && hasNotices && !editing) {
                            LockNotificationCards(notices, Modifier.heightIn(max = 260.dp)) {
                                if (!preview) onNotification(it) else localMessage = "Unlock to view notifications."
                            }
                        } else if (options.notificationCount && hasNotices && !editing) {
                            GlassPanel(Modifier.fillMaxWidth().testTag("lock_notifications"), radius = 24f, tint = .22f) {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                    LauncherSymbol(Icons.Outlined.NotificationsNone, null, tint = Color.White)
                                    Column(Modifier.padding(start = 12.dp)) {
                                        Text(if (notices.size == 1 && notices.first().count == 1) "1 notification" else "${notices.sumOf { it.count }} notifications", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("Unlock to view", color = Color.White.copy(alpha = .7f), fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        }
                        if (cyber) Text("IDENTITY VERIFICATION // ANDROID", color = palette.cyan.copy(alpha = .7f),
                            fontFamily = CyberFont, fontSize = 12.sp, modifier = Modifier.padding(top = 22.dp))
                      }
                    }
                    if (onEditClock != null) Spacer(Modifier.height(96.dp)) else {
                    val notice = localMessage
                    if (notice != null) Text(notice, color = Color.White, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp).testTag("lock_message"))
                    Row(controlsMotion.fillMaxWidth().padding(horizontal = 26.dp, vertical = 10.dp).testTag("lock_shortcuts"), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        if (options.showFlashlight) LockShortcut(if (device.torchOn) Icons.Outlined.FlashlightOff else Icons.Outlined.FlashlightOn,
                            if (device.torchOn) "Turn flashlight off" else "Turn flashlight on", "lock_flashlight", active = device.torchOn) {
                            if (preview) localMessage = "Flashlight is available on the real lock screen."
                            else if (!controller.toggleTorch()) localMessage = "Flashlight is unavailable."
                        }
                        else Spacer(Modifier.size(54.dp))
                        Column(Modifier.weight(1f).then(unlockGesture), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (systemHandoff != null) {
                                val fingerprint = remember(context) { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT) }
                                IconButton(onClick = systemHandoff, enabled = !busy,
                                    modifier = Modifier.size(60.dp).testTag("lock_system_unlock")) {
                                    Icon(if (fingerprint) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
                                        "Use system unlock", Modifier.size(38.dp), tint = if (cyber) palette.cyan else Color.White)
                                }
                            } else {
                                Icon(Icons.Outlined.KeyboardArrowUp, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(22.dp))
                                Text(if (cyber) "SWIPE UP // AUTHENTICATE" else "Swipe up to unlock",
                                    color = Color.White.copy(alpha = .9f), fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                        if (options.showCamera) LockShortcut(Icons.Outlined.PhotoCamera, "Secure camera", "lock_camera", onClick = onCamera)
                        else Spacer(Modifier.size(54.dp))
                    }
                    Row(controlsMotion.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onEmergency, modifier = Modifier.weight(1f)) {
                            Text(if (preview) "Emergency preview" else "System / Emergency", color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
                        }
                        TextButton(onClick = onUnlock, enabled = !busy, modifier = Modifier.weight(1f).testTag("lock_unlock")) {
                            Text(if (busy) "Continue on Android…" else "Use PIN or password", color = Color.White, fontSize = 13.sp)
                        }
                    }
                    if (!cyber) Box(controlsMotion.padding(bottom = 8.dp).size(126.dp, 5.dp)
                        .background(Color.White.copy(alpha = .86f), CircleShape))
                    }
                }
                if (options.depthEffect) foreground?.let { image ->
                    LockDepthLayer(image, depthClock, depthRoot, clockRestBounds,
                        scale = { wallpaperScale() },
                        opacity = { arrival.value * wallpaperAlpha.value * (1f - progress.value) },
                        modifier = Modifier.matchParentSize().testTag("lock_depth_layer"))
                }
            }
        }
    }
}

@Composable
internal fun lockClockFont(cyber: Boolean, style: Int): FontFamily = remember(cyber, style) {
        if (style == 3) FontFamily.Serif
        else if (style == 4) FontFamily.Monospace
        else if (style == 5) FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)))
        else if (cyber && style != 1) CyberFont
        else if (!cyber && style == 0) FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create("sans-serif-rounded", android.graphics.Typeface.NORMAL)))
        else FontFamily.SansSerif
}

@Composable
private fun ClockResizeHandle(height: Float, onHeight: (Float) -> Unit, modifier: Modifier) {
    val currentHeight by rememberUpdatedState(height)
    val changeHeight by rememberUpdatedState(onHeight)
    val travel = with(LocalDensity.current) { 115.dp.toPx() }
    Canvas(modifier.size(48.dp).testTag("lock_clock_resize").semantics {
        contentDescription = "Clock height"
        progressBarRangeInfo = ProgressBarRangeInfo(height, 1f..2.4f)
        setProgress { changeHeight(it.coerceIn(1f, 2.4f)); true }
    }.pointerInput(travel) {
        var stretch = 1f
        detectVerticalDragGestures(
            onDragStart = { stretch = currentHeight },
            onVerticalDrag = { change, delta ->
                change.consume()
                stretch = (stretch + delta / travel).coerceIn(1f, 2.4f)
                changeHeight(stretch)
            },
        )
    }) {
        val right = size.width - 5.dp.toPx()
        val bottom = size.height - 5.dp.toPx()
        val radius = 9.dp.toPx()
        val corner = Path().apply {
            moveTo(right, bottom - 21.dp.toPx())
            lineTo(right, bottom - radius)
            quadraticTo(right, bottom, right - radius, bottom)
            lineTo(right - 21.dp.toPx(), bottom)
        }
        drawPath(corner, Color.Black.copy(alpha = .35f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
        drawPath(corner, Color.White, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
internal fun LockClock(now: Long, a: Appearance, modifier: Modifier, notificationRows: State<Float>? = null) {
    val options = a.lockScreen.presentation(a)
    val cyber = a.themePreset == 1
    val locale = Locale.getDefault()
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val pattern = remember(locale, is24Hour) {
        DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm").replace("a", "").trim()
    }
    val time = remember(now / 60_000L, pattern, locale) { SimpleDateFormat(pattern, locale).format(Date(now)) }
    val font = lockClockFont(cyber, options.clockStyle)
    val clockColor by animateColorAsState(Color(options.clockColor),
        if (LocalGlass.current.appearance.reducedEffects) tween(0) else tween(180), label = "Lock clock color")
    val weight = when (options.clockStyle) { 1 -> FontWeight.Light; 2 -> FontWeight.Bold; else -> FontWeight.SemiBold }
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val density = LocalDensity.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val available = (with(density) { maxWidth.toPx() } - 4f).coerceAtLeast(1f)
        fun typography(size: Float) = TextStyle(fontFamily = font, fontWeight = weight, fontSize = size.sp,
            lineHeight = (size * 1.2f).sp, letterSpacing = (-size * .025f).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        // Measure the actual rendered style, including Android's nonlinear accessibility scaling.
        val size = remember(time, options.clockSize, font, weight, available, measurer) {
            fun fits(size: Float) = measurer.measure(time, typography(size), maxLines = 1, softWrap = false).size.width <= available
            if (fits(options.clockSize)) options.clockSize else {
                var low = 1f; var high = options.clockSize
                repeat(9) { val mid = (low + high) / 2; if (fits(mid)) low = mid else high = mid }
                low
            }
        }
        val shadow = Shadow(Color.Black.copy(alpha = .3f), Offset(0f, 3f), 18f)
        val glass = options.glassClock && !cyber && !a.opaquePanels
        val style = if (glass)
            typography(size).copy(brush = Brush.linearGradient(listOf(clockColor.copy(alpha = .75f), clockColor.copy(alpha = .28f), clockColor.copy(alpha = .62f))), shadow = shadow)
            else typography(size).copy(color = clockColor, shadow = shadow)
        // Scale one composed layer, so the glyph fill and its glass rim share geometry.
        Box(Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                // Measure the entire glyph before fitting short screens or large text.
                val child = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                val stretch = if (cyber) 1f else options.clockHeight
                val maxHeight = constraints.constrainHeight((child.height * 2.4f).roundToInt())
                // Allocate the whole drag range to the height that actually fits.
                // A capped preview must still respond when shrinking from maximum.
                val fraction = (stretch - 1f) / 1.4f
                val preferred = constraints.constrainHeight((child.height + (maxHeight - child.height) * fraction).roundToInt())
                val height = LockScreenGesture.clockHeightPx(child.height, preferred, constraints.maxHeight,
                    notificationRows?.value ?: 0f, this.density)
                val fittedStretch = if (child.height > 0) height.toFloat() / child.height else 1f
                layout(child.width, height) { child.placeRelativeWithLayer(0, (height - child.height) / 2) { scaleY = fittedStretch } }
            }.testTag("lock_clock_frame")) {
          BasicText(time, style = style, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth()
            .then(if (glass) Modifier.drawWithCache {
                val outline = measurer.measure(time, typography(size), maxLines = 1, softWrap = false,
                    constraints = androidx.compose.ui.unit.Constraints.fixedWidth(this.size.width.roundToInt()))
                onDrawWithContent {
                    // Filled glyph silhouettes avoid stroking the overlapping contours
                    // inside bold/variable Android fonts (visible seams in 3, 4, etc.).
                    val canvas = drawContext.canvas
                    canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, this.size), Paint())
                    val edge = .55.dp.toPx()
                    listOf(Offset(-edge, 0f), Offset(edge, 0f), Offset(0f, -edge), Offset(0f, edge)).forEach {
                        drawText(outline, color = clockColor.copy(alpha = .6f), topLeft = it)
                    }
                    drawText(outline, color = Color.White, blendMode = BlendMode.DstOut)
                    canvas.restore()
                    drawContent()
                }
            } else Modifier).testTag("lock_clock"))
        }
    }
}

@Composable
private fun LockAccessory(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier,
    batteryLevel: Int? = null, charging: Boolean = false, saving: Boolean = false) {
    if (!LocalCyber.current) {
        Row(modifier.heightIn(min = 54.dp)
            .clearAndSetSemantics { contentDescription = label }.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            if (batteryLevel != null) Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawArc(Color.White.copy(alpha = .18f), -90f, 360f, false, style = Stroke(2.dp.toPx()))
                    drawArc(if (saving) Color(0xffffd60a) else if (charging) Color(0xff30d158) else Color.White,
                        -90f, 360f * batteryLevel.coerceIn(0, 100) / 100, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                StatusBattery(batteryLevel, charging, Modifier.size(20.dp, 10.dp), percentage = false, tint = Color.White, powerSave = saving)
            } else ControlSymbol(icon, null, Modifier.size(25.dp), Color.White)
            Text(value, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    GlassPanel(modifier.heightIn(min = 64.dp).clearAndSetSemantics { contentDescription = label }, radius = 22f, tint = .15f) {
        Row(Modifier.align(Alignment.Center).padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (batteryLevel != null) StatusBattery(batteryLevel, charging, percentage = false, tint = Color.White, powerSave = saving)
            else ControlSymbol(icon, null, Modifier.size(23.dp), tint = Color.White)
            Text(value, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LockShortcut(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String,
    active: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    val click = { view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM); onClick() }
    val interactions = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val reduced = LocalGlass.current.appearance.reducedEffects
    val cyber = LocalCyber.current
    val scale = animateFloatAsState(if (pressed && !reduced) (if (cyber) .90f else 1.10f) else 1f,
        if (reduced) snap() else spring(dampingRatio = .76f, stiffness = 640f), label = "Lock shortcut press")
    if (!cyber) {
        val fill by animateColorAsState(if (active) Color.White else Color.Black.copy(alpha = .21f),
            if (reduced) snap() else tween(150), label = "Lock shortcut fill")
        val ink by animateColorAsState(if (active) Color.Black else Color.White,
            if (reduced) snap() else tween(150), label = "Lock shortcut ink")
        GlassPanel(Modifier.size(54.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value },
            radius = 27f, interactive = true, tint = .14f, contentColor = Color.White) {
            IconButton(onClick = click, interactionSource = interactions, modifier = Modifier.fillMaxSize()
                .clip(CircleShape).background(fill).testTag(tag)) {
                Icon(if (tag == "lock_camera") StatusSymbols.camera else StatusSymbols.flashlight, label, Modifier.size(25.dp), tint = ink)
            }
        }
        return
    }
    GlassPanel(Modifier.size(54.dp), radius = 27f, interactive = true) {
        IconButton(onClick = click, interactionSource = interactions, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value }.testTag(tag)) {
            ControlSymbol(icon, label, Modifier.size(25.dp), tint = if (active) Color.Black else Color.White)
        }
    }
}
