package com.swordfish.touchinput.radial.free

import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.LemuroidArtButtonForeground
import gg.padkit.config.HapticFeedbackType
import gg.padkit.inputevents.InputEvent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Nostalgia (run 28): editing modes of the PSX free-position pad. */
enum class PsxPadEditMode {
    NONE,
    MOVE,
    RESIZE,
}

/**
 * Nostalgia (run 28, Stage 5e): free-position touch pad for the PSX
 * controllers (digital and DualShock). It replaces the PadKit radial
 * positioning for these two pads only: every control sits at an
 * absolute position (center as a fraction of the pad area) with its
 * own scale, persisted per Dual Layout slot inside
 * [TouchControllerSettingsManager.Settings.controlStates].
 *
 * Input semantics mirror the stock PadKit controls they replace, and
 * events are delivered through the same `onInputEvents` entry point
 * (GameViewModelTouchControls.handleVirtualInputEvent), so the cores
 * see identical keycodes and motion sources:
 *
 * - buttons are position-polled (slide-in presses, slide-out releases,
 *   glissando across the face buttons), like PadKit's button/face
 *   handlers;
 * - the D-Pad captures one pointer and quantizes it to the nearest of
 *   8 anchors (diagonals included, same anchor geometry and dead zone
 *   as PadKit's CrossPointerHandler), emitting event-space offsets
 *   (x right, y up);
 * - the sticks capture one pointer each and track the thumb's
 *   absolute position relative to the stick center (PPSSPP-style,
 *   run 47), clamp it to the unit circle and apply PadKit's
 *   circle-to-square mapping, emitting ContinuousDirection events;
 *   they spring back to center on release. In game mode a touch
 *   inside a visible stick's gate circle engages that stick before
 *   any button or the D-Pad is considered, so a customized button
 *   overlapping the stick cannot steal the touch;
 * - hidden controls neither render nor accept input, in game mode and
 *   in the editor alike.
 *
 * Run 32: the D-Pad's four directions are individual free-position
 * controls (own transform each, individually draggable/resizable in
 * the editor). Gameplay still uses ONE cross engine, but its geometry
 * is derived from the dials themselves: the capture region is the
 * visible dials' bounding box plus the margin the run-29 cross box
 * had, and the quantization anchors are built from the dial centers
 * (centroid + per-dial unit vectors), reproducing the old 8-anchor
 * scheme exactly when the dials sit at their defaults. The group
 * DPAD key is only the master visibility/opacity toggle.
 *
 * Run 32 (editor geometry): sizes are multiplied by [renderScale].
 * In game the pad box is the full screen and the scale is 1; the
 * editor hosts the pad in a smaller box with the full screen's
 * aspect ratio, passing the box/screen ratio so a control's size
 * relative to the pad area — like its fraction position — is the
 * same in the editor and in game.
 *
 * One deliberate deviation from stock: on release the direction
 * controls emit Offset.Zero instead of PadKit's Offset.Unspecified
 * (which the view model would forward as NaN axes); the core-visible
 * result (neutral axes) is the same. Stock sticks also press
 * THUMBL/THUMBR on a double-tap; here L3/R3 are real buttons with
 * their own artwork instead, so the sticks do not double-tap-press.
 *
 * Run 29: the pad no longer draws its own editor bar. Editing happens
 * in the full-screen PPSSPP-style editor (sidebar with Layout 1/2,
 * Pindah / Atur ulang ukuran, Kustomisasi, grid prefs, Atur ulang,
 * Selesai), which drives this composable through [editMode],
 * [selectedControl] and the callbacks; resizes are written by the
 * editor through [onPersistControlState] like any other settings
 * write.
 */
@Composable
fun PsxFreePad(
    settings: TouchControllerSettingsManager.Settings,
    dualShock: Boolean,
    editMode: PsxPadEditMode,
    editorPrefs: TouchControllerSettingsManager.EditorPrefs,
    selectedControl: String?,
    onSelectControl: (String?) -> Unit,
    onInputEvents: (List<InputEvent>) -> Unit,
    onPersistControlState: (String, TouchControllerSettingsManager.ControlState) -> Unit,
    hapticFeedbackType: HapticFeedbackType,
    modifier: Modifier = Modifier,
    renderScale: Float = 1f,
) {
    val view = LocalView.current
    val density = LocalDensity.current.density

    var padSize by remember { mutableStateOf(IntSize.Zero) }

    val controls = remember(dualShock) { PsxPadDefaults.controls(dualShock) }

    // Run 48: the pointerInput coroutine below is keyed only on the
    // game/edit branch, so toggling ANALOG mid-session does not
    // restart it. Hit testing must therefore read the control list
    // through this delegate — capturing `controls` raw froze the
    // digital list (no sticks/L3/R3) inside the coroutine while
    // rendering showed the DualShock pad, and the sticks could
    // never engage after toggling in.
    val currentControls by rememberUpdatedState(controls)

    // Local transform overrides: while a drag is in flight (and until
    // the persisted settings round-trip lands), these win over the
    // stored values so the control follows the finger with no lag.
    // Run 29: only the position is overridden — the scale always comes
    // from the stored settings, so a resize written from outside the
    // pad (the editor sidebar) applies immediately and can never be
    // shadowed by a stale in-flight drag transform.
    val localTransforms = remember { mutableStateMapOf<String, PsxControlTransform>() }

    LaunchedEffect(settings) {
        // Prune overrides whose position the settings have caught up
        // with, and drop overrides for controls whose stored transform
        // was reset to defaults (nulls) underneath us.
        val iterator = localTransforms.entries.iterator()
        while (iterator.hasNext()) {
            val (key, local) = iterator.next()
            val state = settings.controlState(key)
            if (state.x == null || state.y == null) {
                iterator.remove()
            } else if (state.x == local.cx && state.y == local.cy) {
                iterator.remove()
            }
        }
    }

    fun storedTransform(key: String): PsxControlTransform =
        PsxPadDefaults.resolve(key, settings.controlState(key))

    fun effectiveTransform(key: String): PsxControlTransform {
        val stored = storedTransform(key)
        val local = localTransforms[key] ?: return stored
        return stored.copy(cx = local.cx, cy = local.cy)
    }

    fun isVisible(key: String): Boolean = settings.controlState(key).visible

    // Run 32: a direction dial is effectively visible only when both
    // its own toggle and the D-Pad master toggle are on.
    fun isEffectivelyVisible(key: String): Boolean {
        if (!isVisible(key)) return false
        if (PsxPadDefaults.isDirectionKey(key)) {
            return isVisible(PsxControlKeys.DPAD)
        }
        return true
    }

    // Visual input state, mirrored by the pointer engine below and used
    // to render press feedback. Also the source of truth for releasing
    // everything when the pad leaves the screen or editing starts.
    val pressedKeys = remember { mutableStateOf<Set<String>>(emptySet()) }
    val crossDirection = remember { mutableStateOf(Offset.Zero) }
    val stickValues = remember { mutableStateOf<Map<String, Offset>>(emptyMap()) }

    val currentOnInputEvents by rememberUpdatedState(onInputEvents)

    fun releaseAll() {
        val events = mutableListOf<InputEvent>()
        pressedKeys.value.forEach { key ->
            buttonKeycode(key)?.let { events += InputEvent.Button(it, false) }
        }
        if (crossDirection.value != Offset.Zero) {
            events += InputEvent.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD, Offset.Zero)
        }
        stickValues.value.forEach { (key, value) ->
            if (value != Offset.Zero) {
                events += InputEvent.ContinuousDirection(stickSource(key), Offset.Zero)
            }
        }
        if (events.isNotEmpty()) currentOnInputEvents(events)
        pressedKeys.value = emptySet()
        crossDirection.value = Offset.Zero
        stickValues.value = emptyMap()
    }

    LaunchedEffect(editMode) {
        if (editMode != PsxPadEditMode.NONE) releaseAll()
    }
    DisposableEffect(Unit) {
        onDispose { releaseAll() }
    }

    // Fresh-value delegates for the long-lived pointer coroutines.
    val currentSettings by rememberUpdatedState(settings)
    val currentEditMode by rememberUpdatedState(editMode)
    val currentEditorPrefs by rememberUpdatedState(editorPrefs)
    val currentHaptics by rememberUpdatedState(hapticFeedbackType)
    val currentOnPersist by rememberUpdatedState(onPersistControlState)
    val currentOnSelect by rememberUpdatedState(onSelectControl)
    val currentRenderScale by rememberUpdatedState(renderScale)

    fun effectiveTransformLive(key: String): PsxControlTransform {
        val stored = PsxPadDefaults.resolve(key, currentSettings.controlState(key))
        val local = localTransforms[key] ?: return stored
        return stored.copy(cx = local.cx, cy = local.cy)
    }

    /**
     * Hit test over the individual controls. In game mode
     * ([individualDirections] = false) the D-Pad dials are skipped:
     * the cross is hit-tested as one region by the cross helpers
     * below. In the editor the dials are individual controls like
     * any button.
     */
    fun hitControl(
        position: Offset,
        widthPx: Float,
        heightPx: Float,
        individualDirections: Boolean,
    ): String? {
        if (widthPx <= 0f || heightPx <= 0f) return null
        for (key in currentControls.asReversed()) {
            if (PsxPadDefaults.isDirectionKey(key) && !individualDirections) continue
            if (!currentSettings.controlState(key).visible) continue
            if (PsxPadDefaults.isDirectionKey(key) &&
                !currentSettings.controlState(PsxControlKeys.DPAD).visible
            ) {
                continue
            }
            val transform = effectiveTransformLive(key)
            val sizePx =
                PsxPadDefaults.baseSizeDp(key) * currentRenderScale * transform.scale * density
            // Run 51: wide controls (shoulders/pills) hit-test with
            // their wide box height, not the square.
            val heightPxBox = sizePx * PsxPadDefaults.aspectRatio(key)
            val cx = transform.cx * widthPx
            val cy = transform.cy * heightPx
            if (abs(position.x - cx) <= sizePx / 2f && abs(position.y - cy) <= heightPxBox / 2f) {
                return key
            }
        }
        return null
    }

    /**
     * Run 47 (game mode only): circular hit test over the visible
     * sticks' gate circles, checked before [hitControl] and the
     * D-Pad cross. The sticks sit first in the controls list, so the
     * square test above checks them LAST — a customized button whose
     * square overlaps the stick area stole every touch and the stick
     * never engaged (knob static, no analog input). Inside the gate
     * circle the stick now wins; outside it the existing order is
     * unchanged (including the square fallback, so the corners of a
     * stick's square still engage it when nothing else covers them).
     * The gate artwork's diameter is 376/512 of the control size, so
     * the radius is 0.367 x size. If both gates overlap, the nearer
     * center wins. The editor never calls this: its hit testing is
     * the unchanged square test with individual directions.
     */
    fun hitStick(
        position: Offset,
        widthPx: Float,
        heightPx: Float,
    ): String? {
        if (widthPx <= 0f || heightPx <= 0f) return null
        var bestKey: String? = null
        var bestDistance = Float.MAX_VALUE
        for (key in currentControls) {
            if (!isStickKey(key)) continue
            if (!currentSettings.controlState(key).visible) continue
            val transform = effectiveTransformLive(key)
            val sizePx =
                PsxPadDefaults.baseSizeDp(key) * currentRenderScale * transform.scale * density
            val center = Offset(transform.cx * widthPx, transform.cy * heightPx)
            val distance = (position - center).getDistance()
            if (distance <= sizePx * 0.367f && distance < bestDistance) {
                bestKey = key
                bestDistance = distance
            }
        }
        return bestKey
    }

    fun hitCross(
        position: Offset,
        widthPx: Float,
        heightPx: Float,
    ): Boolean =
        crossCaptureContains(
            position = position,
            settings = currentSettings,
            transformOf = { effectiveTransformLive(it) },
            padWidthPx = widthPx,
            padHeightPx = heightPx,
            densityPx = density,
            renderScale = currentRenderScale,
        )

    fun crossOffset(
        position: Offset,
        widthPx: Float,
        heightPx: Float,
    ): Offset =
        crossEventOffset(
            position = position,
            settings = currentSettings,
            transformOf = { effectiveTransformLive(it) },
            padWidthPx = widthPx,
            padHeightPx = heightPx,
            densityPx = density,
            renderScale = currentRenderScale,
        )

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onSizeChanged { padSize = it }
                .then(
                    // Keyed on the game/edit branch so switching modes
                    // restarts the pointer coroutine with the right
                    // loop (pointerInput does not restart on a bare
                    // lambda change).
                    Modifier.pointerInput(editMode == PsxPadEditMode.NONE) {
                        if (editMode == PsxPadEditMode.NONE) {
                            runGamePointerLoop(
                                hitControl = { pos ->
                                    hitControl(pos, size.width.toFloat(), size.height.toFloat(), false)
                                },
                                hitStick = { pos ->
                                    hitStick(pos, size.width.toFloat(), size.height.toFloat())
                                },
                                padSizePx = {
                                    Offset(size.width.toFloat(), size.height.toFloat())
                                },
                                hitCross = { pos ->
                                    hitCross(pos, size.width.toFloat(), size.height.toFloat())
                                },
                                crossOffset = { pos ->
                                    crossOffset(pos, size.width.toFloat(), size.height.toFloat())
                                },
                                transformOf = { key -> effectiveTransformLive(key) },
                                renderScale = renderScale,
                                densityPx = density,
                                pressedKeys = pressedKeys,
                                crossDirection = crossDirection,
                                stickValues = stickValues,
                                emit = { currentOnInputEvents(it) },
                                haptic = { press ->
                                    when {
                                        currentHaptics == HapticFeedbackType.NONE -> Unit
                                        press -> view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        currentHaptics == HapticFeedbackType.PRESS_RELEASE ->
                                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        else -> Unit
                                    }
                                },
                            )
                        } else {
                            runEditPointerLoop(
                                hitControl = { pos ->
                                    hitControl(pos, size.width.toFloat(), size.height.toFloat(), true)
                                },
                                transformOf = { key -> effectiveTransformLive(key) },
                                padSizePx = { Offset(size.width.toFloat(), size.height.toFloat()) },
                                densityPx = density,
                                isMoveMode = { currentEditMode == PsxPadEditMode.MOVE },
                                snapToGrid = { currentEditorPrefs.snapToGrid },
                                gridSizeDp = { currentEditorPrefs.gridSize * currentRenderScale },
                                onSelect = { currentOnSelect(it) },
                                onDragTransform = { key, transform -> localTransforms[key] = transform },
                                onDragFinished = { key ->
                                    val transform = effectiveTransformLive(key)
                                    currentOnPersist(
                                        key,
                                        currentSettings.controlState(key).copy(
                                            x = transform.cx,
                                            y = transform.cy,
                                            scale = transform.scale,
                                        ),
                                    )
                                },
                            )
                        }
                    },
                ),
    ) {
        if (padSize != IntSize.Zero) {
            if (editMode != PsxPadEditMode.NONE) {
                PsxEditorGrid(editorPrefs = editorPrefs, renderScale = renderScale)
            }

            controls.forEach { key ->
                if (!isEffectivelyVisible(key)) return@forEach
                val transform = effectiveTransform(key)
                val sizeDp = PsxPadDefaults.baseSizeDp(key) * renderScale * transform.scale
                val sizePx = sizeDp * density
                // Run 51: wide controls render in a wide box.
                val heightDp = sizeDp * PsxPadDefaults.aspectRatio(key)
                val leftPx = transform.cx * padSize.width - sizePx / 2f
                val topPx = transform.cy * padSize.height - heightDp * density / 2f
                val selected = editMode != PsxPadEditMode.NONE && key == selectedControl
                Box(
                    modifier =
                        Modifier
                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                            .size(width = sizeDp.dp, height = heightDp.dp)
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, Color(0xFF8FB4E3), RoundedCornerShape(8.dp))
                                } else {
                                    Modifier
                                },
                            ),
                ) {
                    PsxFreeControl(
                        key = key,
                        settings = settings,
                        // Run 51: the editor shows controls at full
                        // opacity like the PPSSPP Classic editor, so
                        // the 45% game default stays editable; the
                        // stored opacity itself is untouched.
                        forceFullOpacity = editMode != PsxPadEditMode.NONE,
                        sizeDp = sizeDp,
                        pressedKeys = pressedKeys.value,
                        crossDirection = crossDirection.value,
                        // Run 45: in the editor the knob always rests
                        // centered; only the game pointer loop drives it.
                        stickValue =
                            if (editMode == PsxPadEditMode.NONE) {
                                stickValues.value[key] ?: Offset.Zero
                            } else {
                                Offset.Zero
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun PsxFreeControl(
    key: String,
    settings: TouchControllerSettingsManager.Settings,
    forceFullOpacity: Boolean,
    sizeDp: Float,
    pressedKeys: Set<String>,
    crossDirection: Offset,
    stickValue: Offset,
) {
    val state = settings.controlState(key)
    when (key) {
        // Run 32: each direction dial renders on its own, like a
        // button; its press feedback comes from the cross engine's
        // current direction, and its opacity is its own times the
        // D-Pad master opacity (the run-29 cross did the same).
        PsxControlKeys.DPAD_UP,
        PsxControlKeys.DPAD_DOWN,
        PsxControlKeys.DPAD_LEFT,
        PsxControlKeys.DPAD_RIGHT,
        -> {
            val pressed =
                when (key) {
                    PsxControlKeys.DPAD_UP -> crossDirection.y > 0.5f
                    PsxControlKeys.DPAD_DOWN -> crossDirection.y < -0.5f
                    PsxControlKeys.DPAD_LEFT -> crossDirection.x < -0.5f
                    else -> crossDirection.x > 0.5f
                }
            val pressedState = rememberUpdatedState(pressed)
            LemuroidArtButtonForeground(
                pressed = pressedState,
                artRes = buttonArtRes(key)!!,
                opacity =
                    if (forceFullOpacity) {
                        1f
                    } else {
                        state.opacity * settings.controlState(PsxControlKeys.DPAD).opacity
                    },
            )
        }
        PsxControlKeys.STICK_LEFT, PsxControlKeys.STICK_RIGHT -> {
            // Run 45: both sticks share the same base+knob art pair;
            // the knob is its own layer so it can follow the thumb.
            PsxFreeStick(
                opacity = if (forceFullOpacity) 1f else state.opacity,
                value = stickValue,
                sizeDp = sizeDp,
            )
        }
        else -> {
            val artRes = buttonArtRes(key)
            if (artRes != null) {
                val pressed = rememberUpdatedState(pressedKeys.contains(key))
                LemuroidArtButtonForeground(
                    pressed = pressed,
                    artRes = artRes,
                    opacity = if (forceFullOpacity) 1f else state.opacity,
                )
            }
        }
    }
}

@Composable
private fun PsxFreeStick(
    opacity: Float,
    value: Offset,
    sizeDp: Float,
) {
    // Run 45: the stick is two layers - the gate (base) and the knob
    // on transparency - so the knob visually follows the thumb like
    // PPSSPP's. [value] is the stick engine's current normalized
    // absolute offset from the stick center (unit circle, event
    // space: y up, so the visual y is negated), maintained as render
    // state in stickValues by the game pointer loop and zero at rest
    // / in the editor. Travel: in 512-space art the gate radius is
    // 188 and the knob radius 80, so 108/512 ~= 0.21 of the control
    // size puts the knob edge exactly at the gate edge at full
    // deflection — the same 0.21 the engine divides by (run 47), so
    // the knob center sits under the thumb within the travel radius.
    val travelDp = sizeDp * 0.21f
    val density = LocalDensity.current.density
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.nostalgia_psx_stick_base),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = opacity },
        )
        Image(
            painter = painterResource(R.drawable.nostalgia_psx_stick_knob),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = opacity
                        translationX = value.x * travelDp * density
                        translationY = -value.y * travelDp * density
                    },
        )
    }
}

@Composable
private fun PsxEditorGrid(
    editorPrefs: TouchControllerSettingsManager.EditorPrefs,
    renderScale: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Run 32: the grid scales with the pad box, so the cells the
        // user sees correspond to the same pad fractions as in game.
        val gridPx = editorPrefs.gridSize * renderScale * density
        if (gridPx > 0f) {
            val lineColor = Color.White.copy(alpha = 0.14f)
            var x = gridPx
            while (x < size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += gridPx
            }
            var y = gridPx
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += gridPx
            }
        }
        val centerColor = Color(0xFF8FB4E3).copy(alpha = 0.55f)
        drawLine(
            centerColor,
            Offset(size.width / 2f, 0f),
            Offset(size.width / 2f, size.height),
            strokeWidth = 2f,
        )
        drawLine(
            centerColor,
            Offset(0f, size.height / 2f),
            Offset(size.width, size.height / 2f),
            strokeWidth = 2f,
        )
    }
}

/** The Android keycode a button control emits, or null for non-buttons. */
private fun buttonKeycode(key: String): Int? =
    when (key) {
        PsxControlKeys.TRIANGLE -> KeyEvent.KEYCODE_BUTTON_X
        PsxControlKeys.CIRCLE -> KeyEvent.KEYCODE_BUTTON_A
        PsxControlKeys.SQUARE -> KeyEvent.KEYCODE_BUTTON_Y
        PsxControlKeys.CROSS -> KeyEvent.KEYCODE_BUTTON_B
        PsxControlKeys.L1 -> KeyEvent.KEYCODE_BUTTON_L1
        PsxControlKeys.L2 -> KeyEvent.KEYCODE_BUTTON_L2
        PsxControlKeys.R1 -> KeyEvent.KEYCODE_BUTTON_R1
        PsxControlKeys.R2 -> KeyEvent.KEYCODE_BUTTON_R2
        PsxControlKeys.SELECT -> KeyEvent.KEYCODE_BUTTON_SELECT
        PsxControlKeys.START -> KeyEvent.KEYCODE_BUTTON_START
        PsxControlKeys.SETTINGS -> KeyEvent.KEYCODE_BUTTON_MODE
        PsxControlKeys.UI -> ComposeTouchLayouts.KEYCODE_LAYOUT_SWITCH
        PsxControlKeys.L3 -> KeyEvent.KEYCODE_BUTTON_THUMBL
        PsxControlKeys.R3 -> KeyEvent.KEYCODE_BUTTON_THUMBR
        PsxControlKeys.ANALOG -> ComposeTouchLayouts.KEYCODE_ANALOG_SWITCH
        else -> null
    }

private fun buttonArtRes(key: String): Int? =
    when (key) {
        PsxControlKeys.DPAD_UP -> R.drawable.nostalgia_psx_dpad_up
        PsxControlKeys.DPAD_DOWN -> R.drawable.nostalgia_psx_dpad_down
        PsxControlKeys.DPAD_LEFT -> R.drawable.nostalgia_psx_dpad_left
        PsxControlKeys.DPAD_RIGHT -> R.drawable.nostalgia_psx_dpad_right
        PsxControlKeys.TRIANGLE -> R.drawable.nostalgia_psx_button_triangle
        PsxControlKeys.CIRCLE -> R.drawable.nostalgia_psx_button_circle
        PsxControlKeys.SQUARE -> R.drawable.nostalgia_psx_button_square
        PsxControlKeys.CROSS -> R.drawable.nostalgia_psx_button_cross
        PsxControlKeys.L1 -> R.drawable.nostalgia_psx_button_l1
        PsxControlKeys.L2 -> R.drawable.nostalgia_psx_button_l2
        PsxControlKeys.R1 -> R.drawable.nostalgia_psx_button_r1
        PsxControlKeys.R2 -> R.drawable.nostalgia_psx_button_r2
        PsxControlKeys.SELECT -> R.drawable.nostalgia_psx_button_select
        PsxControlKeys.START -> R.drawable.nostalgia_psx_button_start
        PsxControlKeys.SETTINGS -> R.drawable.nostalgia_psx_button_settings
        PsxControlKeys.UI -> R.drawable.nostalgia_psx_button_ui
        PsxControlKeys.L3 -> R.drawable.nostalgia_psx_button_l3
        PsxControlKeys.R3 -> R.drawable.nostalgia_psx_button_r3
        PsxControlKeys.ANALOG -> R.drawable.nostalgia_psx_button_analog
        else -> null
    }

private fun stickSource(key: String): Int =
    if (key == PsxControlKeys.STICK_LEFT) {
        ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK
    } else {
        ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK
    }

private fun isStickKey(key: String): Boolean =
    key == PsxControlKeys.STICK_LEFT || key == PsxControlKeys.STICK_RIGHT

/**
 * PadKit's circle-to-square mapping (gg.padkit GeometryUtils,
 * Apache-2.0): converts a point of the unit disk to the unit square,
 * preserving the angle and the sign of both axes.
 */
private fun mapCircleToSquare(input: Offset): Offset {
    val u = input.x
    val v = input.y
    val u2 = u * u
    val v2 = v * v
    val twoSqrt2 = 2.0f * sqrt(2.0f)
    val subTermX = 2.0f + u2 - v2
    val subTermY = 2.0f - u2 + v2
    val termX1 = max(0f, subTermX + u * twoSqrt2)
    val termX2 = max(0f, subTermX - u * twoSqrt2)
    val termY1 = max(0f, subTermY + v * twoSqrt2)
    val termY2 = max(0f, subTermY - v * twoSqrt2)
    return Offset(
        0.5f * sqrt(termX1) - 0.5f * sqrt(termX2),
        0.5f * sqrt(termY1) - 0.5f * sqrt(termY2),
    )
}

private fun clampToUnitCircle(input: Offset): Offset {
    val length = input.getDistance()
    return if (length > 1f) input / length else input
}

// ---------------------------------------------------------------------
// D-Pad cross geometry (run 32)
//
// The four direction dials are individual controls, but gameplay uses
// one cross engine whose geometry derives from the dials themselves:
// the capture region is the visible dials' bounding box plus the
// margin the run-29 cross box had around its dials, and quantization
// anchors are built from the dial centers (centroid + per-dial unit
// vectors), reproducing PadKit's 8-anchor scheme — at the default
// placement every quantity below is numerically identical to the
// run-28/29 cross (dial centers at 0.44 in box-normalized space,
// anchors at 1.0 / 0.85 with radii 0.41421 / 0.1, dead zone 0.025).
// ---------------------------------------------------------------------

private data class CrossDial(
    val key: String,
    val centerPx: Offset,
    val sizePx: Float,
    /** The canonical event-space direction this dial stands for. */
    val canonical: Offset,
)

private fun crossCanonical(key: String): Offset =
    when (key) {
        PsxControlKeys.DPAD_UP -> Offset(0f, 1f)
        PsxControlKeys.DPAD_DOWN -> Offset(0f, -1f)
        PsxControlKeys.DPAD_LEFT -> Offset(-1f, 0f)
        else -> Offset(1f, 0f)
    }

/** The currently visible dials, in pad pixels. Empty when the master
 * D-Pad toggle is off or every direction is hidden. */
private fun visibleCrossDials(
    settings: TouchControllerSettingsManager.Settings,
    transformOf: (String) -> PsxControlTransform,
    padWidthPx: Float,
    padHeightPx: Float,
    densityPx: Float,
    renderScale: Float,
): List<CrossDial> {
    if (!settings.controlState(PsxControlKeys.DPAD).visible) return emptyList()
    return PsxPadDefaults.DIRECTION_KEYS.mapNotNull { key ->
        if (!settings.controlState(key).visible) return@mapNotNull null
        val transform = transformOf(key)
        CrossDial(
            key = key,
            centerPx = Offset(transform.cx * padWidthPx, transform.cy * padHeightPx),
            sizePx =
                PsxPadDefaults.baseSizeDp(key) * transform.scale * densityPx * renderScale,
            canonical = crossCanonical(key),
        )
    }
}

private fun crossCaptureContains(
    position: Offset,
    settings: TouchControllerSettingsManager.Settings,
    transformOf: (String) -> PsxControlTransform,
    padWidthPx: Float,
    padHeightPx: Float,
    densityPx: Float,
    renderScale: Float,
): Boolean {
    val dials =
        visibleCrossDials(settings, transformOf, padWidthPx, padHeightPx, densityPx, renderScale)
    if (dials.isEmpty()) return false
    // The run-29 cross box extended 3% of its size past the dial
    // extents on every side; a dial was half the box, so the margin
    // is 6% of a dial's size (the average, now that dials can differ).
    val margin = 0.06f * dials.map { it.sizePx }.average().toFloat()
    val minX = dials.minOf { it.centerPx.x - it.sizePx / 2f } - margin
    val maxX = dials.maxOf { it.centerPx.x + it.sizePx / 2f } + margin
    val minY = dials.minOf { it.centerPx.y - it.sizePx / 2f } - margin
    val maxY = dials.maxOf { it.centerPx.y + it.sizePx / 2f } + margin
    return position.x in minX..maxX && position.y in minY..maxY
}

private data class CrossAnchor(
    val position: Offset,
    val radius: Float,
    val output: Offset,
)

/**
 * The cross engine's quantization, in event space (x right, y up).
 * The pointer is measured from the visible dials' centroid and
 * normalized so the average dial distance is 0.44 — exactly the
 * run-29 dial position in box-normalized space — then matched
 * against anchors built from the dials: one per visible direction
 * (unit vector from the centroid toward the dial, at distance 1,
 * radius 0.41421) and one per adjacent visible pair (the diagonal,
 * at 0.85, radius 0.1). The emitted value is always the winning
 * direction's CANONICAL offset, so a dial placed slightly off-axis
 * never skews the values the core receives; hidden directions
 * contribute no anchor (a diagonal involving one cannot win, which
 * matches the view model's per-direction masking downstream).
 */
private fun crossEventOffset(
    position: Offset,
    settings: TouchControllerSettingsManager.Settings,
    transformOf: (String) -> PsxControlTransform,
    padWidthPx: Float,
    padHeightPx: Float,
    densityPx: Float,
    renderScale: Float,
): Offset {
    val dials =
        visibleCrossDials(settings, transformOf, padWidthPx, padHeightPx, densityPx, renderScale)
    if (dials.isEmpty()) return Offset.Zero
    val centroid =
        Offset(
            dials.map { it.centerPx.x }.average().toFloat(),
            dials.map { it.centerPx.y }.average().toFloat(),
        )
    val avgDistance =
        dials.map { (it.centerPx - centroid).getDistance() }.average().toFloat()
    val avgDialSize = dials.map { it.sizePx }.average().toFloat()
    // Degenerate layouts (e.g. a single visible dial, whose center is
    // the centroid) fall back to the dial size as the yardstick: in
    // the run-29 geometry the normalization divisor was the cross
    // half-size, which equals one dial diameter.
    val divisor = if (avgDistance > 1f) avgDistance / 0.44f else max(avgDialSize, 1f)
    val point =
        Offset(
            (position.x - centroid.x) / divisor,
            -(position.y - centroid.y) / divisor,
        )
    if (point.getDistanceSquared() < 0.025f) return Offset.Zero

    // Per-dial unit vectors in event space; a dial sitting on the
    // centroid falls back to its canonical direction.
    val units =
        dials.associate { dial ->
            val delta = dial.centerPx - centroid
            val eventDelta = Offset(delta.x, -delta.y)
            val length = eventDelta.getDistance()
            dial.key to if (length > 1f) eventDelta / length else dial.canonical
        }

    val anchors = mutableListOf<CrossAnchor>()
    dials.forEach { dial ->
        anchors += CrossAnchor(units.getValue(dial.key), 0.41421f, dial.canonical)
    }
    val adjacentPairs =
        listOf(
            PsxControlKeys.DPAD_UP to PsxControlKeys.DPAD_RIGHT,
            PsxControlKeys.DPAD_RIGHT to PsxControlKeys.DPAD_DOWN,
            PsxControlKeys.DPAD_DOWN to PsxControlKeys.DPAD_LEFT,
            PsxControlKeys.DPAD_LEFT to PsxControlKeys.DPAD_UP,
        )
    val dialsByKey = dials.associateBy { it.key }
    adjacentPairs.forEach { (first, second) ->
        val firstDial = dialsByKey[first]
        val secondDial = dialsByKey[second]
        if (firstDial != null && secondDial != null) {
            val sum = units.getValue(first) + units.getValue(second)
            val length = sum.getDistance()
            if (length > 0.001f) {
                anchors +=
                    CrossAnchor(
                        position = sum / length * 0.85f,
                        radius = 0.1f,
                        output = (firstDial.canonical + secondDial.canonical) * 0.60101f,
                    )
            }
        }
    }
    return anchors
        .minBy { anchor -> max((point - anchor.position).getDistance() - anchor.radius, 0f) }
        .output
}

// ---------------------------------------------------------------------
// Pointer engines
// ---------------------------------------------------------------------

private sealed interface PsxPointerRole {
    data class Button(val key: String) : PsxPointerRole

    data object Cross : PsxPointerRole

    data class Stick(val key: String) : PsxPointerRole
}

/**
 * Game-mode pointer loop: mirrors PadKit's dispatch model (see the
 * PsxFreePad documentation). Runs inside the pad's pointerInput scope.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.runGamePointerLoop(
    hitControl: (Offset) -> String?,
    hitStick: (Offset) -> String?,
    padSizePx: () -> Offset,
    hitCross: (Offset) -> Boolean,
    crossOffset: (Offset) -> Offset,
    transformOf: (String) -> PsxControlTransform,
    renderScale: Float,
    densityPx: Float,
    pressedKeys: MutableState<Set<String>>,
    crossDirection: MutableState<Offset>,
    stickValues: MutableState<Map<String, Offset>>,
    emit: (List<InputEvent>) -> Unit,
    haptic: (Boolean) -> Unit,
) {
    val roles = mutableMapOf<PointerId, PsxPointerRole>()
    val buttonPressers = mutableMapOf<String, MutableSet<PointerId>>()
    var crossPointer: PointerId? = null
    val stickPointers = mutableMapOf<String, PointerId>()
    val stickEmitted = mutableMapOf<String, Offset>()

    /**
     * Run 47: game-mode hit order. A touch inside a visible stick's
     * gate circle engages that stick before buttons/D-Pad (see the
     * hitStick documentation in PsxFreePad); outside the gate the
     * existing square order applies. A stick already captured by
     * another pointer does not swallow the touch: it falls through
     * to whatever is underneath (button, then cross), so multi-touch
     * keeps working while one stick is held.
     */
    fun hitGameControl(position: Offset): String? {
        val stick = hitStick(position)
        if (stick != null && !stickPointers.containsKey(stick)) return stick
        return hitControl(position)?.takeUnless {
            isStickKey(it) && stickPointers.containsKey(it)
        }
    }

    fun syncPressedVisual() {
        pressedKeys.value = buttonPressers.filterValues { it.isNotEmpty() }.keys
    }

    fun pressButton(
        key: String,
        pointerId: PointerId,
        events: MutableList<InputEvent>,
    ) {
        val pressers = buttonPressers.getOrPut(key) { mutableSetOf() }
        if (pressers.isEmpty()) {
            buttonKeycode(key)?.let { events += InputEvent.Button(it, true) }
            haptic(true)
        }
        pressers += pointerId
        syncPressedVisual()
    }

    fun releaseButton(
        key: String,
        pointerId: PointerId,
        events: MutableList<InputEvent>,
    ) {
        val pressers = buttonPressers[key] ?: return
        pressers -= pointerId
        if (pressers.isEmpty()) {
            buttonKeycode(key)?.let { events += InputEvent.Button(it, false) }
            haptic(false)
        }
        syncPressedVisual()
    }

    fun updateCross(
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        val newDirection = crossOffset(position)
        if (newDirection != crossDirection.value) {
            crossDirection.value = newDirection
            events +=
                InputEvent.DiscreteDirection(
                    ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                    newDirection,
                )
            if (newDirection != Offset.Zero) haptic(true) else haptic(false)
        }
    }

    fun releaseCross(events: MutableList<InputEvent>) {
        crossPointer = null
        if (crossDirection.value != Offset.Zero) {
            crossDirection.value = Offset.Zero
            events +=
                InputEvent.DiscreteDirection(
                    ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                    Offset.Zero,
                )
            haptic(false)
        }
    }

    /**
     * Run 47: absolute knob tracking, PPSSPP-style. The value is the
     * thumb's position relative to the stick CENTER (not the drag
     * delta from touch-down), divided by the knob's max travel —
     * 0.21 x control size, the same travel PsxFreeStick renders — so
     * the knob sits under the thumb: touching the center is zero,
     * touching at or beyond the travel radius (the gate edge is
     * further out, at 0.367 x size) is full deflection, immediately
     * on engage as well as on every move. Event space: y up.
     */
    fun stickCircularValue(
        key: String,
        position: Offset,
    ): Offset {
        val transform = transformOf(key)
        val pad = padSizePx()
        val sizePx = PsxPadDefaults.baseSizeDp(key) * transform.scale * densityPx * renderScale
        val maxTravelPx = sizePx * 0.21f
        if (maxTravelPx <= 0f) return Offset.Zero
        val raw =
            Offset(
                (position.x - transform.cx * pad.x) / maxTravelPx,
                -(position.y - transform.cy * pad.y) / maxTravelPx,
            )
        return clampToUnitCircle(raw)
    }

    fun applyStick(
        key: String,
        position: Offset,
        events: MutableList<InputEvent>,
        forceEmit: Boolean = false,
    ) {
        val circular = stickCircularValue(key, position)
        stickValues.value = stickValues.value + (key to circular)
        val newValue = mapCircleToSquare(circular)
        if (forceEmit || newValue != (stickEmitted[key] ?: Offset.Zero)) {
            stickEmitted[key] = newValue
            events += InputEvent.ContinuousDirection(stickSource(key), newValue)
        }
    }

    fun updateStick(
        key: String,
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        applyStick(key, position, events)
    }

    fun releaseStick(
        key: String,
        events: MutableList<InputEvent>,
    ) {
        stickPointers.remove(key)
        stickValues.value = stickValues.value - key
        if ((stickEmitted[key] ?: Offset.Zero) != Offset.Zero) {
            events += InputEvent.ContinuousDirection(stickSource(key), Offset.Zero)
        }
        stickEmitted.remove(key)
    }

    fun engageCross(
        pointerId: PointerId,
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        if (crossPointer == null) {
            crossPointer = pointerId
            roles[pointerId] = PsxPointerRole.Cross
            updateCross(position, events)
        }
    }

    fun engage(
        key: String,
        pointerId: PointerId,
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        when {
            isStickKey(key) -> {
                if (!stickPointers.containsKey(key)) {
                    stickPointers[key] = pointerId
                    roles[pointerId] = PsxPointerRole.Stick(key)
                    // Run 47: absolute tracking — the engage position
                    // itself deflects (gate edge = full, center =
                    // zero) and the knob jumps under the thumb at
                    // once. forceEmit preserves the old behaviour of
                    // always sending one event on engage.
                    applyStick(key, position, events, forceEmit = true)
                }
            }
            else -> {
                roles[pointerId] = PsxPointerRole.Button(key)
                pressButton(key, pointerId, events)
            }
        }
    }

    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val events = mutableListOf<InputEvent>()
            for (change in event.changes) {
                val pointerId = change.id
                when {
                    change.pressed && !change.previousPressed -> {
                        // Individual controls win over the cross
                        // region, mirroring the old priority (the
                        // cross was the lowest-priority hit).
                        val hit = hitGameControl(change.position)
                        if (hit != null) {
                            engage(hit, pointerId, change.position, events)
                        } else if (hitCross(change.position)) {
                            engageCross(pointerId, change.position, events)
                        }
                    }
                    change.pressed && change.previousPressed -> {
                        when (val role = roles[pointerId]) {
                            is PsxPointerRole.Cross -> updateCross(change.position, events)
                            is PsxPointerRole.Stick -> updateStick(role.key, change.position, events)
                            is PsxPointerRole.Button -> {
                                val hit = hitGameControl(change.position)
                                if (hit != role.key) {
                                    releaseButton(role.key, pointerId, events)
                                    roles.remove(pointerId)
                                    if (hit != null) {
                                        engage(hit, pointerId, change.position, events)
                                    } else if (hitCross(change.position)) {
                                        engageCross(pointerId, change.position, events)
                                    }
                                }
                            }
                            null -> {
                                val hit = hitGameControl(change.position)
                                if (hit != null) {
                                    engage(hit, pointerId, change.position, events)
                                } else if (hitCross(change.position)) {
                                    engageCross(pointerId, change.position, events)
                                }
                            }
                        }
                    }
                    !change.pressed && change.previousPressed -> {
                        when (val role = roles.remove(pointerId)) {
                            is PsxPointerRole.Button -> releaseButton(role.key, pointerId, events)
                            is PsxPointerRole.Cross -> {
                                // Adopt another pointer already inside
                                // the cross, like PadKit does when its
                                // tracked pointer lifts.
                                val adopter =
                                    event.changes.firstOrNull {
                                        it.pressed && it.id != pointerId &&
                                            // Run 47 audit: only adopt a
                                            // pointer with no role yet —
                                            // stealing a stick/button
                                            // pointer would strand its
                                            // capture bookkeeping (a stick
                                            // could stay deflected forever).
                                            roles[it.id] == null &&
                                            hitCross(it.position)
                                    }
                                if (adopter != null && crossPointer == pointerId) {
                                    crossPointer = adopter.id
                                    roles[adopter.id] = PsxPointerRole.Cross
                                    updateCross(adopter.position, events)
                                } else {
                                    releaseCross(events)
                                }
                            }
                            is PsxPointerRole.Stick -> releaseStick(role.key, events)
                            null -> Unit
                        }
                    }
                }
            }
            if (events.isNotEmpty()) emit(events)
        }
    }
}

/**
 * Edit-mode pointer loop: single-pointer dragging (MOVE) and selection
 * (RESIZE). Emits no game input at all.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.runEditPointerLoop(
    hitControl: (Offset) -> String?,
    transformOf: (String) -> PsxControlTransform,
    padSizePx: () -> Offset,
    densityPx: Float,
    isMoveMode: () -> Boolean,
    snapToGrid: () -> Boolean,
    gridSizeDp: () -> Float,
    onSelect: (String?) -> Unit,
    onDragTransform: (String, PsxControlTransform) -> Unit,
    onDragFinished: (String) -> Unit,
) {
    var dragKey: String? = null
    var grabOffset = Offset.Zero

    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull() ?: continue
            when {
                change.pressed && !change.previousPressed -> {
                    val key = hitControl(change.position)
                    dragKey = key
                    onSelect(key)
                    if (key != null && isMoveMode()) {
                        val transform = transformOf(key)
                        val pad = padSizePx()
                        grabOffset =
                            Offset(
                                change.position.x - transform.cx * pad.x,
                                change.position.y - transform.cy * pad.y,
                            )
                    }
                }
                change.pressed && change.previousPressed -> {
                    val key = dragKey
                    if (key != null && isMoveMode()) {
                        val pad = padSizePx()
                        var cxPx = change.position.x - grabOffset.x
                        var cyPx = change.position.y - grabOffset.y
                        if (snapToGrid()) {
                            val gridPx = gridSizeDp() * densityPx
                            if (gridPx > 0f) {
                                cxPx = (cxPx / gridPx).roundToInt() * gridPx
                                cyPx = (cyPx / gridPx).roundToInt() * gridPx
                            }
                        }
                        cxPx = cxPx.coerceIn(0f, pad.x)
                        cyPx = cyPx.coerceIn(0f, pad.y)
                        val current = transformOf(key)
                        onDragTransform(
                            key,
                            current.copy(cx = cxPx / pad.x, cy = cyPx / pad.y),
                        )
                    }
                }
                !change.pressed && change.previousPressed -> {
                    val key = dragKey
                    dragKey = null
                    if (key != null && isMoveMode()) {
                        onDragFinished(key)
                    }
                }
            }
        }
    }
}
