package com.swordfish.lemuroid.app.mobile.feature.game

import android.graphics.RectF
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelTouchControls.Companion.MENU_LOADING_ANIMATION_MILLIS
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LemuroidPadTheme
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.free.PsxFreePad
import com.swordfish.touchinput.radial.free.PsxPadEditMode
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.GlassSurface
import com.swordfish.touchinput.radial.ui.LemuroidButtonPressFeedback
import gg.padkit.PadKit
import gg.padkit.config.HapticFeedbackType
import gg.padkit.inputstate.InputState

@Composable
fun MobileGameScreen(viewModel: BaseGameScreenViewModel) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = constraints.maxWidth > constraints.maxHeight

        LaunchedEffect(isLandscape) {
            val orientation =
                if (isLandscape) {
                    TouchControllerSettingsManager.Orientation.LANDSCAPE
                } else {
                    TouchControllerSettingsManager.Orientation.PORTRAIT
                }
            viewModel.onScreenOrientationChanged(orientation)
        }

        val controllerConfigState = viewModel.getTouchControllerConfig().collectAsState(null)
        val touchControlsVisibleState = viewModel.isTouchControllerVisible().collectAsState(false)
        val touchControllerSettingsState =
            viewModel
                .getTouchControlsSettings(LocalDensity.current, WindowInsets.displayCutout)
                .collectAsState(null)

        val touchControllerSettings = touchControllerSettingsState.value
        val currentControllerConfig = controllerConfigState.value

        val tiltConfiguration = viewModel.getTiltConfiguration().collectAsState(TiltConfiguration.Disabled)
        val tiltSimulatedStates = viewModel.getSimulatedTiltEvents().collectAsState(InputState())
        val tiltSimulatedControls = remember { derivedStateOf { tiltConfiguration.value.controlIds() } }

        val touchGamePads = currentControllerConfig?.getTouchControllerConfig()
        val leftGamePad = touchGamePads?.leftComposable
        val rightGamePad = touchGamePads?.rightComposable

        // Nostalgia (run 28): the PSX pads use the free-position pad
        // instead of the PadKit radial composables.
        val isPsxPad =
            currentControllerConfig?.touchControllerID?.let {
                TouchControllerSettingsManager.isDualLayoutController(it)
            } == true
        val isDualShockPad =
            currentControllerConfig?.touchControllerID == TouchControllerID.PSX_DUALSHOCK
        val padEditModeState = viewModel.getPadEditMode().collectAsState(PsxPadEditMode.NONE)
        val selectedEditControlState = viewModel.getSelectedEditControl().collectAsState(null)
        val editorPrefsState =
            viewModel.getEditorPrefs()
                .collectAsState(TouchControllerSettingsManager.EditorPrefs())

        val hapticFeedbackMode =
            viewModel
                .getTouchHapticFeedbackMode()
                .collectAsState(HapticFeedbackMode.NONE)

        val padHapticFeedback =
            when (hapticFeedbackMode.value) {
                HapticFeedbackMode.NONE -> HapticFeedbackType.NONE
                HapticFeedbackMode.PRESS -> HapticFeedbackType.PRESS
                HapticFeedbackMode.PRESS_RELEASE -> HapticFeedbackType.PRESS_RELEASE
            }

        PadKit(
            modifier = Modifier.fillMaxSize(),
            onInputEvents = { viewModel.handleVirtualInputEvent(it) },
            hapticFeedbackType = padHapticFeedback,
            simulatedState = tiltSimulatedStates,
            simulatedControlIds = tiltSimulatedControls,
        ) {
            val localContext = LocalContext.current
            val lifecycle = LocalLifecycleOwner.current

            val fullScreenPosition = remember { mutableStateOf<Rect?>(null) }
            val viewportPosition = remember { mutableStateOf<Rect?>(null) }

            AndroidView(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { fullScreenPosition.value = it.boundsInRoot() },
                factory = {
                    viewModel.createRetroView(localContext, lifecycle)
                },
            )

            val fullPos = fullScreenPosition.value
            val viewPos = viewportPosition.value

            LaunchedEffect(fullPos, viewPos) {
                val gameView = viewModel.retroGameView.retroGameViewFlow()
                if (fullPos == null || viewPos == null) return@LaunchedEffect
                val viewport =
                    RectF(
                        (viewPos.left - fullPos.left) / fullPos.width,
                        (viewPos.top - fullPos.top) / fullPos.height,
                        (viewPos.right - fullPos.left) / fullPos.width,
                        (viewPos.bottom - fullPos.top) / fullPos.height,
                    )
                gameView.viewport = viewport
            }

            ConstraintLayout(
                modifier = Modifier.fillMaxSize(),
                constraintSet =
                    GameScreenLayout.buildConstraintSet(
                        isLandscape,
                        currentControllerConfig?.allowTouchOverlay ?: true,
                    ),
            ) {
                Box(
                    modifier =
                        Modifier
                            .layoutId(GameScreenLayout.CONSTRAINTS_GAME_VIEW)
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                            .onGloballyPositioned { viewportPosition.value = it.boundsInRoot() },
                )

                val isVisible =
                    touchControllerSettings != null &&
                        currentControllerConfig != null &&
                        touchControlsVisibleState.value

                if (isVisible) {
                    CompositionLocalProvider(LocalLemuroidPadTheme provides LemuroidPadTheme()) {
                        if (!isLandscape) {
                            PadContainer(
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_BOTTOM_CONTAINER),
                            )
                        } else if (!currentControllerConfig.allowTouchOverlay) {
                            PadContainer(
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_LEFT_CONTAINER),
                            )
                            PadContainer(
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_RIGHT_CONTAINER),
                            )
                        }

                        if (isPsxPad) {
                            // Nostalgia (run 28): free-position PSX pad.
                            // It lives inside the PadKit root (which
                            // keeps hosting tilt simulation and the
                            // central menu) but positions every control
                            // itself and feeds the same input handlers.
                            PsxFreePad(
                                settings = touchControllerSettings,
                                dualShock = isDualShockPad,
                                editMode = padEditModeState.value,
                                editorPrefs = editorPrefsState.value,
                                selectedControl = selectedEditControlState.value,
                                onSelectControl = { viewModel.setSelectedEditControl(it) },
                                onInputEvents = { viewModel.handleVirtualInputEvent(it) },
                                onPersistControlState = { key, state ->
                                    viewModel.updateControlState(key, state)
                                },
                                onExitEditMode = { viewModel.setPadEditMode(PsxPadEditMode.NONE) },
                                hapticFeedbackType = padHapticFeedback,
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_PSX_PAD),
                            )
                        } else {
                            leftGamePad?.invoke(
                                this,
                                Modifier.layoutId(GameScreenLayout.CONSTRAINTS_LEFT_PAD),
                                touchControllerSettings,
                            )
                            rightGamePad?.invoke(
                                this,
                                Modifier.layoutId(GameScreenLayout.CONSTRAINTS_RIGHT_PAD),
                                touchControllerSettings,
                            )
                        }

                        GameScreenRunningCentralMenu(
                            modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_GAME_CONTAINER),
                            controllerConfig = currentControllerConfig,
                            touchControllerSettings = touchControllerSettings,
                            viewModel = viewModel,
                        )
                    }
                }
            }
        }

        val isLoading =
            viewModel.loadingState
                .collectAsState(true)
                .value

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        // Nostalgia: FPS counter + watermark overlay, toggled by the
        // "Show FPS" switch on the XMB Grafis page (pref_key_show_fps).
        val showFps =
            booleanPreferenceState(
                com.swordfish.lemuroid.R.string.pref_key_show_fps,
                false,
            )
        if (showFps.value) {
            FpsOverlay(viewModel = viewModel)
        }
    }
}

/**
 * Real FPS counter: LibretroDroid exposes no frame-rate API, but
 * GLRetroView emits a FrameRendered event for every frame the core
 * actually presents, so counting those events over a sliding window is
 * the truthful presented frame rate. The CryOfAbyssTEAM watermark is
 * drawn directly beneath the counter (the watermark follows the FPS
 * counter, as in PPSSPP Classic).
 */
@Composable
private fun FpsOverlay(viewModel: BaseGameScreenViewModel) {
    val fpsState = remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val retroView = viewModel.retroGameView.retroGameViewFlow()
        var frames = 0
        var windowStart = System.nanoTime()
        retroView.getGLRetroEvents().collect { event ->
            if (event is GLRetroView.GLRetroEvents.FrameRendered) {
                frames++
                val now = System.nanoTime()
                val elapsedMs = (now - windowStart) / 1_000_000L
                if (elapsedMs >= 500L) {
                    fpsState.value = (frames * 1000L / elapsedMs).toInt()
                    frames = 0
                    windowStart = now
                }
            }
        }
    }

    Column(modifier = Modifier.padding(start = 16.dp, top = 16.dp)) {
        Text(
            text = "${fpsState.value} FPS",
            color = Color.White,
            style =
                MaterialTheme.typography.titleMedium.copy(
                    shadow =
                        Shadow(
                            color = Color.Black,
                            offset = Offset(1f, 1f),
                            blurRadius = 3f,
                        ),
                ),
        )
        Text(
            text = "CryOfAbyssTEAM",
            color = Color.White.copy(alpha = 0.75f),
            style =
                MaterialTheme.typography.labelSmall.copy(
                    shadow =
                        Shadow(
                            color = Color.Black,
                            offset = Offset(1f, 1f),
                            blurRadius = 3f,
                        ),
                ),
        )
    }
}

@Composable
private fun PadContainer(modifier: Modifier = Modifier) {
    val theme = LocalLemuroidPadTheme.current
    GlassSurface(
        modifier = modifier,
        cornerRadius = theme.level0CornerRadius,
        fillColor = theme.level0Fill,
        shadowColor = theme.level0Shadow,
        shadowWidth = theme.level0ShadowWidth,
    )
}

@Composable
private fun GameScreenRunningCentralMenu(
    modifier: Modifier = Modifier,
    viewModel: BaseGameScreenViewModel,
    touchControllerSettings: TouchControllerSettingsManager.Settings,
    controllerConfig: ControllerConfig,
) {
    val menuPressed = viewModel.isMenuPressed().collectAsState(false)
    Box(
        modifier = modifier.wrapContentSize(),
        contentAlignment = Alignment.Center,
    ) {
        LemuroidButtonPressFeedback(
            pressed = menuPressed.value,
            animationDurationMillis = MENU_LOADING_ANIMATION_MILLIS,
            icon = R.drawable.button_menu,
        )
        MenuEditTouchControls(viewModel, controllerConfig, touchControllerSettings)
    }
}

@Composable
private fun MenuEditTouchControls(
    viewModel: BaseGameScreenViewModel,
    controllerConfig: ControllerConfig,
    touchControllerSettings: TouchControllerSettingsManager.Settings,
) {
    val showEditControls = viewModel.isEditControlShown().collectAsState(false)
    if (!showEditControls.value) return

    Dialog(onDismissRequest = { viewModel.showEditControls(false) }) {
        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Nostalgia (run 21): Dual Layout selector + per-control
                // customization, PSX pads only. Other systems keep the
                // stock editor below, unchanged.
                val isPsxPad =
                    TouchControllerSettingsManager.isDualLayoutController(
                        controllerConfig.touchControllerID,
                    )
                if (isPsxPad) {
                    val layoutSlot =
                        viewModel.getLayoutSlot()
                            .collectAsState(TouchControllerSettingsManager.LAYOUT_SLOT_1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                viewModel.setLayoutSlot(TouchControllerSettingsManager.LAYOUT_SLOT_1)
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.touch_customize_layout_1),
                                fontWeight =
                                    if (layoutSlot.value == TouchControllerSettingsManager.LAYOUT_SLOT_1) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                            )
                        }
                        TextButton(
                            onClick = {
                                viewModel.setLayoutSlot(TouchControllerSettingsManager.LAYOUT_SLOT_2)
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.touch_customize_layout_2),
                                fontWeight =
                                    if (layoutSlot.value == TouchControllerSettingsManager.LAYOUT_SLOT_2) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                            )
                        }
                    }
                }
                if (isPsxPad) {
                    // Nostalgia (run 28): the free-position pad is edited
                    // on the pad itself, not with the stock radial
                    // sliders (which would do nothing for it). The two
                    // mode buttons close this dialog and put the pad
                    // into the chosen edit mode; grid preferences are
                    // global editor settings.
                    val editorPrefs =
                        viewModel.getEditorPrefs()
                            .collectAsState(TouchControllerSettingsManager.EditorPrefs())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                viewModel.setPadEditMode(PsxPadEditMode.MOVE)
                                viewModel.showEditControls(false)
                            },
                        ) {
                            Text(text = stringResource(R.string.touch_editor_move))
                        }
                        TextButton(
                            onClick = {
                                viewModel.setPadEditMode(PsxPadEditMode.RESIZE)
                                viewModel.showEditControls(false)
                            },
                        ) {
                            Text(text = stringResource(R.string.touch_editor_resize))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.touch_editor_snap),
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = editorPrefs.value.snapToGrid,
                            onCheckedChange = { snap ->
                                viewModel.updateEditorPrefs(
                                    editorPrefs.value.copy(snapToGrid = snap),
                                )
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.touch_editor_grid_size),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Slider(
                            value = editorPrefs.value.gridSize,
                            onValueChange = { gridSize ->
                                viewModel.updateEditorPrefs(
                                    editorPrefs.value.copy(gridSize = gridSize),
                                )
                            },
                            valueRange = 16f..128f,
                            steps = 6,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = editorPrefs.value.gridSize.toInt().toString(),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    MenuEditTouchControlRow(Icons.Default.OpenInFull, "Scale", 0f) {
                        Slider(
                            value = touchControllerSettings.scale,
                            onValueChange = {
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(scale = it),
                                )
                            },
                        )
                    }
                    MenuEditTouchControlRow(Icons.Default.Height, "Horizontal Margin", 90f) {
                        Slider(
                            value = touchControllerSettings.marginX,
                            onValueChange = {
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(marginX = it),
                                )
                            },
                        )
                    }
                    MenuEditTouchControlRow(Icons.Default.Height, "Vertical Margin", 0f) {
                        Slider(
                            value = touchControllerSettings.marginY,
                            onValueChange = {
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(marginY = it),
                                )
                            },
                        )
                    }
                    if (controllerConfig.allowTouchRotation) {
                        MenuEditTouchControlRow(Icons.Default.RotateLeft, "Rotate", 0f) {
                            Slider(
                                value = touchControllerSettings.rotation,
                                onValueChange = {
                                    viewModel.updateTouchControllerSettings(
                                        touchControllerSettings.copy(rotation = it),
                                    )
                                },
                            )
                        }
                    }
                }
                if (isPsxPad) {
                    // Nostalgia (run 21): per-control visibility + opacity,
                    // stored per layout in the current slot's settings.
                    var customizeExpanded by remember { mutableStateOf(false) }
                    TextButton(onClick = { customizeExpanded = !customizeExpanded }) {
                        Text(text = stringResource(R.string.touch_customize_customize))
                    }
                    if (customizeExpanded) {
                        // Nostalgia (run 28): on the DualShock pad the
                        // analog controls (both sticks, L3, R3, ANALOG)
                        // are individual rows here too, with the same
                        // per-layout visibility + opacity semantics.
                        val customizeKeys =
                            if (controllerConfig.touchControllerID == TouchControllerID.PSX_DUALSHOCK) {
                                PsxControlKeys.ALL_DUALSHOCK
                            } else {
                                PsxControlKeys.ALL
                            }
                        customizeKeys.forEach { controlKey ->
                            val controlState = touchControllerSettings.controlState(controlKey)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(psxControlLabelRes(controlKey)),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = controlState.visible,
                                        onCheckedChange = { visible ->
                                            viewModel.updateTouchControllerSettings(
                                                touchControllerSettings.copy(
                                                    controlStates =
                                                        touchControllerSettings.controlStates +
                                                            (controlKey to controlState.copy(visible = visible)),
                                                ),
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
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Slider(
                                            value = controlState.opacity,
                                            onValueChange = { opacity ->
                                                viewModel.updateTouchControllerSettings(
                                                    touchControllerSettings.copy(
                                                        controlStates =
                                                            touchControllerSettings.controlStates +
                                                                (controlKey to controlState.copy(opacity = opacity)),
                                                    ),
                                                )
                                            },
                                            valueRange = 0.1f..1f,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = { viewModel.resetTouchControls() },
                        modifier = Modifier.padding(8.dp),
                    ) {
                        Text(text = stringResource(R.string.touch_customize_button_reset))
                    }
                    TextButton(
                        onClick = { viewModel.showEditControls(false) },
                        modifier = Modifier.padding(8.dp),
                    ) {
                        Text(text = stringResource(R.string.touch_customize_button_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuEditTouchControlRow(
    icon: ImageVector,
    label: String,
    rotation: Float,
    slider: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            modifier = Modifier.rotate(rotation),
            imageVector = icon,
            contentDescription = label,
        )
        slider()
    }
}

// Nostalgia (run 21): labels for the PSX per-control visibility list.
@StringRes
private fun psxControlLabelRes(controlKey: String): Int =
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
