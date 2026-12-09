package com.swordfish.touchinput.radial.settings

/**
 * Nostalgia (run 21): stable keys identifying every customizable control
 * of the PSX touch pads. They index
 * [TouchControllerSettingsManager.Settings.controlStates] and are shared
 * by the PSX layouts (which render the controls), the game view model
 * (which masks input for hidden controls) and the Edit Controls dialog
 * (which edits the states). Analog sticks and L3/R3 are deliberately not
 * here yet; they join with the analog add-on.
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

    /** Every control shown in the Edit Controls visibility list, in order. */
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
        )
}
