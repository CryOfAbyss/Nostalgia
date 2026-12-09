package com.swordfish.touchinput.radial.free

import com.swordfish.touchinput.radial.settings.PsxControlKeys

/**
 * Nostalgia (run 28, Stage 5e): a free-position control transform for
 * the PSX pads. [cx]/[cy] are the control's center as fractions of the
 * pad area (0f..1f, origin top-left, y down); [scale] multiplies the
 * control's base size.
 */
data class PsxControlTransform(
    val cx: Float,
    val cy: Float,
    val scale: Float,
)

/**
 * Nostalgia (run 28, Stage 5e): built-in placements for the PSX
 * free-position pad. A control whose stored
 * [com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.ControlState]
 * has no x/y/scale yet uses these values. The defaults approximate the
 * run-21 radial layout in landscape (D-Pad bottom-left, face buttons
 * bottom-right, shoulders arcing above them, Select/Start bottom
 * center with ANALOG between them — as on a real DualShock), so the
 * pad looks right out of the box; on the DualShock pad the sticks sit
 * below the D-Pad / face buttons with L3/R3 below their sticks, per
 * the approved analog add-on layout.
 *
 * Run 29: placements tightened after the first device test. Every
 * default center was verified against a conservative 800x360 dp
 * landscape pad area: each center keeps at least half the control's
 * base size from every edge, so nothing is clipped at default scale
 * (the D-Pad moved right a touch, L3/R3 up a touch). The gear
 * (SETTINGS) and UI buttons move to the top center, side by side,
 * mirroring the PPSSPP Classic editor layout the user works with.
 * Stored user positions are unaffected: these values only apply while
 * a control has no stored transform.
 *
 * Run 32: the D-Pad's four directions are individual free-position
 * controls. Their default centers are the run-29 cross's dial
 * centers, expressed as pad-area fractions through the same
 * conservative 800x360 dp reference area ([REFERENCE_WIDTH_DP] x
 * [REFERENCE_HEIGHT_DP]): the dials sat 0.22 x the 204 dp cross size
 * from the cross center, at half the cross size each. The group
 * [PsxControlKeys.DPAD] entry remains only as the master
 * visibility/opacity toggle and as the migration source for pads
 * customized under runs 28-31 (see
 * TouchControllerSettingsManager's direction derivation).
 */
object PsxPadDefaults {
    const val MIN_SCALE = 0.4f
    const val MAX_SCALE = 2.5f

    /**
     * Run 32: the reference pad area (dp) through which D-Pad dial
     * offsets (a dp quantity inside the cross) are converted to
     * pad-area fractions (the storage format). It is the conservative
     * landscape area the run-29 defaults were verified against.
     */
    const val REFERENCE_WIDTH_DP = 800f
    const val REFERENCE_HEIGHT_DP = 360f

    private const val CROSS_CENTER_X = 0.135f
    private const val CROSS_CENTER_Y = 0.58f
    private const val CROSS_SIZE_DP = 204f

    /** A direction dial's size at cross scale 1: half the cross. */
    private const val DIAL_SIZE_DP = CROSS_SIZE_DP * 0.5f

    /** A dial center's distance from the cross center (run-29 plus). */
    private const val DIAL_OFFSET_DP = CROSS_SIZE_DP * 0.22f

    /** The four D-Pad direction control keys, in canonical order. */
    val DIRECTION_KEYS: List<String> =
        listOf(
            PsxControlKeys.DPAD_UP,
            PsxControlKeys.DPAD_DOWN,
            PsxControlKeys.DPAD_LEFT,
            PsxControlKeys.DPAD_RIGHT,
        )

    fun isDirectionKey(key: String): Boolean = key in DIRECTION_KEYS

    /**
     * Offset (dp, x right / y down) of a direction dial's center from
     * the cross center at cross scale 1 — the run-29 dial geometry,
     * used for the defaults below and for the group-to-directions
     * migration derivation.
     */
    fun directionOffsetDp(key: String): Pair<Float, Float> =
        when (key) {
            PsxControlKeys.DPAD_UP -> 0f to -DIAL_OFFSET_DP
            PsxControlKeys.DPAD_DOWN -> 0f to DIAL_OFFSET_DP
            PsxControlKeys.DPAD_LEFT -> -DIAL_OFFSET_DP to 0f
            PsxControlKeys.DPAD_RIGHT -> DIAL_OFFSET_DP to 0f
            else -> 0f to 0f
        }

    /** Base size (dp) of a control at scale 1.0. */
    fun baseSizeDp(key: String): Float =
        when (key) {
            PsxControlKeys.DPAD -> 204f
            PsxControlKeys.DPAD_UP,
            PsxControlKeys.DPAD_DOWN,
            PsxControlKeys.DPAD_LEFT,
            PsxControlKeys.DPAD_RIGHT,
            -> DIAL_SIZE_DP
            PsxControlKeys.TRIANGLE,
            PsxControlKeys.CIRCLE,
            PsxControlKeys.SQUARE,
            PsxControlKeys.CROSS,
            -> 68f
            PsxControlKeys.L1,
            PsxControlKeys.L2,
            PsxControlKeys.R1,
            PsxControlKeys.R2,
            -> 62f
            PsxControlKeys.SELECT,
            PsxControlKeys.START,
            -> 56f
            PsxControlKeys.SETTINGS,
            PsxControlKeys.UI,
            PsxControlKeys.ANALOG,
            -> 50f
            PsxControlKeys.STICK_LEFT,
            PsxControlKeys.STICK_RIGHT,
            -> 136f
            PsxControlKeys.L3,
            PsxControlKeys.R3,
            -> 46f
            else -> 56f
        }

    /** Default center of a control, as fractions of the pad area. */
    fun defaultCenter(key: String): Pair<Float, Float> =
        when (key) {
            PsxControlKeys.DPAD -> CROSS_CENTER_X to CROSS_CENTER_Y
            // Run 32: the dials' run-29 positions inside the cross,
            // converted through the reference pad area.
            PsxControlKeys.DPAD_UP ->
                CROSS_CENTER_X to (CROSS_CENTER_Y - DIAL_OFFSET_DP / REFERENCE_HEIGHT_DP)
            PsxControlKeys.DPAD_DOWN ->
                CROSS_CENTER_X to (CROSS_CENTER_Y + DIAL_OFFSET_DP / REFERENCE_HEIGHT_DP)
            PsxControlKeys.DPAD_LEFT ->
                (CROSS_CENTER_X - DIAL_OFFSET_DP / REFERENCE_WIDTH_DP) to CROSS_CENTER_Y
            PsxControlKeys.DPAD_RIGHT ->
                (CROSS_CENTER_X + DIAL_OFFSET_DP / REFERENCE_WIDTH_DP) to CROSS_CENTER_Y
            PsxControlKeys.TRIANGLE -> 0.880f to 0.33f
            PsxControlKeys.CIRCLE -> 0.948f to 0.52f
            PsxControlKeys.CROSS -> 0.880f to 0.71f
            PsxControlKeys.SQUARE -> 0.812f to 0.52f
            PsxControlKeys.L1 -> 0.070f to 0.23f
            PsxControlKeys.L2 -> 0.158f to 0.16f
            PsxControlKeys.R1 -> 0.930f to 0.23f
            PsxControlKeys.R2 -> 0.842f to 0.16f
            PsxControlKeys.SELECT -> 0.435f to 0.90f
            PsxControlKeys.START -> 0.565f to 0.90f
            PsxControlKeys.ANALOG -> 0.500f to 0.90f
            PsxControlKeys.SETTINGS -> 0.460f to 0.11f
            PsxControlKeys.UI -> 0.540f to 0.11f
            PsxControlKeys.STICK_LEFT -> 0.295f to 0.72f
            PsxControlKeys.STICK_RIGHT -> 0.705f to 0.72f
            PsxControlKeys.L3 -> 0.295f to 0.925f
            PsxControlKeys.R3 -> 0.705f to 0.925f
            else -> 0.5f to 0.5f
        }

    /** Controls rendered (and hit-tested) by the free pad, bottom first. */
    fun controls(dualShock: Boolean): List<String> =
        if (dualShock) {
            listOf(
                PsxControlKeys.STICK_LEFT,
                PsxControlKeys.STICK_RIGHT,
                PsxControlKeys.DPAD_UP,
                PsxControlKeys.DPAD_DOWN,
                PsxControlKeys.DPAD_LEFT,
                PsxControlKeys.DPAD_RIGHT,
                PsxControlKeys.TRIANGLE,
                PsxControlKeys.CIRCLE,
                PsxControlKeys.SQUARE,
                PsxControlKeys.CROSS,
                PsxControlKeys.L1,
                PsxControlKeys.L2,
                PsxControlKeys.R1,
                PsxControlKeys.R2,
                PsxControlKeys.SELECT,
                PsxControlKeys.START,
                PsxControlKeys.ANALOG,
                PsxControlKeys.L3,
                PsxControlKeys.R3,
                PsxControlKeys.SETTINGS,
                PsxControlKeys.UI,
            )
        } else {
            listOf(
                PsxControlKeys.DPAD_UP,
                PsxControlKeys.DPAD_DOWN,
                PsxControlKeys.DPAD_LEFT,
                PsxControlKeys.DPAD_RIGHT,
                PsxControlKeys.TRIANGLE,
                PsxControlKeys.CIRCLE,
                PsxControlKeys.SQUARE,
                PsxControlKeys.CROSS,
                PsxControlKeys.L1,
                PsxControlKeys.L2,
                PsxControlKeys.R1,
                PsxControlKeys.R2,
                PsxControlKeys.SELECT,
                PsxControlKeys.START,
                PsxControlKeys.ANALOG,
                PsxControlKeys.SETTINGS,
                PsxControlKeys.UI,
            )
        }

    /** The transform a control effectively uses: stored values win over defaults. */
    fun resolve(
        key: String,
        state: com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.ControlState,
    ): PsxControlTransform {
        val (defaultX, defaultY) = defaultCenter(key)
        return PsxControlTransform(
            cx = state.x ?: defaultX,
            cy = state.y ?: defaultY,
            scale = (state.scale ?: 1f).coerceIn(MIN_SCALE, MAX_SCALE),
        )
    }
}
