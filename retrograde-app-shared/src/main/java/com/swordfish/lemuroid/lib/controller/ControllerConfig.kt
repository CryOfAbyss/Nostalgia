package com.swordfish.lemuroid.lib.controller

import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.TouchControllerID
import java.io.Serializable

data class ControllerConfig(
    val name: String,
    val displayName: Int,
    val touchControllerID: TouchControllerID,
    val allowTouchRotation: Boolean = false,
    val allowTouchOverlay: Boolean = true,
    val mergeDPADAndLeftStickEvents: Boolean = false,
    // Acceptable core-reported controller descriptions for this config.
    // Different cores name the same pad differently (e.g. PCSX-ReARMed
    // reports "dualshock", SwanStation "Analog Controller (DualShock)"),
    // so a config may list every name it answers to. Empty = match by
    // libretroId only, as before.
    val libretroDescriptors: List<String> = emptyList(),
    val libretroId: Int? = null,
    val tiltConfigurations: List<TiltConfiguration> = emptyList(),
) : Serializable {
    fun getTouchControllerConfig(): TouchControllerID.Config {
        return TouchControllerID.getConfig(touchControllerID)
    }
}
