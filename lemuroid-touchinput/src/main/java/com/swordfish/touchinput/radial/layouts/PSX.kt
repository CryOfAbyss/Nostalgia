package com.swordfish.touchinput.radial.layouts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.layouts.shared.PsxControlCross
import com.swordfish.touchinput.radial.layouts.shared.PsxControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonL1
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonL2
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonR1
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonR2
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonSelect
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonSettings
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonStart
import com.swordfish.touchinput.radial.layouts.shared.PsxSecondaryButtonUi
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenuPlaceholder
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.PadKitScope

/**
 * Nostalgia (run 21): the digital PSX pad renders the approved Nostalgia
 * PS1 button artwork (see PsxControls.kt). Control ids, positions and
 * touch behavior are unchanged from the stock layout.
 */
@Composable
fun PadKitScope.PSXLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutLeft(
        settings = settings,
        modifier = modifier,
        primaryDial = {
            if (settings.controlState(PsxControlKeys.DPAD).visible) {
                PsxControlCross(settings)
            }
        },
        secondaryDials = {
            PsxSecondaryButtonL1(settings)
            PsxSecondaryButtonL2(settings)
            PsxSecondaryButtonSelect(settings, position = 2)
            SecondaryButtonMenuPlaceholder(settings)
        },
    )
}

@Composable
fun PadKitScope.PSXRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutRight(
        settings = settings,
        modifier = modifier,
        primaryDial = { PsxControlFaceButtons(settings) },
        secondaryDials = {
            PsxSecondaryButtonR1(settings)
            PsxSecondaryButtonR2(settings)
            PsxSecondaryButtonStart(settings, position = 2)
            PsxSecondaryButtonSettings(settings)
            PsxSecondaryButtonUi(settings)
        },
    )
}
