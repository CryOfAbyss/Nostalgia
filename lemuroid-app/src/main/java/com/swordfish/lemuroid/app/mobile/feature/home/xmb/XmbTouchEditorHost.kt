package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.game.PsxTouchEditorOverlay
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuNavy
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuTheme
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.touchinput.radial.LemuroidPadTheme
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.free.PsxPadEditMode
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.config.HapticFeedbackType
import kotlinx.coroutines.launch

/**
 * Nostalgia (run 31): the home host for the PSX touch-control editor,
 * opened from Pengaturan → Kontrol ("Edit Kontrol Sentuh") so the pad
 * can be arranged without launching a game — the PPSSPP arrangement.
 *
 * It supplies [PsxTouchEditorOverlay] with the same contract the game
 * screen supplies through GameViewModelTouchControls:
 * - a [TouchControllerSettingsManager] over the same harmony
 *   SharedPreferences Dagger provides to the game screen
 *   (LemuroidApplicationModule.sharedPreferences is
 *   [SharedPreferencesHelper.getSharedPreferences]), so every key and
 *   the settings JSON are identical, including the per-slot defaults
 *   rule (run 33: an unedited Layout 2 is the factory default layout)
 *   and the shared UI-button state, which live inside the manager;
 * - landscape orientation (the app is landscape-locked), the same
 *   density and display-cutout insets the game screen passes;
 * - the same observe / store / reset calls: control-state writes
 *   merge into the latest observed settings and are stored for the
 *   current controller + slot, exactly like
 *   GameViewModelTouchControls.updateControlState.
 *
 * The pad itself is composed in edit mode only (the overlay passes
 * the pad a no-op input sink), so nothing can emit game input here.
 * Local UI state starts fresh on every open — Layout 1, Pindah mode,
 * digital pad — and a pad switch drops the in-progress selection and
 * returns to Pindah, mirroring the in-game pad switch.
 */
@Composable
fun XmbTouchEditorHost(onExit: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val displayCutout = WindowInsets.displayCutout
    val scope = rememberCoroutineScope()

    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    val settingsManager = remember { TouchControllerSettingsManager(prefs) }

    var dualShock by remember { mutableStateOf(false) }
    var layoutSlot by remember { mutableStateOf(TouchControllerSettingsManager.LAYOUT_SLOT_1) }
    var editMode by remember { mutableStateOf(PsxPadEditMode.MOVE) }
    var selectedControl by remember { mutableStateOf<String?>(null) }

    val controllerID =
        if (dualShock) TouchControllerID.PSX_DUALSHOCK else TouchControllerID.PSX
    val orientation = TouchControllerSettingsManager.Orientation.LANDSCAPE

    val settingsState =
        remember(controllerID, layoutSlot) {
            settingsManager.observeSettings(
                controllerID,
                orientation,
                layoutSlot,
                density,
                displayCutout,
            )
        }.collectAsState(null)
    val settings = settingsState.value

    val editorPrefsState =
        remember { settingsManager.observeEditorPrefs() }
            .collectAsState(TouchControllerSettingsManager.EditorPrefs())

    // The same haptic-feedback mode the game screen applies: the raw
    // pref (default "press", as in SettingsManager) parsed and mapped
    // exactly like MobileGameScreen does.
    val hapticFeedbackType =
        remember {
            when (
                HapticFeedbackMode.parse(
                    prefs.getString(
                        context.getString(R.string.pref_key_haptic_feedback_mode),
                        "press",
                    ) ?: "press",
                )
            ) {
                HapticFeedbackMode.NONE -> HapticFeedbackType.NONE
                HapticFeedbackMode.PRESS -> HapticFeedbackType.PRESS
                HapticFeedbackMode.PRESS_RELEASE -> HapticFeedbackType.PRESS_RELEASE
            }
        }

    BackHandler { onExit() }

    GameMenuTheme {
        // The pad reads LocalLemuroidPadTheme; the in-game host
        // provides it around the editor (run 30) and so does this one.
        CompositionLocalProvider(LocalLemuroidPadTheme provides LemuroidPadTheme()) {
            if (settings != null) {
                PsxTouchEditorOverlay(
                    settings = settings,
                    dualShock = dualShock,
                    layoutSlot = layoutSlot,
                    editMode = editMode,
                    editorPrefs = editorPrefsState.value,
                    selectedControl = selectedControl,
                    onSelectLayoutSlot = { layoutSlot = it },
                    onSelectEditMode = { mode ->
                        editMode = mode
                        if (mode == PsxPadEditMode.NONE) {
                            selectedControl = null
                        }
                    },
                    onSelectControl = { selectedControl = it },
                    onPersistControlState = { key, state ->
                        // GameViewModelTouchControls.updateControlState:
                        // merge into the latest observed settings, then
                        // store for the same controller/orientation/slot.
                        settings?.let { current ->
                            val merged =
                                current.copy(
                                    controlStates = current.controlStates + (key to state),
                                )
                            scope.launch {
                                settingsManager.storeSettings(
                                    controllerID,
                                    orientation,
                                    layoutSlot,
                                    merged,
                                )
                            }
                        }
                    },
                    onUpdateEditorPrefs = { newPrefs ->
                        scope.launch { settingsManager.storeEditorPrefs(newPrefs) }
                    },
                    onResetCurrentSlot = {
                        scope.launch {
                            settingsManager.resetSettings(
                                controllerID,
                                orientation,
                                layoutSlot,
                            )
                        }
                    },
                    onExit = onExit,
                    hapticFeedbackType = hapticFeedbackType,
                    showPadSelector = true,
                    onSelectPad = { useDualShock ->
                        if (useDualShock != dualShock) {
                            dualShock = useDualShock
                            selectedControl = null
                            editMode = PsxPadEditMode.MOVE
                        }
                    },
                )
            } else {
                // The settings flow is StateFlow-backed and emits
                // immediately; this only covers the first frame.
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(GameMenuNavy),
                )
            }
        }
    }
}
