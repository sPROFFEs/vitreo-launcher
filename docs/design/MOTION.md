# Motion and interaction

[Documentation](../README.md) · [iOS study](IOS.md) · [Validation](../development/TESTING.md)

Vitreo aims for immediate feedback, reversible gestures and continuity between
states. Its spring values are project tuning, not measured iOS constants. UIKit,
SpringBoard and Swift animation libraries do not run inside this Android launcher.

## Shared motion roles

[LauncherMotion](../../app/src/main/java/dev/vitreo/launcher/ui/SurfaceMotion.kt)
defines panel, menu, close, press and folder springs. SurfaceHost retains outgoing
content and one progress value through entry, interruption, reversal and dismissal.
Finger release transfers velocity where supported. Geometry can settle while
opacity and backdrop values remain bounded; hidden activities settle their surfaces.

| Interaction | Continuity rule |
| --- | --- |
| Panels and folders | Keep the originating anchor and outgoing content until the last frame |
| Control Center | Fixed gesture region, shared reveal and bounded slider resistance |
| Dock and page dots | Read fractional pager progress in drawing layers; reserve footer geometry |
| Unlock to Home | One radial icon reveal after Android dismisses keyguard over Home |
| Home app return | Short workspace scale recovery and source icon settle |
| Settings / menu navigation | Direction follows page history; a new modal session cannot resurrect an old category |
| Today editing | Stable keys, drag handles and accessible order arrows |

## Home editing

Pickup preserves the finger's grab offset. A floating icon owns its lift/shadow
and landing, while stable-key neighbours animate into logical free slots.
Preview ordering stays local until release; cancellation discards it. Consumed
synthetic releases from Android ACTION_CANCEL are treated as cancellation, not
as a drop. Edit mode permits immediate dragging without another long press.

Folder grouping requires a deliberate hold near the target's center. Insertion
areas permit ordinary reordering. Logical slot hit testing avoids oscillating
against moving icon bounds. Widget rectangles remain reserved, and committing
uses current entries so a concurrent removal/rename is not overwritten.

Touch navigation prepares adjacent pages with inactive semantics hidden. Keyboard
navigation loads the visible page so a preloaded control cannot steal focus. Empty vertical
scroll interception is removed when rows fit. Horizontal swipes yield to paging;
edge navigation completes even when the current-page index changes midway.

## Glass and render cost

Rapid pointer/progress reads happen in graphics/layout/drawing layers. Wallpaper
textures, icon resources and paths are reused rather than decoded each frame.
Moving lenses observe actual draw-time coordinates, so scrolling or parent
transforms update the sampled wallpaper without a touch to force invalidation.

Clear and regular material share the bounded optical lens. Cached frost handles
Android 12, reduced effects and unsupported hardware; iOS 16 uses uniform diffusion.
Cyberpunk uses its separate angular material. The Immersive clock exists only
while resumed, focused and visibly unobscured, and decorative effects stop with
Battery Saver, Reduce Motion or disabled HUD Effects.

## App return and overlays

Home prepares incoming positions while the display is asleep. A laid-out Home
workspace starts the radial reveal when Android uncovers the window. A visible
draw can start it before input focus arrives. One Android animator drives timing
from the outer cells inward. The visible workspace settles if the handoff or
animator stalls.
A late signal cannot rewind icons that are already visible.
Closing an app launched from the workspace brings the workspace forward
slightly, and the source icon settles when its tile is visible. Android receives
the launch bounds and owns the closing app window and Recents transition.
Dismissal of Recents or a floating overlay leaves the unlock motion idle.
Neither workspace effect transforms the wallpaper.

## Island windows

The capsule opens horizontally from its own center and closes symmetrically,
independent of offset handles or touch areas. Expanding transfers the visible
scale/opacity into the card morph. Replacing or reversing an alert continues from
its displayed bounds rather than restarting from an old endpoint.

Compact and full-screen surfaces use fixed origins and a submitted-frame handoff.
The retiring window releases input immediately. Lock, permission loss or disable
removes active and retiring surfaces without waiting. Reduced motion, disabled
system animators and Battery Saver skip geometry transitions. Placement controls
and coexistence policies are in the [island guide](../guide/NOTIFICATION_ISLAND.md).

## Lock Screen

The central gesture region stays stationary while clock/accessories follow the
finger. The clock can appear while the wallpaper loads. Wallpaper/crop/dim
are shared with the optional depth foreground, which is clipped to the clock and
fades during swipe. Model inference is a cached still-image operation, not an
animation-frame task. Android owns authentication and its fingerprint UI.

The final three seconds of Apple's [Fluid Time demonstration](https://www.apple.com/newsroom/videos/2025/autoplay/06/apple-introduces-a-delightful-and-elegant-new-software-design/apple-wwdc25-liquid-glass-lock-screen-fluid-time/large_2x.mp4)
show notifications arriving below the clock. The top of the time stays in place
while its lower edge moves up. Vitreo uses the number of visible app groups
(up to two rows) and the available height to shorten the stretched glyph layer.
Clearing the stack restores the editor preference. The bottom list scrolls
independently, as described in the [iPhone notification guide](https://support.apple.com/guide/iphone/view-and-respond-to-notifications-iph6534c01bc/26/ios/26).

Apple's [Designing Fluid Interfaces](https://developer.apple.com/videos/play/wwdc2018/803/)
and [Animate with springs](https://developer.apple.com/videos/play/wwdc2023/10158/)
explain why a transition should inherit a gesture's velocity. Vitreo limits the
return velocity to keep the clock inside its top margin. Pulling down either
system panel transfers velocity in units of panel travel per second. Home icons
accelerate from rest once Android reveals the launcher.

[Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) and
[Frad Lee's flashlight example](https://github.com/FradSer/FluidInterfacesSwiftUI/blob/26d9220318944cdd37c18c2a8c59e5872bd3f7fc/Shared/Views/FlashlightButtonView.swift)
informed shortcut feedback. Vitreo retains single-tap activation and Android
haptics. Only the system keyguard owns biometric prompts and authentication.

## References and evidence

- [Apple HIG Motion](https://developer.apple.com/design/human-interface-guidelines/motion)
- [Designing Fluid Interfaces, WWDC18](https://developer.apple.com/videos/play/wwdc2018/803/)
- [Enhance your UI animations and transitions, WWDC24](https://developer.apple.com/videos/play/wwdc2024/10145/)
- [Android Launcher3 closing-window transitions](https://android.googlesource.com/platform/packages/apps/Launcher3/+/f9ab0b5aa6aff1c9d63c3ac359aa59a9d9746d34/quickstep/src/com/android/launcher3/QuickstepTransitionManager.java)
- [AOSP keyguard unlock controller](https://android.googlesource.com/platform/frameworks/base.git/+/ee9db8e964d68a9305c78b51d370ba71fd9f92c7/packages/SystemUI/src/com/android/systemui/keyguard/KeyguardUnlockAnimationController.kt)
- [Launcher animation port kit](https://github.com/IvanChanPing/launcher-animations-portkit)
- [UIViewPropertyAnimator](https://developer.apple.com/documentation/uikit/uiviewpropertyanimator)
- [Apple design system, WWDC25](https://developer.apple.com/videos/play/wwdc2025/356/)
- [Compose performance guidance](https://developer.android.com/develop/ui/compose/performance/bestpractices)

Emulator pixel/input checks, compositor captures and optimized motion recordings
are evidence for those environments. They are not a physical-device frame-rate
guarantee or exact equivalence to Apple's compositor. Use the
[physical-device matrix](../development/TESTING.md#physical-device-checks) for hardware review.
