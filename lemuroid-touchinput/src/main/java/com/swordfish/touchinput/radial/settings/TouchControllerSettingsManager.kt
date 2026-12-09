package com.swordfish.touchinput.radial.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.max
import androidx.core.content.edit
import com.swordfish.lemuroid.common.compose.pxToDp
import com.swordfish.touchinput.radial.free.PsxPadDefaults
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
     * Slot [LAYOUT_SLOT_2] uses its own key. Non-PSX controllers ignore
     * the slot entirely and always use the legacy key.
     *
     * Run 32: Layout 2's copy of Layout 1 is a ONE-TIME SNAPSHOT
     * (PPSSPP Classic semantics), not a live mirror. Run 21 served
     * slot 1's settings whenever slot 2 had nothing stored, so later
     * Layout 1 edits kept propagating. Now, the first time slot 2's
     * settings flow is created with nothing stored for slot 2 (and
     * something stored for slot 1), slot 1's stored JSON is copied
     * verbatim into slot 2's preference — that creation is the
     * materialization trigger — and the two slots are fully
     * independent from then on. Copying the raw string instead of
     * going through [storeSettings] leaves the shared UI-button
     * preference untouched; the read-time overlay in the returned
     * flow still applies the shared UI state on top, exactly as
     * before. Resetting slot 2 re-snapshots (see [resetSettings]).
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
                var storedString = sharedPreferences.getString(settingsKey, null)
                if (storedString == null && slot == LAYOUT_SLOT_2 &&
                    isDualLayoutController(touchControllerID)
                ) {
                    // Run 32: materialize the Layout 2 snapshot (see
                    // the function doc). Nothing is written when
                    // Layout 1 has nothing stored either — slot 2
                    // then simply serves the defaults until its own
                    // first store (or a later fresh snapshot).
                    val slot1String =
                        sharedPreferences.getString(
                            getPreferenceString(touchControllerID, orientation, LAYOUT_SLOT_1),
                            null,
                        )
                    if (slot1String != null) {
                        sharedPreferences.edit { putString(settingsKey, slot1String) }
                        storedString = slot1String
                    }
                }
                val currentSettings =
                    storedString?.let { Json.decodeFromString(Settings.serializer(), it) }

                MutableStateFlow(currentSettings)
            }
        return cachedStateFlow.map { raw ->
            var settings = raw ?: defaultSettings
            if (isDualLayoutController(touchControllerID)) {
                // The UI (layout switch) button is shared by both layouts:
                // its state lives in a dedicated preference and is overlaid
                // onto whichever slot is being observed.
                settings =
                    settings.copy(
                        controlStates = settings.controlStates + (PsxControlKeys.UI to readSharedUiButtonState()),
                    )
                settings = deriveDpadDirectionStates(settings)
            }
            settings
        }
    }

    /**
     * Nostalgia (run 32): migration for the per-direction D-Pad.
     * Under runs 28-31 the cross was one control, so users may have a
     * stored transform (x/y/scale) on the group
     * [PsxControlKeys.DPAD] key but none on the direction keys. When
     * that is the case, each direction's missing transform components
     * are derived here — at read time, without rewriting storage —
     * by applying the group transform to the run-29 dial geometry:
     * the dial centers sit at the group center plus the dial offsets
     * scaled by the group scale (converted from dp to pad fractions
     * through the reference pad area), and a dial's scale is the
     * group scale (a dial's base size is half the cross's). The group
     * key itself keeps only its master visibility/opacity role.
     * Directions that already carry a full transform of their own are
     * left alone, and any later settings write stores the merged
     * (derived) values like any other, which is what makes the
     * derivation effectively one-time.
     */
    private fun deriveDpadDirectionStates(settings: Settings): Settings {
        val group = settings.controlState(PsxControlKeys.DPAD)
        if (group.x == null && group.y == null && group.scale == null) {
            return settings
        }
        val groupTransform = PsxPadDefaults.resolve(PsxControlKeys.DPAD, group)
        var result = settings
        for (key in PsxPadDefaults.DIRECTION_KEYS) {
            val state = result.controlState(key)
            if (state.x != null && state.y != null && state.scale != null) continue
            val (dxDp, dyDp) = PsxPadDefaults.directionOffsetDp(key)
            val derived =
                state.copy(
                    x = state.x
                        ?: (groupTransform.cx +
                            dxDp * groupTransform.scale / PsxPadDefaults.REFERENCE_WIDTH_DP),
                    y = state.y
                        ?: (groupTransform.cy +
                            dyDp * groupTransform.scale / PsxPadDefaults.REFERENCE_HEIGHT_DP),
                    scale = state.scale ?: groupTransform.scale,
                )
            result = result.copy(controlStates = result.controlStates + (key to derived))
        }
        return result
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
        if (slot == LAYOUT_SLOT_2 && isDualLayoutController(touchControllerID)) {
            // Nostalgia (run 32): resetting Layout 2 restores the
            // snapshot behavior — Layout 2 immediately becomes a fresh
            // copy of Layout 1, materialized into its own preference
            // (or plain defaults when Layout 1 has nothing stored),
            // instead of falling back to defaults until the next
            // process start as the run-21 live mirror did.
            val slot2Key = getPreferenceString(touchControllerID, orientation, slot)
            val slot1String =
                withContext(Dispatchers.IO) {
                    val raw =
                        sharedPreferences.getString(
                            getPreferenceString(touchControllerID, orientation, LAYOUT_SLOT_1),
                            null,
                        )
                    sharedPreferences.edit {
                        if (raw != null) {
                            putString(slot2Key, raw)
                        } else {
                            remove(slot2Key)
                        }
                    }
                    raw
                }
            val snapshot =
                slot1String?.let {
                    runCatching { Json.decodeFromString(Settings.serializer(), it) }.getOrNull()
                }
            updateCachedSettings(touchControllerID, orientation, slot, snapshot)
            return
        }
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
