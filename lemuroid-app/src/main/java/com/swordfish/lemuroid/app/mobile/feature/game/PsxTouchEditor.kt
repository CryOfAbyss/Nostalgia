package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuAccent
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuMuted
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuNavy
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuPanel
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuText
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuTheme
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.free.PsxFreePad
import com.swordfish.touchinput.radial.free.PsxPadDefaults
import com.swordfish.touchinput.radial.free.PsxPadEditMode
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.config.HapticFeedbackType
import kotlin.math.roundToInt

/**
 * Nostalgia (run 29): the full-screen PSX touch-control editor, modeled
 * on the PPSSPP Classic layout editor. It replaces the run 21/28
 * Edit Controls dialog sections for the PSX pads (non-PSX pads keep
 * the stock dialog): a left sidebar of Midnight Navy panels — Layout
 * 1 / Layout 2, Pindah, Atur ulang ukuran (with the resize steppers
 * under it), Kustomisasi, Tempel ke kisi, Kisi-kisi, Atur ulang,
 * Selesai — and the free-position pad beside it, drawn on the editor
 * grid with its center guides. The pad engine is run 28's
 * [PsxFreePad]; this composable is only the shell around it, themed
 * with the game menu's fixed navy scheme (no stock green).
 *
 * Run 32: the pad area is a box with the full screen's aspect ratio,
 * scaled to fit beside the sidebar and centered — a proportional
 * miniature of the in-game (full-screen) pad. Run 29 composed the
 * pad directly in the sidebar-narrowed space, so fraction positions
 * mapped to a differently-shaped area and the absolute dp sizes
 * loomed larger than in game; now positions, drag deltas, grid and
 * (through the pad's renderScale) sizes are all proportional, and
 * the same stored settings render identically in both places.
 *
 * Run 31: the same shell is also hosted on the XMB Kontrol page (no
 * game running). That host passes [showPadSelector] so the sidebar
 * gains a Digital / DualShock selector above the Layout panels; the
 * in-game host leaves it off and its sidebar is unchanged.
 */
@Composable
fun PsxTouchEditorOverlay(
    settings: TouchControllerSettingsManager.Settings,
    dualShock: Boolean,
    layoutSlot: Int,
    editMode: PsxPadEditMode,
    editorPrefs: TouchControllerSettingsManager.EditorPrefs,
    selectedControl: String?,
    onSelectLayoutSlot: (Int) -> Unit,
    onSelectEditMode: (PsxPadEditMode) -> Unit,
    onSelectControl: (String?) -> Unit,
    onPersistControlState: (String, TouchControllerSettingsManager.ControlState) -> Unit,
    onUpdateEditorPrefs: (TouchControllerSettingsManager.EditorPrefs) -> Unit,
    onResetCurrentSlot: () -> Unit,
    onExit: () -> Unit,
    hapticFeedbackType: HapticFeedbackType,
    showPadSelector: Boolean = false,
    onSelectPad: (Boolean) -> Unit = {},
) {
    var customizeOpen by remember { mutableStateOf(false) }
    var gridExpanded by remember { mutableStateOf(false) }

    GameMenuTheme {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(GameMenuNavy),
        ) {
            // Run 32: the pad is composed in a box with the FULL
            // SCREEN's aspect ratio (see the pad area below), so this
            // captures the screen size before the sidebar takes its
            // share.
            val fullWidth = maxWidth
            val fullHeight = maxHeight
            val screenAspect = fullWidth / fullHeight
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier =
                        Modifier
                            .width(208.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showPadSelector) {
                        // "Digital" / "DualShock" are the pads' product
                        // names, identical in both UI languages.
                        EditorPanel(
                            text = "Digital",
                            selected = !dualShock,
                            onClick = { onSelectPad(false) },
                        )
                        EditorPanel(
                            text = "DualShock",
                            selected = dualShock,
                            onClick = { onSelectPad(true) },
                        )
                    }
                    EditorPanel(
                        text = stringResource(R.string.touch_customize_layout_1),
                        selected = layoutSlot == TouchControllerSettingsManager.LAYOUT_SLOT_1,
                        onClick = {
                            onSelectLayoutSlot(TouchControllerSettingsManager.LAYOUT_SLOT_1)
                        },
                    )
                    EditorPanel(
                        text = stringResource(R.string.touch_customize_layout_2),
                        selected = layoutSlot == TouchControllerSettingsManager.LAYOUT_SLOT_2,
                        onClick = {
                            onSelectLayoutSlot(TouchControllerSettingsManager.LAYOUT_SLOT_2)
                        },
                    )
                    EditorPanel(
                        text = stringResource(R.string.touch_editor_move),
                        selected = editMode == PsxPadEditMode.MOVE,
                        icon = Icons.Filled.OpenWith,
                        onClick = { onSelectEditMode(PsxPadEditMode.MOVE) },
                    )
                    EditorPanel(
                        text = stringResource(R.string.touch_editor_resize),
                        selected = editMode == PsxPadEditMode.RESIZE,
                        icon = Icons.Filled.OpenInFull,
                        onClick = { onSelectEditMode(PsxPadEditMode.RESIZE) },
                    )
                    if (editMode == PsxPadEditMode.RESIZE) {
                        ResizeStepperSection(
                            settings = settings,
                            selectedControl = selectedControl,
                            onPersistControlState = onPersistControlState,
                        )
                    }
                    EditorPanel(
                        text = stringResource(R.string.touch_customize_customize),
                        selected = customizeOpen,
                        onClick = { customizeOpen = true },
                    )
                    EditorSwitchPanel(
                        text = stringResource(R.string.touch_editor_snap),
                        checked = editorPrefs.snapToGrid,
                        onCheckedChange = { snap ->
                            onUpdateEditorPrefs(editorPrefs.copy(snapToGrid = snap))
                        },
                    )
                    EditorValuePanel(
                        text = stringResource(R.string.touch_editor_grid_size),
                        value = steppedGridSize(editorPrefs.gridSize).toString(),
                        onClick = { gridExpanded = !gridExpanded },
                    )
                    if (gridExpanded) {
                        GridStepperSection(
                            editorPrefs = editorPrefs,
                            onUpdateEditorPrefs = onUpdateEditorPrefs,
                        )
                    }
                    EditorPanel(
                        text = stringResource(R.string.touch_editor_reset),
                        selected = false,
                        onClick = onResetCurrentSlot,
                    )
                    EditorPanel(
                        text = stringResource(R.string.touch_editor_done),
                        selected = true,
                        onClick = onExit,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    // Run 32: the pad area is the largest box with
                    // the full screen's aspect ratio that fits beside
                    // the sidebar, centered in the remaining space —
                    // a proportional miniature of the in-game pad
                    // (which spans the full screen), NOT a floating
                    // overlay: no control is ever covered by the
                    // sidebar, and fraction positions, drag deltas
                    // and (via renderScale) sizes map 1:1 between
                    // the editor and gameplay for the same settings.
                    BoxWithConstraints {
                        val fittedWidth = minOf(maxWidth, maxHeight * screenAspect)
                        val fittedHeight = fittedWidth / screenAspect
                        val renderScale = fittedHeight.value / fullHeight.value
                        Box(modifier = Modifier.size(fittedWidth, fittedHeight)) {
                            PsxFreePad(
                                settings = settings,
                                dualShock = dualShock,
                                editMode = editMode,
                                editorPrefs = editorPrefs,
                                selectedControl = selectedControl,
                                onSelectControl = onSelectControl,
                                // Edit mode never emits game input; the pad's
                                // own release-all bookkeeping starts empty for
                                // this freshly composed instance.
                                onInputEvents = { },
                                onPersistControlState = onPersistControlState,
                                hapticFeedbackType = hapticFeedbackType,
                                modifier = Modifier.fillMaxSize(),
                                renderScale = renderScale,
                            )
                        }
                    }
                }
            }

            if (customizeOpen) {
                PsxCustomizePanel(
                    settings = settings,
                    dualShock = dualShock,
                    onPersistControlState = onPersistControlState,
                    onClose = { customizeOpen = false },
                )
            }
        }
    }
}

/** One PPSSPP-style sidebar panel: navy surface, accent when selected. */
@Composable
private fun EditorPanel(
    text: String,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val background = if (selected) GameMenuAccent else GameMenuPanel
    val foreground = if (selected) GameMenuNavy else GameMenuText
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(background)
                .clickable { onClick() }
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** Sidebar panel carrying a switch (Tempel ke kisi). */
@Composable
private fun EditorSwitchPanel(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GameMenuPanel)
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = GameMenuText,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Sidebar panel carrying a trailing value (Kisi-kisi). */
@Composable
private fun EditorValuePanel(
    text: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GameMenuPanel)
                .clickable { onClick() }
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = GameMenuText,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = GameMenuAccent,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun StepperButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(GameMenuNavy)
                .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = GameMenuText,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

/**
 * The resize controls shown under the mode buttons while Atur ulang
 * ukuran is active: the selected control's name and its − / % / +
 * steppers (run 28's 5% steps and 0.4–2.5 clamp, written through the
 * same per-control persistence as every other editor change).
 */
@Composable
private fun ResizeStepperSection(
    settings: TouchControllerSettingsManager.Settings,
    selectedControl: String?,
    onPersistControlState: (String, TouchControllerSettingsManager.ControlState) -> Unit,
) {
    if (selectedControl == null) {
        Text(
            text = stringResource(R.string.touch_editor_select_hint),
            color = GameMenuMuted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        return
    }
    val controlState = settings.controlState(selectedControl)
    val transform = PsxPadDefaults.resolve(selectedControl, controlState)

    fun adjust(delta: Float) {
        val newScale =
            (transform.scale + delta)
                .coerceIn(PsxPadDefaults.MIN_SCALE, PsxPadDefaults.MAX_SCALE)
        if (newScale != transform.scale) {
            onPersistControlState(
                selectedControl,
                controlState.copy(
                    x = transform.cx,
                    y = transform.cy,
                    scale = newScale,
                ),
            )
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GameMenuPanel)
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(psxControlLabelRes(selectedControl)),
            color = GameMenuText,
            style = MaterialTheme.typography.titleSmall,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StepperButton(text = "−") { adjust(-0.05f) }
            Text(
                text = "${(transform.scale * 100).roundToInt()}%",
                color = GameMenuText,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            StepperButton(text = "+") { adjust(0.05f) }
        }
    }
}

/** Grid sizes step in 16 dp increments over the run-28 range 16–128. */
private fun steppedGridSize(gridSize: Float): Int =
    (gridSize / 16f).roundToInt().coerceIn(1, 8) * 16

@Composable
private fun GridStepperSection(
    editorPrefs: TouchControllerSettingsManager.EditorPrefs,
    onUpdateEditorPrefs: (TouchControllerSettingsManager.EditorPrefs) -> Unit,
) {
    val current = steppedGridSize(editorPrefs.gridSize)

    fun step(delta: Int) {
        val newSize = (current + delta * 16).coerceIn(16, 128)
        if (newSize != current) {
            onUpdateEditorPrefs(editorPrefs.copy(gridSize = newSize.toFloat()))
        }
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GameMenuPanel)
                .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StepperButton(text = "−") { step(-1) }
        Text(
            text = current.toString(),
            color = GameMenuText,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        StepperButton(text = "+") { step(1) }
    }
}

/**
 * The Kustomisasi panel: the run 21/28 per-control visibility +
 * opacity list (18 rows on the digital pad, 22 on DualShock), opened
 * over the editor as a centered navy panel. Writes go through the
 * same per-control persistence as the old dialog, per layout slot;
 * hidden controls neither render nor accept drags in the editor
 * behind it (PsxFreePad filters them out).
 */
@Composable
private fun PsxCustomizePanel(
    settings: TouchControllerSettingsManager.Settings,
    dualShock: Boolean,
    onPersistControlState: (String, TouchControllerSettingsManager.ControlState) -> Unit,
    onClose: () -> Unit,
) {
    val customizeKeys =
        if (dualShock) PsxControlKeys.ALL_DUALSHOCK else PsxControlKeys.ALL

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { },
    ) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(GameMenuPanel)
                    .padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.touch_customize_customize),
                color = GameMenuText,
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.size(8.dp))
            Column(
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
            ) {
                customizeKeys.forEach { controlKey ->
                    val controlState = settings.controlState(controlKey)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(psxControlLabelRes(controlKey)),
                            color = GameMenuText,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = controlState.visible,
                            onCheckedChange = { visible ->
                                onPersistControlState(
                                    controlKey,
                                    controlState.copy(visible = visible),
                                )
                            },
                        )
                    }
                    if (controlState.visible) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.touch_customize_opacity),
                                color = GameMenuMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Slider(
                                value = controlState.opacity,
                                onValueChange = { opacity ->
                                    onPersistControlState(
                                        controlKey,
                                        controlState.copy(opacity = opacity),
                                    )
                                },
                                valueRange = 0.1f..1f,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onClose) {
                    Text(text = stringResource(R.string.touch_editor_done))
                }
            }
        }
    }
}

// Nostalgia (run 21): labels for the PSX per-control visibility list.
// Moved here from the Edit Controls dialog in run 29, which replaced
// that dialog's PSX sections with the full-screen editor.
@StringRes
internal fun psxControlLabelRes(controlKey: String): Int =
    when (controlKey) {
        PsxControlKeys.DPAD -> R.string.touch_customize_control_dpad
        PsxControlKeys.DPAD_UP -> R.string.touch_customize_control_dpad_up
        PsxControlKeys.DPAD_DOWN -> R.string.touch_customize_control_dpad_down
        PsxControlKeys.DPAD_LEFT -> R.string.touch_customize_control_dpad_left
        PsxControlKeys.DPAD_RIGHT -> R.string.touch_customize_control_dpad_right
        PsxControlKeys.TRIANGLE -> R.string.touch_customize_control_triangle
        PsxControlKeys.CIRCLE -> R.string.touch_customize_control_circle
        PsxControlKeys.SQUARE -> R.string.touch_customize_control_square
        PsxControlKeys.CROSS -> R.string.touch_customize_control_cross
        PsxControlKeys.L1 -> R.string.touch_customize_control_l1
        PsxControlKeys.L2 -> R.string.touch_customize_control_l2
        PsxControlKeys.R1 -> R.string.touch_customize_control_r1
        PsxControlKeys.R2 -> R.string.touch_customize_control_r2
        PsxControlKeys.SELECT -> R.string.touch_customize_control_select
        PsxControlKeys.START -> R.string.touch_customize_control_start
        PsxControlKeys.STICK_LEFT -> R.string.touch_customize_control_stick_left
        PsxControlKeys.STICK_RIGHT -> R.string.touch_customize_control_stick_right
        PsxControlKeys.L3 -> R.string.touch_customize_control_l3
        PsxControlKeys.R3 -> R.string.touch_customize_control_r3
        PsxControlKeys.ANALOG -> R.string.touch_customize_control_analog
        PsxControlKeys.SETTINGS -> R.string.touch_customize_control_settings
        PsxControlKeys.UI -> R.string.touch_customize_control_ui
        else -> R.string.touch_customize_control_dpad
    }
