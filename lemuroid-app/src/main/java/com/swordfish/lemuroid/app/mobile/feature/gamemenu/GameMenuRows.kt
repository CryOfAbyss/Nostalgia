package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.storage.base.SettingValueState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Nostalgia (run 22): menu label with the CryOfAbyssTEAM press effect,
 * the same feedback as the PPSSPP Classic / Dolphin menus. The row
 * itself never changes background; while the row is pressed the label
 * lights up with a tight white glow hugging the glyphs (zero-offset
 * shadow, so there is no diffuse backdrop halo) and sinks slightly,
 * returning on release.
 */
@Composable
internal fun GameMenuPressGlowText(
    text: String,
    pressed: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    Text(
        text = text,
        modifier =
            modifier.graphicsLayer {
                translationY = if (pressed) 1.5.dp.toPx() else 0f
            },
        color = if (pressed) Color.White else GameMenuText,
        style =
            style.copy(
                shadow =
                    if (pressed) {
                        Shadow(
                            color = Color.White,
                            offset = Offset.Zero,
                            blurRadius = 12f,
                        )
                    } else {
                        null
                    },
            ),
    )
}

/**
 * Nostalgia (run 22): tappable game-menu row. Plain text on the navy
 * background (transparent container, no ripple), with the press glow
 * driven by the row's own interaction source.
 */
@Composable
internal fun GameMenuMenuLink(
    title: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    ListItem(
        modifier =
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        headlineContent = { GameMenuPressGlowText(text = title, pressed = pressed) },
        leadingContent = icon,
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GameMenuText,
                leadingIconColor = GameMenuMuted,
            ),
    )
}

/**
 * Nostalgia (run 22): list-picker row for the game menu (disk change,
 * tilt sensor). Selection behaviour mirrors LemuroidSettingsList
 * exactly — the tapped item is reported immediately, the stored value
 * only changes when a different item is picked, and the dialog closes
 * after a short delay — but the row itself is a [GameMenuMenuLink] so
 * it gets the same press glow as the other menu rows. The home panel
 * only uses this without a subtitle, so none is rendered.
 */
@Composable
internal fun GameMenuSettingsList(
    state: SettingValueState<Int>,
    title: String,
    items: List<String>,
    icon: @Composable () -> Unit,
    onItemSelected: (Int, String) -> Unit,
) {
    if (state.value >= items.size) {
        throw IndexOutOfBoundsException("Current value for $title list setting cannot be grater than items size")
    }

    var showDialog by remember { mutableStateOf(false) }

    GameMenuMenuLink(
        title = title,
        icon = icon,
        onClick = { showDialog = true },
    )

    if (!showDialog) return

    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val onSelected: (Int, Boolean) -> Unit = { selectedIndex, updateState ->
        coroutineScope.launch {
            if (updateState) state.value = selectedIndex
            delay(200)
            showDialog = false
        }
    }

    AlertDialog(
        title = { Text(text = title) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .selectableGroup(),
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected by rememberUpdatedState(newValue = state.value == index)
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .selectable(
                                    role = Role.RadioButton,
                                    selected = isSelected,
                                    onClick = {
                                        onSelected(index, !isSelected)
                                        onItemSelected(index, items[index])
                                    },
                                ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }
            }
        },
        onDismissRequest = { showDialog = false },
        confirmButton = {},
        dismissButton = {},
    )
}
