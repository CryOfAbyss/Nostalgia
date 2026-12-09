package com.swordfish.touchinput.radial.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.max
import androidx.core.content.edit
import com.swordfish.lemuroid.common.compose.pxToDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber

class TouchControllerSettingsManager(private val sharedPreferences: SharedPreferences) {
    enum class Orientation {
        PORTRAIT,
        LANDSCAPE,
    }

    /**
     * Nostalgia (run 21): per-control customization for the PSX pads.
     * Stored inside [Settings] so it is automatically persisted per
     * layout slot (see the slot-aware functions below). Keys are the
     * constants in [PsxControlKeys].
     *
     * Run 28 (Stage 5e): [x], [y] and [scale] carry the free-position
     * transform used by the PSX free-position pad: the control's center
     * as a fraction of the pad area and a size multiplier. They are
     * nullable (null = built-in default placement) and were added with
     * defaults, so settings JSON written by run 21 keeps decoding
     * unchanged: existing visibility/opacity survive untouched.
     */
    @Serializable
    data class ControlState(
        val visible: Boolean = true,
        val opacity: Float = 1.0f,
        val x: Float? = null,
        val y: Float? = null,
        val scale: Float? = null,
    )

    /**
     * Nostalgia (run 28): preferences of the free-position pad editor
     * (grid size in dp and the snap-to-grid toggle). These are global
     * editor preferences, not per-layout data, so they live under their
     * own preference key rather than inside [Settings].
     */
    @Serializable
    data class EditorPrefs(
        val gridSize: Float = DEFAULT_GRID_SIZE,
        val snapToGrid: Boolean = true,
    )

    @Serializable
    data class Settings(
        val scale: Float = DEFAULT_SCALE,
        val rotation: Float = DEFAULT_ROTATION,
        val marginX: Float = DEFAULT_MARGIN_X,
        val marginY: Float = DEFAULT_MARGIN_Y,
        val controlStates: Map<String, ControlState> = emptyMap(),
    ) {
        fun controlState(key: String): ControlState = controlStates[key] ?: ControlState()
    }

    private fun computeInsetsPaddings(
        density: Density,
        insets: WindowInsets,
    ): PaddingValues {
        val result =
            PaddingValues(
                insets.getLeft(density, layoutDirection = LayoutDirection.Ltr).pxToDp(density),
                insets.getTop(density).pxToDp(density),
                insets.getRight(density, layoutDirection = LayoutDirection.Ltr).pxToDp(density),
                insets.getBottom(density).pxToDp(density),
            )
        return result
    }

    private val cachedSettings = mutableMapOf<String, MutableStateFlow<Settings?>>()

    fun observeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        density: Density,
        insets: WindowInsets,
    ): Flow<Settings> = observeSettings(touchControllerID, orientation, LAYOUT_SLOT_1, density, insets)

    /**
     * Nostalgia (run 21): slot-aware variant backing the PSX Dual Layout.
     * Slot [LAYOUT_SLOT_1] is the legacy single profile (its preference
     * key is unchanged, so existing customizations become Layout 1).
     * Slot [LAYOUT_SLOT_2] uses its own key; while nothing is stored for
     * it, its effective value is a copy of Layout 1, which is exactly the
     * "Layout 2 starts as a copy of Layout 1" rule. Non-PSX controllers
     * ignore the slot entirely and always use the legacy key.
     */
    fun observeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        slot: Int,
        density: Density,
        insets: WindowInsets,
    ): Flow<Settings> {
        val paddings = computeInsetsPaddings(density, insets)
        val horizontalPadding =
            max(
                paddings.calculateLeftPadding(LayoutDirection.Ltr),
                paddings.calculateRightPadding(LayoutDirection.Ltr),
            )
        val verticalPadding = paddings.calculateBottomPadding()
        val defaultSettings =
            Settings(
                scale = DEFAULT_SCALE,
                rotation = DEFAULT_ROTATION,
                marginX = horizontalPadding.value / MAX_MARGINS,
                marginY = verticalPadding.value / MAX_MARGINS,
            )
        val settingsKey = getPreferenceString(touchControllerID, orientation, slot)
        val cachedStateFlow =
            cachedSettings.getOrPut(settingsKey) {
                val storedString =
                    sharedPreferences.getString(settingsKey, null)
                        ?: if (slot == LAYOUT_SLOT_2 && isDualLayoutController(touchControllerID)) {
                            // First use of Layout 2: initialize as a copy of Layout 1.
                            sharedPreferences.getString(
                                getPreferenceString(touchControllerID, orientation, LAYOUT_SLOT_1),
                                null,
                            )
                        } else {
                            null
                        }
                val currentSettings =
                    storedString?.let { Json.decodeFromString(Settings.serializer(), it) }

                MutableStateFlow(currentSettings)
            }
        return cachedStateFlow.map { raw ->
            val settings = raw ?: defaultSettings
            if (isDualLayoutController(touchControllerID)) {
                // The UI (layout switch) button is shared by both layouts:
                // its state lives in a dedicated preference and is overlaid
                // onto whichever slot is being observed.
                settings.copy(
                    controlStates = settings.controlStates + (PsxControlKeys.UI to readSharedUiButtonState()),
                )
            } else {
                settings
            }
        }
    }

    suspend fun storeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        settings: Settings,
    ) = storeSettings(touchControllerID, orientation, LAYOUT_SLOT_1, settings)

    suspend fun storeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        slot: Int,
        settings: Settings,
    ) {
        Timber.d("Updating touch settings for $touchControllerID at $orientation slot $slot to $settings")
        updateCachedSettings(touchControllerID, orientation, slot, settings)
        withContext(Dispatchers.IO) {
            sharedPreferences.edit {
                putString(
                    getPreferenceString(touchControllerID, orientation, slot),
                    Json.encodeToString(Settings.serializer(), settings),
                )
                if (isDualLayoutController(touchControllerID)) {
                    // Keep the shared UI-button state in sync (see observeSettings).
                    putString(
                        UI_BUTTON_STATE_KEY,
                        Json.encodeToString(
                            ControlState.serializer(),
                            settings.controlState(PsxControlKeys.UI),
                        ),
                    )
                }
            }
        }
    }

    private fun updateCachedSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        slot: Int,
        settings: Settings?,
    ) {
        val cacheKey = getPreferenceString(touchControllerID, orientation, slot)
        val cacheFlow = cachedSettings.getOrPut(cacheKey) { MutableStateFlow(settings) }
        cacheFlow.value = settings
    }

    suspend fun resetSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
    ) = resetSettings(touchControllerID, orientation, LAYOUT_SLOT_1)

    suspend fun resetSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        slot: Int,
    ) {
        updateCachedSettings(touchControllerID, orientation, slot, null)
        withContext(Dispatchers.IO) {
            sharedPreferences.edit {
                remove(getPreferenceString(touchControllerID, orientation, slot))
            }
        }
    }

    private fun readSharedUiButtonState(): ControlState =
        sharedPreferences.getString(UI_BUTTON_STATE_KEY, null)
            ?.let { runCatching { Json.decodeFromString(ControlState.serializer(), it) }.getOrNull() }
            ?: ControlState()

    // Nostalgia (run 28): free-position editor preferences (grid size +
    // snap toggle), cached in a StateFlow like the pad settings.
    private var cachedEditorPrefs: MutableStateFlow<EditorPrefs>? = null

    fun observeEditorPrefs(): Flow<EditorPrefs> {
        val flow =
            cachedEditorPrefs ?: MutableStateFlow(
                sharedPreferences.getString(EDITOR_PREFS_KEY, null)
                    ?.let { runCatching { Json.decodeFromString(EditorPrefs.serializer(), it) }.getOrNull() }
                    ?: EditorPrefs(),
            ).also { cachedEditorPrefs = it }
        return flow
    }

    suspend fun storeEditorPrefs(prefs: EditorPrefs) {
        val flow =
            cachedEditorPrefs ?: MutableStateFlow(prefs).also { cachedEditorPrefs = it }
        flow.value = prefs
        withContext(Dispatchers.IO) {
            sharedPreferences.edit {
                putString(
                    EDITOR_PREFS_KEY,
                    Json.encodeToString(EditorPrefs.serializer(), prefs),
                )
            }
        }
    }

    companion object {
        const val DEFAULT_SCALE = 0.5f
        const val DEFAULT_ROTATION = 0.0f
        const val DEFAULT_MARGIN_X = 0.0f
        const val DEFAULT_MARGIN_Y = 0.0f

        const val MAX_ROTATION = 45f
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.5f

        const val MAX_MARGINS = 96f

        // Nostalgia (run 21): Dual Layout slots for the PSX pads.
        const val LAYOUT_SLOT_1 = 0
        const val LAYOUT_SLOT_2 = 1

        private const val UI_BUTTON_STATE_KEY = "touch_controller_ui_button_state"

        // Nostalgia (run 28): free-position editor preferences.
        const val DEFAULT_GRID_SIZE = 64f
        private const val EDITOR_PREFS_KEY = "touch_editor_prefs"

        fun isDualLayoutController(controllerID: TouchControllerID): Boolean =
            controllerID == TouchControllerID.PSX || controllerID == TouchControllerID.PSX_DUALSHOCK
    }

    private fun getPreferenceString(
        controllerID: TouchControllerID,
        orientation: Orientation,
    ): String = getPreferenceString(controllerID, orientation, LAYOUT_SLOT_1)

    private fun getPreferenceString(
        controllerID: TouchControllerID,
        orientation: Orientation,
        slot: Int,
    ): String {
        val base = "touch_controller_settings_${controllerID}_${orientation.ordinal}"
        return if (slot == LAYOUT_SLOT_2 && isDualLayoutController(controllerID)) {
            "${base}_layout2"
        } else {
            base
        }
    }
}
