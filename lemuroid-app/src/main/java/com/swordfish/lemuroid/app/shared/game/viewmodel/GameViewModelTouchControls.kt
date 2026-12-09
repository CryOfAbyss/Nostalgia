package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.view.KeyEvent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.settings.PsxControlKeys
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.inputevents.InputEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTouchControls(
    private val settingsManager: SettingsManager,
    private val touchControllerSettingsManager: TouchControllerSettingsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val inputs: GameViewModelInput,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    private val touchControlId = MutableStateFlow(TouchControllerID.GB)
    private val screenOrientation = MutableStateFlow(TouchControllerSettingsManager.Orientation.PORTRAIT)
    private val menuPressed = MutableStateFlow(false)
    private val showEditControls = MutableStateFlow(false)
    private val hapticFeedbackMode = MutableStateFlow(HapticFeedbackMode.NONE)

    // Nostalgia (run 21): Dual Layout state. A session always starts on
    // Layout 1; the pad's UI button toggles the slot in-game.
    private val layoutSlot = MutableStateFlow(TouchControllerSettingsManager.LAYOUT_SLOT_1)
    private val currentSettings = MutableStateFlow<TouchControllerSettingsManager.Settings?>(null)

    override fun onCreate(owner: LifecycleOwner) {
        owner.launchOnState(Lifecycle.State.CREATED) {
            getTouchControllerConfig().safeCollect {
                touchControlId.value = it.touchControllerID
            }
        }
        owner.launchOnState(Lifecycle.State.CREATED) {
            withContext(Dispatchers.IO) {
                hapticFeedbackMode.value = HapticFeedbackMode.parse(settingsManager.hapticFeedbackMode())
            }
        }
    }

    fun getTouchControlsSettings(
        density: Density,
        insets: WindowInsets,
    ): Flow<TouchControllerSettingsManager.Settings?> {
        return combine(
            touchControlId,
            screenOrientation,
            layoutSlot,
        ) { touchControlId, orientation, slot -> Triple(touchControlId, orientation, slot) }
            .flatMapLatest { (touchControlId, orientation, slot) ->
                touchControllerSettingsManager.observeSettings(
                    touchControlId,
                    orientation,
                    slot,
                    density,
                    insets,
                )
            }
            .onEach { currentSettings.value = it }
    }

    // Nostalgia (run 21): Dual Layout accessors used by the pad's UI
    // button (via handleVirtualInputEvent) and by the Edit Controls
    // dialog's Layout 1 / Layout 2 selector.
    fun getLayoutSlot(): StateFlow<Int> = layoutSlot

    fun setLayoutSlot(slot: Int) {
        layoutSlot.value = slot
    }

    private fun toggleLayoutSlot() {
        layoutSlot.value =
            if (layoutSlot.value == TouchControllerSettingsManager.LAYOUT_SLOT_1) {
                TouchControllerSettingsManager.LAYOUT_SLOT_2
            } else {
                TouchControllerSettingsManager.LAYOUT_SLOT_1
            }
    }

    fun getTouchHapticFeedbackMode(): Flow<HapticFeedbackMode> {
        return hapticFeedbackMode
    }

    fun updateTouchControllerSettings(touchControllerSettings: TouchControllerSettingsManager.Settings) {
        scope.launch {
            touchControllerSettingsManager.storeSettings(
                touchControlId.value,
                screenOrientation.value,
                layoutSlot.value,
                touchControllerSettings,
            )
        }
    }

    fun resetTouchControls() {
        scope.launch {
            touchControllerSettingsManager.resetSettings(
                touchControlId.value,
                screenOrientation.value,
                layoutSlot.value,
            )
        }
    }

    fun updateScreenOrientation(orientation: TouchControllerSettingsManager.Orientation) {
        screenOrientation.value = orientation
    }

    fun isTouchControllerVisible(): Flow<Boolean> {
        return inputs.getEnabledInputDevices()
            .map { it.isEmpty() }
    }

    fun getTouchControllerConfig(): Flow<ControllerConfig> {
        return inputs.getControllerConfigState()
            .map { it[0] }
            .filterNotNull()
            .distinctUntilChanged()
    }

    fun handleVirtualInputEvent(events: List<InputEvent>) {
        // Nostalgia (run 21): the PSX pads' UI button toggles the Dual
        // Layout slot. It is consumed here and never forwarded to the
        // core (handleVirtualInputButton drops it as well).
        val layoutEvent =
            events.firstOrNull {
                it is InputEvent.Button && it.id == ComposeTouchLayouts.KEYCODE_LAYOUT_SWITCH
            } as? InputEvent.Button
        if (layoutEvent?.pressed == true) {
            toggleLayoutSlot()
        }

        val menuEvent = events.firstOrNull { it is InputEvent.Button && it.id == KeyEvent.KEYCODE_BUTTON_MODE }
        if (menuEvent != null) {
            onMenuPressed((menuEvent as InputEvent.Button).pressed)
        }

        events.forEach { event ->
            when (event) {
                is InputEvent.Button -> {
                    handleVirtualInputButton(event)
                }

                is InputEvent.DiscreteDirection -> {
                    handleVirtualInputDirection(event.id, event.direction.x, -event.direction.y)
                }

                is InputEvent.ContinuousDirection -> {
                    handleVirtualInputDirection(event.id, event.direction.x, -event.direction.y)
                }
            }
        }
    }

    private fun onMenuPressed(pressed: Boolean) {
        if (pressed) {
            // Nostalgia (run 22): a normal press of the touch menu (gear)
            // button opens the menu immediately; the stock behaviour
            // waited for a 500 ms hold. The menuPressed guard makes it
            // fire exactly once per press, even if the pad keeps
            // emitting press events while the button stays held.
            if (!menuPressed.value) {
                menuPressed.value = true
                sideEffects.showMenu(tilt, inputs)
            }
        } else {
            menuPressed.value = false
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        // The button-up event can be lost while the menu activity
        // covers the game (the pad stops receiving touch events), which
        // would leave menuPressed stuck on and swallow the next press
        // through the once-per-press guard above. Reset it whenever
        // the game screen comes back to the foreground.
        menuPressed.value = false
    }

    fun isMenuPressed(): Flow<Boolean> {
        return menuPressed
    }

    fun isEditControlsShown(): Flow<Boolean> {
        return showEditControls
    }

    fun showEditControls(show: Boolean) {
        showEditControls.value = show
    }

    private fun handleVirtualInputButton(event: InputEvent.Button) {
        // Nostalgia (run 21): the UI (layout switch) button sends no game input.
        if (event.id == ComposeTouchLayouts.KEYCODE_LAYOUT_SWITCH) return
        // Nostalgia (run 21): hidden PSX face buttons send no input either;
        // their (invisible) touch slots stay so the pad does not reflow.
        if (isHiddenPsxFaceButton(event.id)) return
        val action = if (event.pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        retroGameView.retroGameView?.sendKeyEvent(action, event.id)
    }

    private fun isPsxController(): Boolean =
        TouchControllerSettingsManager.isDualLayoutController(touchControlId.value)

    private fun isHiddenPsxFaceButton(keyCode: Int): Boolean {
        if (!isPsxController()) return false
        val controlKey =
            when (keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> PsxControlKeys.CIRCLE
                KeyEvent.KEYCODE_BUTTON_B -> PsxControlKeys.CROSS
                KeyEvent.KEYCODE_BUTTON_Y -> PsxControlKeys.SQUARE
                KeyEvent.KEYCODE_BUTTON_X -> PsxControlKeys.TRIANGLE
                else -> return false
            }
        return currentSettings.value?.controlStates?.get(controlKey)?.visible == false
    }

    private fun handleVirtualInputDirection(
        id: Int,
        xAxis: Float,
        yAxis: Float,
    ) {
        var finalX = xAxis
        var finalY = yAxis
        // Nostalgia (run 21): mask hidden PSX D-Pad directions. PadKit's
        // cross is a single control with no per-direction switch, so the
        // per-direction visibility toggles are enforced here: a hidden
        // direction's component is zeroed before reaching the core.
        // In this handler yAxis > 0 means UP (callers negate the raw y).
        if (id == ComposeTouchLayouts.MOTION_SOURCE_DPAD && isPsxController()) {
            val states = currentSettings.value?.controlStates.orEmpty()
            fun isVisible(key: String) = states[key]?.visible != false
            if (!isVisible(PsxControlKeys.DPAD)) {
                finalX = 0f
                finalY = 0f
            } else {
                if (!isVisible(PsxControlKeys.DPAD_LEFT) && finalX < 0f) finalX = 0f
                if (!isVisible(PsxControlKeys.DPAD_RIGHT) && finalX > 0f) finalX = 0f
                if (!isVisible(PsxControlKeys.DPAD_UP) && finalY > 0f) finalY = 0f
                if (!isVisible(PsxControlKeys.DPAD_DOWN) && finalY < 0f) finalY = 0f
            }
        }
        when (id) {
            ComposeTouchLayouts.MOTION_SOURCE_DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, finalX, finalY)
            }

            ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    finalX,
                    finalY,
                )
            }

            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    finalX,
                    finalY,
                )
            }

            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    finalX,
                    finalY,
                )
                retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, finalX, finalY)
            }

            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    finalX,
                    finalY,
                )
            }
        }
    }

    companion object {
        const val MENU_LOADING_ANIMATION_MILLIS = 500
    }
}
