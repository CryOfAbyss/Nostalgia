package com.swordfish.touchinput.radial.free

import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.res.stringResource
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
 * - the sticks capture one pointer each, measure the drag from the
 *   touch-down point, clamp it to the unit circle and apply PadKit's
 *   circle-to-square mapping, emitting ContinuousDirection events;
 *   they spring back to center on release;
 * - hidden controls neither render nor accept input, in game mode and
 *   in the editor alike.
 *
 * One deliberate deviation from stock: on release the direction
 * controls emit Offset.Zero instead of PadKit's Offset.Unspecified
 * (which the view model would forward as NaN axes); the core-visible
 * result (neutral axes) is the same. Stock sticks also press
 * THUMBL/THUMBR on a double-tap; here L3/R3 are real buttons with
 * their own artwork instead, so the sticks do not double-tap-press.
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
    onExitEditMode: () -> Unit,
    hapticFeedbackType: HapticFeedbackType,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current.density

    var padSize by remember { mutableStateOf(IntSize.Zero) }

    val controls = remember(dualShock) { PsxPadDefaults.controls(dualShock) }

    // Local transform overrides: while a drag/resize is in flight (and
    // until the persisted settings round-trip lands), these win over
    // the stored values so the control follows the finger with no lag.
    val localTransforms = remember { mutableStateMapOf<String, PsxControlTransform>() }

    LaunchedEffect(settings) {
        // Prune overrides that the settings have caught up with (same
        // values), and drop overrides for controls whose stored
        // transform was reset to defaults (nulls) underneath us.
        val iterator = localTransforms.entries.iterator()
        while (iterator.hasNext()) {
            val (key, local) = iterator.next()
            val state = settings.controlState(key)
            if (state.x == null && state.y == null && state.scale == null) {
                iterator.remove()
            } else if (PsxPadDefaults.resolve(key, state) == local) {
                iterator.remove()
            }
        }
    }

    fun storedTransform(key: String): PsxControlTransform =
        PsxPadDefaults.resolve(key, settings.controlState(key))

    fun effectiveTransform(key: String): PsxControlTransform =
        localTransforms[key] ?: storedTransform(key)

    fun isVisible(key: String): Boolean = settings.controlState(key).visible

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

    fun effectiveTransformLive(key: String): PsxControlTransform =
        localTransforms[key]
            ?: PsxPadDefaults.resolve(key, currentSettings.controlState(key))

    fun hitControl(
        position: Offset,
        widthPx: Float,
        heightPx: Float,
    ): String? {
        if (widthPx <= 0f || heightPx <= 0f) return null
        for (key in controls.asReversed()) {
            if (!currentSettings.controlState(key).visible) continue
            val transform = effectiveTransformLive(key)
            val sizePx = PsxPadDefaults.baseSizeDp(key) * transform.scale * density
            val cx = transform.cx * widthPx
            val cy = transform.cy * heightPx
            if (abs(position.x - cx) <= sizePx / 2f && abs(position.y - cy) <= sizePx / 2f) {
                return key
            }
        }
        return null
    }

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
                                hitControl = { pos -> hitControl(pos, size.width.toFloat(), size.height.toFloat()) },
                                transformOf = { key -> effectiveTransformLive(key) },
                                padSizePx = { Offset(size.width.toFloat(), size.height.toFloat()) },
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
                                hitControl = { pos -> hitControl(pos, size.width.toFloat(), size.height.toFloat()) },
                                transformOf = { key -> effectiveTransformLive(key) },
                                padSizePx = { Offset(size.width.toFloat(), size.height.toFloat()) },
                                densityPx = density,
                                isMoveMode = { currentEditMode == PsxPadEditMode.MOVE },
                                snapToGrid = { currentEditorPrefs.snapToGrid },
                                gridSizeDp = { currentEditorPrefs.gridSize },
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
                PsxEditorGrid(editorPrefs = editorPrefs)
            }

            controls.forEach { key ->
                if (!isVisible(key)) return@forEach
                val transform = effectiveTransform(key)
                val sizeDp = PsxPadDefaults.baseSizeDp(key) * transform.scale
                val sizePx = sizeDp * density
                val leftPx = transform.cx * padSize.width - sizePx / 2f
                val topPx = transform.cy * padSize.height - sizePx / 2f
                val selected = editMode != PsxPadEditMode.NONE && key == selectedControl
                Box(
                    modifier =
                        Modifier
                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                            .size(sizeDp.dp)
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
                        sizeDp = sizeDp,
                        pressedKeys = pressedKeys.value,
                        crossDirection = crossDirection.value,
                        stickValue = stickValues.value[key] ?: Offset.Zero,
                    )
                }
            }

            if (editMode != PsxPadEditMode.NONE) {
                PsxEditorBar(
                    editMode = editMode,
                    selectedControl = selectedControl,
                    selectedScale = selectedControl?.let { effectiveTransform(it).scale },
                    onAdjustScale = { key, delta ->
                        val current = effectiveTransform(key)
                        val newScale =
                            (current.scale + delta)
                                .coerceIn(PsxPadDefaults.MIN_SCALE, PsxPadDefaults.MAX_SCALE)
                        if (newScale != current.scale) {
                            val updated = current.copy(scale = newScale)
                            localTransforms[key] = updated
                            onPersistControlState(
                                key,
                                settings.controlState(key).copy(
                                    x = updated.cx,
                                    y = updated.cy,
                                    scale = updated.scale,
                                ),
                            )
                        }
                    },
                    onExitEditMode = onExitEditMode,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

@Composable
private fun PsxFreeControl(
    key: String,
    settings: TouchControllerSettingsManager.Settings,
    sizeDp: Float,
    pressedKeys: Set<String>,
    crossDirection: Offset,
    stickValue: Offset,
) {
    val state = settings.controlState(key)
    when (key) {
        PsxControlKeys.DPAD -> {
            PsxFreeCross(
                settings = settings,
                sizeDp = sizeDp,
                direction = crossDirection,
            )
        }
        PsxControlKeys.STICK_LEFT, PsxControlKeys.STICK_RIGHT -> {
            PsxFreeStick(
                artRes =
                    if (key == PsxControlKeys.STICK_LEFT) {
                        R.drawable.nostalgia_psx_stick_left
                    } else {
                        R.drawable.nostalgia_psx_stick_right
                    },
                opacity = state.opacity,
                value = stickValue,
                active = stickValue != Offset.Zero,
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
                    opacity = state.opacity,
                )
            }
        }
    }
}

@Composable
private fun PsxFreeCross(
    settings: TouchControllerSettingsManager.Settings,
    sizeDp: Float,
    direction: Offset,
) {
    val masterOpacity = settings.controlState(PsxControlKeys.DPAD).opacity
    val dialDp = sizeDp * 0.44f
    val edge = sizeDp * 0.02f

    @Composable
    fun dial(
        controlKey: String,
        artRes: Int,
        pressed: Boolean,
        xDp: Float,
        yDp: Float,
    ) {
        val state = settings.controlState(controlKey)
        if (!state.visible) return
        Box(
            modifier =
                Modifier
                    .offset(x = xDp.dp, y = yDp.dp)
                    .size(dialDp.dp),
        ) {
            val pressedState = rememberUpdatedState(pressed)
            LemuroidArtButtonForeground(
                pressed = pressedState,
                artRes = artRes,
                opacity = state.opacity * masterOpacity,
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Direction checks mirror PadKit's DefaultCrossForeground
        // (event space: x right, y up).
        dial(
            PsxControlKeys.DPAD_UP,
            R.drawable.nostalgia_psx_dpad_up,
            pressed = direction.y > 0.5f,
            xDp = (sizeDp - dialDp) / 2f,
            yDp = edge,
        )
        dial(
            PsxControlKeys.DPAD_DOWN,
            R.drawable.nostalgia_psx_dpad_down,
            pressed = direction.y < -0.5f,
            xDp = (sizeDp - dialDp) / 2f,
            yDp = sizeDp - dialDp - edge,
        )
        dial(
            PsxControlKeys.DPAD_LEFT,
            R.drawable.nostalgia_psx_dpad_left,
            pressed = direction.x < -0.5f,
            xDp = edge,
            yDp = (sizeDp - dialDp) / 2f,
        )
        dial(
            PsxControlKeys.DPAD_RIGHT,
            R.drawable.nostalgia_psx_dpad_right,
            pressed = direction.x > 0.5f,
            xDp = sizeDp - dialDp - edge,
            yDp = (sizeDp - dialDp) / 2f,
        )
    }
}

@Composable
private fun PsxFreeStick(
    artRes: Int,
    opacity: Float,
    value: Offset,
    active: Boolean,
    sizeDp: Float,
) {
    val knobDp = sizeDp * 0.44f
    val travelDp = (sizeDp - knobDp) / 2f
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(artRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = opacity * if (active) 1.0f else 0.9f
                    },
        )
        // The knob is the center of the same artwork, clipped to a
        // circle and translated with the drag (event space: y up, so
        // the visual y is negated).
        Box(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (value.x * travelDp * density).roundToInt(),
                            (-value.y * travelDp * density).roundToInt(),
                        )
                    }
                    .size(knobDp.dp)
                    .clip(CircleShape),
        ) {
            Image(
                painter = painterResource(artRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .size(sizeDp.dp)
                        .offset {
                            val shift = ((sizeDp - knobDp) / 2f * density).roundToInt()
                            IntOffset(-shift, -shift)
                        }
                        .graphicsLayer { alpha = opacity },
            )
        }
    }
}

@Composable
private fun PsxEditorGrid(editorPrefs: TouchControllerSettingsManager.EditorPrefs) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val gridPx = editorPrefs.gridSize * density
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

@Composable
private fun PsxEditorBar(
    editMode: PsxPadEditMode,
    selectedControl: String?,
    selectedScale: Float?,
    onAdjustScale: (String, Float) -> Unit,
    onExitEditMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .padding(top = 10.dp)
                .background(Color(0xCC0C1B33), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text =
                stringResource(
                    if (editMode == PsxPadEditMode.MOVE) {
                        R.string.touch_editor_move
                    } else {
                        R.string.touch_editor_resize
                    },
                ),
            color = Color.White,
        )
        if (editMode == PsxPadEditMode.RESIZE) {
            if (selectedControl != null && selectedScale != null) {
                TextButton(onClick = { onAdjustScale(selectedControl, -0.05f) }) {
                    Text(text = "−", color = Color.White)
                }
                Text(
                    text = "${(selectedScale * 100).roundToInt()}%",
                    color = Color.White,
                )
                TextButton(onClick = { onAdjustScale(selectedControl, 0.05f) }) {
                    Text(text = "+", color = Color.White)
                }
            } else {
                Text(
                    text = stringResource(R.string.touch_editor_select_hint),
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
        TextButton(onClick = onExitEditMode) {
            Text(
                text = stringResource(R.string.touch_editor_done),
                color = Color(0xFF8FB4E3),
            )
        }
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
    transformOf: (String) -> PsxControlTransform,
    padSizePx: () -> Offset,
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
    val stickStarts = mutableMapOf<String, Offset>()
    val stickEmitted = mutableMapOf<String, Offset>()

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

    fun crossEventOffset(position: Offset): Offset {
        val transform = transformOf(PsxControlKeys.DPAD)
        val pad = padSizePx()
        val sizePx = PsxPadDefaults.baseSizeDp(PsxControlKeys.DPAD) * transform.scale * densityPx
        val nx = (position.x - transform.cx * pad.x) / (sizePx / 2f)
        val ny = (position.y - transform.cy * pad.y) / (sizePx / 2f)
        // PadKit CrossPointerHandler: dead zone, then nearest anchor.
        // nx/ny are screen space (y down); the anchor search runs in
        // event space (x right, y up), hence the flipped point.
        if (nx * nx + ny * ny < 0.025f) return Offset.Zero
        val point = Offset(nx, -ny)
        val anchors =
            listOf(
                Offset(1f, 0f) to 0.41421f,
                Offset(0f, 1f) to 0.41421f,
                Offset(-1f, 0f) to 0.41421f,
                Offset(0f, -1f) to 0.41421f,
                Offset(0.60101f, 0.60101f) to 0.1f,
                Offset(-0.60101f, 0.60101f) to 0.1f,
                Offset(-0.60101f, -0.60101f) to 0.1f,
                Offset(0.60101f, -0.60101f) to 0.1f,
            )
        return anchors
            .minBy { (anchor, size) -> max((point - anchor).getDistance() - size, 0f) }
            .first
    }

    fun updateCross(
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        val newDirection = crossEventOffset(position)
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

    fun stickEventValue(
        key: String,
        position: Offset,
    ): Offset {
        val start = stickStarts[key] ?: return Offset.Zero
        val transform = transformOf(key)
        val sizePx = PsxPadDefaults.baseSizeDp(key) * transform.scale * densityPx
        val raw =
            Offset(
                (position.x - start.x) / (sizePx / 2f),
                -(position.y - start.y) / (sizePx / 2f),
            )
        return mapCircleToSquare(clampToUnitCircle(raw))
    }

    fun updateStick(
        key: String,
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        val circular =
            clampToUnitCircle(
                Offset(
                    (position.x - (stickStarts[key]?.x ?: position.x)) /
                        (PsxPadDefaults.baseSizeDp(key) * transformOf(key).scale * densityPx / 2f),
                    -(position.y - (stickStarts[key]?.y ?: position.y)) /
                        (PsxPadDefaults.baseSizeDp(key) * transformOf(key).scale * densityPx / 2f),
                ),
            )
        stickValues.value = stickValues.value + (key to circular)
        val newValue = stickEventValue(key, position)
        if (newValue != (stickEmitted[key] ?: Offset.Zero)) {
            stickEmitted[key] = newValue
            events += InputEvent.ContinuousDirection(stickSource(key), newValue)
        }
    }

    fun releaseStick(
        key: String,
        events: MutableList<InputEvent>,
    ) {
        stickPointers.remove(key)
        stickStarts.remove(key)
        stickValues.value = stickValues.value - key
        if ((stickEmitted[key] ?: Offset.Zero) != Offset.Zero) {
            events += InputEvent.ContinuousDirection(stickSource(key), Offset.Zero)
        }
        stickEmitted.remove(key)
    }

    fun engage(
        key: String,
        pointerId: PointerId,
        position: Offset,
        events: MutableList<InputEvent>,
    ) {
        when {
            key == PsxControlKeys.DPAD -> {
                if (crossPointer == null) {
                    crossPointer = pointerId
                    roles[pointerId] = PsxPointerRole.Cross
                    updateCross(position, events)
                }
            }
            isStickKey(key) -> {
                if (!stickPointers.containsKey(key)) {
                    stickPointers[key] = pointerId
                    stickStarts[key] = position
                    roles[pointerId] = PsxPointerRole.Stick(key)
                    stickEmitted[key] = Offset.Zero
                    events += InputEvent.ContinuousDirection(stickSource(key), Offset.Zero)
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
                        hitControl(change.position)?.let { engage(it, pointerId, change.position, events) }
                    }
                    change.pressed && change.previousPressed -> {
                        when (val role = roles[pointerId]) {
                            is PsxPointerRole.Cross -> updateCross(change.position, events)
                            is PsxPointerRole.Stick -> updateStick(role.key, change.position, events)
                            is PsxPointerRole.Button -> {
                                val hit = hitControl(change.position)
                                if (hit != role.key) {
                                    releaseButton(role.key, pointerId, events)
                                    roles.remove(pointerId)
                                    if (hit != null) {
                                        engage(hit, pointerId, change.position, events)
                                    }
                                }
                            }
                            null -> {
                                hitControl(change.position)?.let {
                                    engage(it, pointerId, change.position, events)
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
                                            hitControl(it.position) == PsxControlKeys.DPAD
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
