package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences
import androidx.core.content.edit
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ControllerConfigsManager(private val sharedPreferences: Lazy<SharedPreferences>) {
    suspend fun getControllerConfigs(
        systemId: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): Map<Int, ControllerConfig> =
        withContext(Dispatchers.IO) {
            systemCoreConfig.controllerConfigs.entries
                .associate { (port, controllers) ->
                    val currentName =
                        sharedPreferences.get().getString(
                            getSharedPreferencesId(systemId.dbname, systemCoreConfig.coreID, port),
                            null,
                        )

                    val currentController =
                        controllers
                            .firstOrNull { it.name == currentName } ?: controllers.first()

                    port to currentController
                }
        }

    /**
     * Nostalgia (run 28): persist a controller config choice for one
     * port, using the same preference key the game menu's Controllers
     * option reads. Used by the touch pad's ANALOG button to switch
     * the pad (and the core's device type) at runtime.
     */
    suspend fun setControllerConfig(
        systemId: SystemID,
        systemCoreConfig: SystemCoreConfig,
        port: Int,
        config: ControllerConfig,
    ) = withContext(Dispatchers.IO) {
        sharedPreferences.get().edit {
            putString(
                getSharedPreferencesId(systemId.dbname, systemCoreConfig.coreID, port),
                config.name,
            )
        }
    }

    companion object {
        fun getSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
        ) = "pref_key_controller_type_${systemId}_${coreID.coreName}_$port"
    }
}
