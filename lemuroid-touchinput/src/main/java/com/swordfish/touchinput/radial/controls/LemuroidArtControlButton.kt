package com.swordfish.touchinput.radial.controls

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.ui.LemuroidArtButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope

/**
 * Nostalgia (run 21): a secondary-dial button rendered with the approved
 * Nostalgia button artwork instead of the stock glass background and
 * glyph foreground. Same [ControlButton], same id and touch behavior as
 * [LemuroidControlButton]; only the rendering changes (the artwork
 * carries its own button face, so the background is empty).
 */
context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun LemuroidArtControlButton(
    modifier: Modifier = Modifier,
    id: Id.Key,
    @DrawableRes artRes: Int,
    opacity: Float = 1.0f,
) {
    val theme = LocalLemuroidPadTheme.current
    ControlButton(
        modifier = modifier.padding(theme.padding),
        id = id,
        foreground = { LemuroidArtButtonForeground(pressed = it, artRes = artRes, opacity = opacity) },
        background = { },
    )
}
