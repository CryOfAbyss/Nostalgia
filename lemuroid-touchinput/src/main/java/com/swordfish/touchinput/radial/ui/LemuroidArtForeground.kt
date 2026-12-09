package com.swordfish.touchinput.radial.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.ui.DefaultCrossForeground

/**
 * Nostalgia (run 21): foreground that renders one of the approved
 * Nostalgia PS1 button artworks (full-bleed PNG: the artwork already
 * contains the button face, border and glyph) instead of the stock
 * glass surface + vector glyph. Press feedback is a subtle scale-down
 * and full opacity while pressed. [opacity] is the per-control opacity
 * coming from the layout customization (1.0f = stock look).
 */
@Composable
fun LemuroidArtButtonForeground(
    pressed: State<Boolean>,
    @DrawableRes artRes: Int,
    opacity: Float = 1.0f,
) {
    val theme = LocalLemuroidPadTheme.current
    Image(
        painter = painterResource(artRes),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier =
            Modifier
                .fillMaxSize()
                .padding(theme.foregroundPadding)
                .graphicsLayer {
                    alpha = opacity * if (pressed.value) 1.0f else 0.9f
                    val scale = if (pressed.value) 0.92f else 1.0f
                    scaleX = scale
                    scaleY = scale
                },
    )
}

/**
 * Nostalgia (run 21): cross (D-Pad) foreground rendering the four
 * approved DPAD artworks, one per direction dial. A direction whose
 * control state is hidden renders nothing; its input is additionally
 * masked by the game view model, so a hidden direction is really off.
 * The composite (center) foreground is empty: the four artworks are
 * standalone buttons, there is no shared glass disc behind them.
 */
@Composable
fun LemuroidArtCrossForeground(
    allowDiagonals: Boolean,
    directionState: State<Offset>,
    controlStates: Map<String, TouchControllerSettingsManager.ControlState>,
) {
    fun state(key: String): TouchControllerSettingsManager.ControlState =
        controlStates[key] ?: TouchControllerSettingsManager.ControlState()

    DefaultCrossForeground(
        modifier = Modifier.fillMaxSize(),
        directionState = directionState,
        allowDiagonals = allowDiagonals,
        leftDial = {
            val s = state(PsxControlKeys.DPAD_LEFT)
            if (s.visible) {
                LemuroidArtButtonForeground(
                    pressed = it,
                    artRes = R.drawable.nostalgia_psx_dpad_left,
                    opacity = s.opacity,
                )
            }
        },
        rightDial = {
            val s = state(PsxControlKeys.DPAD_RIGHT)
            if (s.visible) {
                LemuroidArtButtonForeground(
                    pressed = it,
                    artRes = R.drawable.nostalgia_psx_dpad_right,
                    opacity = s.opacity,
                )
            }
        },
        topDial = {
            val s = state(PsxControlKeys.DPAD_UP)
            if (s.visible) {
                LemuroidArtButtonForeground(
                    pressed = it,
                    artRes = R.drawable.nostalgia_psx_dpad_up,
                    opacity = s.opacity,
                )
            }
        },
        bottomDial = {
            val s = state(PsxControlKeys.DPAD_DOWN)
            if (s.visible) {
                LemuroidArtButtonForeground(
                    pressed = it,
                    artRes = R.drawable.nostalgia_psx_dpad_down,
                    opacity = s.opacity,
                )
            }
        },
        foregroundComposite = { },
    )
}
