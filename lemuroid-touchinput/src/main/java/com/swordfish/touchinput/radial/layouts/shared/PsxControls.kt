package com.swordfish.touchinput.radial.layouts.shared

import android.view.KeyEvent
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.controls.LemuroidArtControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.LemuroidArtButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidArtCrossForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/**
 * Nostalgia (run 21): PSX-only controls rendered with the approved
 * Nostalgia PS1 button artwork. Ids, radial positions and touch behavior
 * are identical to the stock shared controls they replace; only the
 * rendering changes, plus per-control visibility/opacity read from
 * [TouchControllerSettingsManager.Settings.controlStates]:
 *
 * - secondary buttons are omitted entirely when hidden (no rendering,
 *   no input);
 * - face buttons keep their slot (so the remaining buttons do not
 *   reflow) but render nothing when hidden, and the game view model
 *   drops their input events;
 * - D-Pad directions render nothing when hidden, and the game view
 *   model masks their input (see GameViewModelTouchControls).
 */

context(PadKitScope)
@Composable
fun PsxControlCross(settings: TouchControllerSettingsManager.Settings) {
    LemuroidControlCross(
        id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
        background = { },
        foreground = {
            LemuroidArtCrossForeground(
                allowDiagonals = true,
                directionState = it,
                controlStates = settings.controlStates,
            )
        },
    )
}

context(PadKitScope)
@Composable
fun PsxControlFaceButtons(settings: TouchControllerSettingsManager.Settings) {
    LemuroidControlFaceButtons(
        ids =
            persistentListOf(
                Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
                Id.Key(KeyEvent.KEYCODE_BUTTON_X),
            ),
        background = { },
        foregroundComposite = { },
        idsForegrounds =
            persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                Id.Key(KeyEvent.KEYCODE_BUTTON_A) to {
                    PsxFaceForeground(settings, PsxControlKeys.CIRCLE, R.drawable.nostalgia_psx_button_circle, it)
                },
                Id.Key(KeyEvent.KEYCODE_BUTTON_B) to {
                    PsxFaceForeground(settings, PsxControlKeys.CROSS, R.drawable.nostalgia_psx_button_cross, it)
                },
                Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to {
                    PsxFaceForeground(settings, PsxControlKeys.SQUARE, R.drawable.nostalgia_psx_button_square, it)
                },
                Id.Key(KeyEvent.KEYCODE_BUTTON_X) to {
                    PsxFaceForeground(settings, PsxControlKeys.TRIANGLE, R.drawable.nostalgia_psx_button_triangle, it)
                },
            ),
    )
}

@Composable
private fun PsxFaceForeground(
    settings: TouchControllerSettingsManager.Settings,
    controlKey: String,
    @DrawableRes artRes: Int,
    pressed: State<Boolean>,
) {
    val state = settings.controlState(controlKey)
    if (state.visible) {
        LemuroidArtButtonForeground(pressed = pressed, artRes = artRes, opacity = state.opacity)
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonL1(settings: TouchControllerSettingsManager.Settings) {
    val state = settings.controlState(PsxControlKeys.L1)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier = Modifier.radialPosition(90f),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
            artRes = R.drawable.nostalgia_psx_button_l1,
            opacity = state.opacity,
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonL2(settings: TouchControllerSettingsManager.Settings) {
    val state = settings.controlState(PsxControlKeys.L2)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier = Modifier.radialPosition(120f),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
            artRes = R.drawable.nostalgia_psx_button_l2,
            opacity = state.opacity,
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonR1(settings: TouchControllerSettingsManager.Settings) {
    val state = settings.controlState(PsxControlKeys.R1)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier = Modifier.radialPosition(90f),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
            artRes = R.drawable.nostalgia_psx_button_r1,
            opacity = state.opacity,
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonR2(settings: TouchControllerSettingsManager.Settings) {
    val state = settings.controlState(PsxControlKeys.R2)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier = Modifier.radialPosition(60f),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_R2),
            artRes = R.drawable.nostalgia_psx_button_r2,
            opacity = state.opacity,
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonSelect(
    settings: TouchControllerSettingsManager.Settings,
    position: Int = 0,
) {
    val state = settings.controlState(PsxControlKeys.SELECT)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier = Modifier.radialPosition(120f - 30f * position),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
            artRes = R.drawable.nostalgia_psx_button_select,
            opacity = state.opacity,
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonStart(
    settings: TouchControllerSettingsManager.Settings,
    position: Int = 0,
) {
    val state = settings.controlState(PsxControlKeys.START)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier = Modifier.radialPosition(60f + 30f * position),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
            artRes = R.drawable.nostalgia_psx_button_start,
            opacity = state.opacity,
        )
    }
}

/**
 * The SETTINGS (gear) button: same control and id as the stock
 * [SecondaryButtonMenu] (KEYCODE_BUTTON_MODE, hold to open the in-game
 * menu), rendered with the gear artwork.
 */
context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonSettings(settings: TouchControllerSettingsManager.Settings) {
    val state = settings.controlState(PsxControlKeys.SETTINGS)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier =
                Modifier.radialPosition(
                    -60f + 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION,
                ),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
            artRes = R.drawable.nostalgia_psx_button_settings,
            opacity = state.opacity,
        )
    }
}

/**
 * The UI button: switches Layout 1 <-> Layout 2. It emits the sentinel
 * [ComposeTouchLayouts.KEYCODE_LAYOUT_SWITCH] id, which the game view
 * model intercepts; it never reaches the core as game input. Its
 * position is fixed by this layout code, identical in both layouts, and
 * its visibility/opacity state is shared between the layouts (kept in
 * sync by [TouchControllerSettingsManager]).
 */
context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun PsxSecondaryButtonUi(settings: TouchControllerSettingsManager.Settings) {
    val state = settings.controlState(PsxControlKeys.UI)
    if (state.visible) {
        LemuroidArtControlButton(
            modifier =
                Modifier.radialPosition(
                    -120f + 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION,
                ),
            id = Id.Key(ComposeTouchLayouts.KEYCODE_LAYOUT_SWITCH),
            artRes = R.drawable.nostalgia_psx_button_ui,
            opacity = state.opacity,
        )
    }
}
