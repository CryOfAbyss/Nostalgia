package com.swordfish.touchinput.radial.settings

/**
 * Nostalgia (run 21): stable keys identifying every customizable control
 * of the PSX touch pads. They index
 * [TouchControllerSettingsManager.Settings.controlStates] and are shared
 * by the PSX layouts (which render the controls), the game view model
 * (which masks input for hidden controls) and the Edit Controls dialog
 * (which edits the states).
 *
 * Run 28 (Stage 5e): the analog add-on keys ([STICK_LEFT], [STICK_RIGHT],
 * [L3], [R3], [ANALOG]) join for the DualShock free-position pad.
 * [ANALOG] also lives on the digital pad, so the mode switch toggles
 * in both directions like on a real DualShock.
 */
object PsxControlKeys {
    const val DPAD = "dpad"
    const val DPAD_UP = "dpad_up"
    const val DPAD_DOWN = "dpad_down"
    const val DPAD_LEFT = "dpad_left"
    const val DPAD_RIGHT = "dpad_right"
    const val TRIANGLE = "triangle"
    const val CIRCLE = "circle"
    const val SQUARE = "square"
    const val CROSS = "cross"
    const val L1 = "l1"
    const val L2 = "l2"
    const val R1 = "r1"
    const val R2 = "r2"
    const val SELECT = "select"
    const val START = "start"
    const val SETTINGS = "settings"
    const val UI = "ui"

    // Nostalgia (run 28): DualShock analog add-on controls. ANALOG is
    // shared with the digital pad (see ALL); the rest are DualShock-only.
    const val STICK_LEFT = "stick_left"
    const val STICK_RIGHT = "stick_right"
    const val L3 = "l3"
    const val R3 = "r3"
    const val ANALOG = "analog"

    /**
     * Every control shown in the Edit Controls visibility list for the
     * digital pad, in order. ANALOG is appended last so all existing
     * rows keep their positions; it is the digital pad's way back to
     * DualShock mode.
     */
    val ALL: List<String> =
        listOf(
            DPAD,
            DPAD_UP,
            DPAD_DOWN,
            DPAD_LEFT,
            DPAD_RIGHT,
            TRIANGLE,
            CIRCLE,
            SQUARE,
            CROSS,
            L1,
            L2,
            R1,
            R2,
            SELECT,
            START,
            SETTINGS,
            UI,
            ANALOG,
        )

    /**
     * Nostalgia (run 28): the Edit Controls visibility list for the
     * DualShock pad: the digital list plus the analog controls, inserted
     * after Start and before the Settings gear.
     */
    val ALL_DUALSHOCK: List<String> =
        listOf(
            DPAD,
            DPAD_UP,
            DPAD_DOWN,
            DPAD_LEFT,
            DPAD_RIGHT,
            TRIANGLE,
            CIRCLE,
            SQUARE,
            CROSS,
            L1,
            L2,
            R1,
            R2,
            SELECT,
            START,
            STICK_LEFT,
            STICK_RIGHT,
            L3,
            R3,
            ANALOG,
            SETTINGS,
            UI,
        )
}
