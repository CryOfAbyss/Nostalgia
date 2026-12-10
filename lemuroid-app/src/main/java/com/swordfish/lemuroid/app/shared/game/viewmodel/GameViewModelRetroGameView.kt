package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.game.ShaderChooser
import com.swordfish.lemuroid.app.shared.rumble.RumbleManager
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.common.coroutines.MutableStateProperty
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.view.disableTouchEvents
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.GameLoader
import com.swordfish.lemuroid.lib.game.GameLoaderError
import com.swordfish.lemuroid.lib.game.GameLoaderException
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.ViewportAlignment
import com.swordfish.libretrodroid.VirtualFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import kotlin.time.Duration.Companion.seconds

@OptIn(FlowPreview::class)
class GameViewModelRetroGameView(
    private val appContext: Context,
    private val system: GameSystem,
    private val systemCoreConfig: SystemCoreConfig,
    private val settingsManager: SettingsManager,
    private val coreVariablesManager: CoreVariablesManager,
    private val sideEffects: GameViewModelSideEffects,
    private val rumbleManager: RumbleManager,
    private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    sealed interface GameState {
        data object Uninitialized : GameState

        data class Loading(val message: String) : GameState

        data class Loaded(
            val gameData: GameLoader.GameData,
            val retroViewData: GLRetroViewData,
        ) : GameState

        data object Ready : GameState
    }

    private val gameState: MutableStateFlow<GameState> = MutableStateFlow(GameState.Uninitialized)

    private val retroGameViewFlow = MutableStateFlow<GLRetroView?>(null)
    var retroGameView: GLRetroView? by MutableStateProperty(retroGameViewFlow)

    // Nostalgia (run 42): session identity for the log lines — the game
    // being played plus its primary file, captured as the load flow
    // passes through initialize() and createRetroView().
    private var currentGame: Game? = null
    private var gameFileName: String? = null
    private var gameFileSizeBytes: Long? = null
    private var gameStartedLogged = false

    fun getGameState(): Flow<GameState> {
        return gameState.debounce(200)
    }

    suspend fun initialize(
        applicationContext: Context,
        game: Game,
        systemCoreConfig: SystemCoreConfig,
        gameLoader: GameLoader,
        requestLoadSave: Boolean,
    ) {
        val currentState = gameState.value
        if (currentState != GameState.Uninitialized) return

        currentGame = game

        val autoSaveEnabled = settingsManager.autoSave()
        val filter = settingsManager.screenFilter()
        val hdMode = settingsManager.hdMode()
        val hdModeQuality = settingsManager.hdModeQuality()
        val alignment = settingsManager.viewportAlignment()
        val lowLatencyAudio = settingsManager.lowLatencyAudio()
        val enableRumble = settingsManager.enableRumble()
        val directLoad = settingsManager.allowDirectGameLoad()
        val enableImmersiveMode = settingsManager.enableImmersiveMode()

        val hasMicrophonePermission =
            ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED

        val enableMicrophone = systemCoreConfig.supportsMicrophone && hasMicrophonePermission

        val loadingStatesFlow =
            gameLoader.load(
                applicationContext,
                game,
                requestLoadSave && autoSaveEnabled,
                systemCoreConfig,
                directLoad,
            )

        loadingStatesFlow
            .flowOn(Dispatchers.IO)
            .catch {
                // Nostalgia (run 42): record the real failure — class,
                // message and full stack — before it is converted into
                // the user-facing message below.
                com.swordfish.lemuroid.app.nostalgia.NostalgiaStorage.appendLog(
                    appContext,
                    "ERROR Game load failed: ${it.javaClass.name}: ${it.message}\n" +
                        Log.getStackTraceString(it),
                )
                val message =
                    if (it is GameLoaderException) {
                        getErrorMessage(it.error)
                    } else {
                        ""
                    }
                sideEffects.requestFailureFinish(message)
            }
            .debounce(200)
            .collect { loadingState ->
                gameState.value =
                    if (loadingState is GameLoader.LoadingState.Ready) {
                        Timber.i("Setting state to loaded")
                        val retroViewData =
                            buildRetroViewData(
                                applicationContext,
                                systemCoreConfig,
                                loadingState.gameData,
                                hdMode,
                                hdModeQuality,
                                filter,
                                alignment,
                                lowLatencyAudio,
                                enableRumble,
                                enableMicrophone,
                                enableImmersiveMode,
                            )
                        GameState.Loaded(
                            gameData = loadingState.gameData,
                            retroViewData = retroViewData,
                        )
                    } else {
                        GameState.Loading(getLoadingMessage(loadingState))
                    }
            }
    }

    fun createRetroView(
        context: Context,
        lifecycle: LifecycleOwner,
    ): Pair<GameLoader.GameData, GLRetroView> {
        val currentState = gameState.value
        if (currentState !is GameState.Loaded) throw IllegalStateException("Game is not loaded.")

        val result =
            GLRetroView(context, currentState.retroViewData)
                .apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                }

        if (!system.hasTouchScreen) {
            result.disableTouchEvents()
        }

        lifecycle.lifecycle.addObserver(result)

        if (BuildConfig.DEBUG) {
            runCatching {
                printRetroVariables(result)
            }
        }

        // Nostalgia (run 42): capture the primary game file for the
        // launch log line. Set before the view flow emits, so the line
        // written by initializeCoreVariablesFlow can rely on it.
        when (val gameFiles = currentState.gameData.gameFiles) {
            is RomFiles.Standard ->
                gameFiles.files.firstOrNull()?.let { file ->
                    gameFileName = file.name
                    gameFileSizeBytes = runCatching { file.length() }.getOrNull()
                }
            is RomFiles.Virtual ->
                gameFiles.files.firstOrNull()?.let { entry ->
                    gameFileName = File(entry.filePath).name
                    gameFileSizeBytes =
                        runCatching { entry.fd.statSize }.getOrNull()?.takeIf { it >= 0 }
                }
        }

        retroGameViewFlow.value = result
        gameState.value = GameState.Ready

        // Nostalgia (run 42): the load is only a success once the core
        // actually presents a frame; record that moment once per session.
        if (!gameStartedLogged) {
            gameStartedLogged = true
            scope.launch {
                try {
                    waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
                    com.swordfish.lemuroid.app.nostalgia.NostalgiaStorage.appendLog(
                        appContext,
                        "Game started: ${currentGame?.displayName() ?: "unknown"}",
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A session that never presents a frame simply has
                    // no "Game started" line; the failure itself is
                    // recorded through the ERROR lines.
                }
            }
        }

        return currentState.gameData to result
    }

    /**
     * Nostalgia (run 32): manual pause for the in-game touch editor,
     * which lives inside this activity and therefore never triggers
     * the lifecycle pause the game menu relies on. This mirrors
     * exactly what GLRetroView's lifecycle observer does when the
     * menu activity covers the game — ON_PAUSE: GLSurfaceView
     * .onPause() (render thread stops, so LibretroDroid.step() is no
     * longer called) + LibretroDroid.pause(); ON_RESUME:
     * LibretroDroid.resume() + GLSurfaceView.onResume(). Pause only:
     * never a stop, reset or state save.
     */
    fun pauseEmulation() {
        val view = retroGameView ?: return
        view.onPause()
        LibretroDroid.pause()
    }

    fun resumeEmulation() {
        val view = retroGameView ?: return
        LibretroDroid.resume()
        view.onResume()
    }

    suspend fun retroGameViewFlow() =
        retroGameViewFlow
            .filterNotNull()
            .first()

    suspend fun waitRetroGameViewInitialized() {
        retroGameViewFlow()
    }

    suspend inline fun <reified T> waitGLEvent() {
        val retroView = retroGameViewFlow()
        retroView.getGLRetroEvents()
            .filterIsInstance<T>()
            .first()
    }

    private fun buildRetroViewData(
        appContext: Context,
        systemCoreConfig: SystemCoreConfig,
        gameData: GameLoader.GameData,
        hdMode: Boolean,
        hdModeQuality: HDModeQuality,
        screenFilter: String,
        alignment: String,
        lowLatencyAudio: Boolean,
        requestRumble: Boolean,
        requestMicrophone: Boolean,
        enableImmersiveMode: Boolean,
    ): GLRetroViewData {
        return GLRetroViewData(appContext).apply {
            coreFilePath = gameData.coreLibrary

            when (val gameFiles = gameData.gameFiles) {
                is RomFiles.Standard -> {
                    gameFilePath = gameFiles.files.first().absolutePath
                }

                is RomFiles.Virtual -> {
                    gameVirtualFiles = gameFiles.files.map { VirtualFile(it.filePath, it.fd) }
                }
            }

            systemDirectory = gameData.systemDirectory.absolutePath
            savesDirectory = gameData.savesDirectory.absolutePath
            variables = gameData.coreVariables.map { Variable(it.key, it.value) }.toTypedArray()
            saveRAMState = gameData.saveRAMData
            shader =
                ShaderChooser.getShaderForSystem(
                    appContext,
                    hdMode,
                    hdModeQuality,
                    screenFilter,
                    GameSystem.findById(gameData.game.systemId),
                )
            viewportAlignment =
                when (alignment) {
                    "top" -> ViewportAlignment.TOP
                    "bottom" -> ViewportAlignment.BOTTOM
                    else -> ViewportAlignment.CENTER
                }
            preferLowLatencyAudio = lowLatencyAudio
            rumbleEventsEnabled = requestRumble
            skipDuplicateFrames = systemCoreConfig.skipDuplicateFrames
            enableMicrophone = requestMicrophone
            immersiveMode = buildImmersiveModeConfiguration(enableImmersiveMode)
        }
    }

    private fun buildImmersiveModeConfiguration(enableImmersiveMode: Boolean): ImmersiveMode? {
        return if (enableImmersiveMode) {
            ImmersiveMode(blendFactor = 0.05f)
        } else {
            null
        }
    }

    private fun getLoadingMessage(loadingState: GameLoader.LoadingState): String {
        return when (loadingState) {
            is GameLoader.LoadingState.LoadingCore -> {
                appContext.getString(com.swordfish.lemuroid.ext.R.string.game_loading_download_core)
            }

            is GameLoader.LoadingState.LoadingGame -> {
                appContext.getString(R.string.game_loading_preparing_game)
            }

            else -> ""
        }
    }

    private fun printRetroVariables(retroGameView: GLRetroView) {
        scope.launch {
            // Some cores do not immediately call SET_VARIABLES so we might need to wait a little bit
            delay(1.seconds)
            retroGameView.getVariables().forEach {
                Timber.i("Libretro variable: $it")
            }
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.STARTED) {
            initializeRetroGameViewErrorsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeCoreVariablesFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeRumbleFlow()
        }
    }

    private suspend fun initializeCoreVariablesFlow() {
        try {
            waitRetroGameViewInitialized()
            val options = coreVariablesManager.getOptionsForCore(system.id, systemCoreConfig)
            // Black-screen diagnostics: persist the exact variables handed to
            // the core so Logs/nostalgia.log shows the launch configuration.
            // Run 42: the line now also names the game and its file, and a
            // readable Settings summary of the effective configuration
            // follows it.
            val game = currentGame
            val launchLine =
                if (game != null) {
                    "Launch game=\"${game.displayName()}\" " +
                        "file=\"${gameFileName ?: game.fileName}\" " +
                        "size=${gameFileSizeBytes?.let { "$it B" } ?: "?"} " +
                        "core=${systemCoreConfig.coreID} system=${system.id.dbname} vars=" +
                        options.joinToString(", ") { "${it.key}=${it.value}" }
                } else {
                    "Launch core=${systemCoreConfig.coreID} system=${system.id.dbname} vars=" +
                        options.joinToString(", ") { "${it.key}=${it.value}" }
                }
            com.swordfish.lemuroid.app.nostalgia.NostalgiaStorage.appendLog(appContext, launchLine)
            buildSettingsSummary(options)?.let { summary ->
                com.swordfish.lemuroid.app.nostalgia.NostalgiaStorage.appendLog(appContext, summary)
            }
            updateCoreVariables(options)
        } catch (e: Exception) {
            Timber.e(e)
        }
    }

    /**
     * Nostalgia (run 42): one readable line with the EFFECTIVE settings
     * of the session. Values are resolved the way the core will run
     * them: the running core's own reported variables first (they carry
     * the core's internal defaults for anything the frontend never
     * set), overlaid with the frontend-resolved options — the core
     * config defaults merged with the stored user values, which
     * [initializeCoreVariablesFlow] is about to hand to the core. A
     * value that neither source can provide is written as "?" instead
     * of being silently dropped.
     */
    private fun buildSettingsSummary(options: List<CoreVariable>): String? {
        return runCatching {
            val effective = mutableMapOf<String, String>()
            runCatching {
                retroGameView?.getVariables()?.forEach { variable ->
                    val key = variable.key
                    val value = variable.value
                    if (key != null && value != null) {
                        effective[key] = value
                    }
                }
            }
            options.forEach { effective[it.key] = it.value }

            val fpsCounter =
                runCatching {
                    val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                    val key = appContext.getString(R.string.pref_key_show_fps)
                    if (prefs.getBoolean(key, false)) "on" else "off"
                }.getOrElse { "?" }

            fun field(key: String): String = effective[key] ?: "?"

            when (systemCoreConfig.coreID) {
                CoreID.SWANSTATION -> {
                    val scale = field("swanstation_GPU_ResolutionScale")
                    "Settings: core=SWANSTATION, " +
                        "renderer=${field("swanstation_GPU_Renderer")}, " +
                        "scale=${if (scale == "?") scale else "${scale}x"}, " +
                        "textureFilter=${field("swanstation_GPU_TextureFilter")}, " +
                        "pgxp=${field("swanstation_GPU_PGXPEnable")}, " +
                        "hdTextures=${field("swanstation_TextureReplacements_EnableVRAMWriteReplacements")}, " +
                        "preloadHd=${field("swanstation_TextureReplacements_PreloadTextures")}, " +
                        "fpsCounter=$fpsCounter"
                }
                CoreID.PCSX_REARMED ->
                    "Settings: core=PCSX_REARMED, " +
                        "frameskip=${field("pcsx_rearmed_frameskip")}, " +
                        "dynamicRecompiler=${field("pcsx_rearmed_drc")}, " +
                        "fpsCounter=$fpsCounter"
                else ->
                    "Settings: core=${systemCoreConfig.coreID}, " +
                        options.joinToString(", ") { "${it.key}=${it.value}" } +
                        ", fpsCounter=$fpsCounter"
            }
        }.getOrNull()
    }

    private suspend fun initializeRumbleFlow() {
        val retroGameView = retroGameViewFlow()
        val rumbleEvents = retroGameView.getRumbleEvents()
        rumbleManager.collectAndProcessRumbleEvents(systemCoreConfig, rumbleEvents)
    }

    private suspend fun initializeRetroGameViewErrorsFlow() {
        retroGameViewFlow().getGLRetroErrors()
            .catch { Timber.e(it, "Exception in GLRetroErrors. Ironic.") }
            .collect { handleRetroViewError(it) }
    }

    private fun updateCoreVariables(options: List<CoreVariable>) {
        val updatedVariables =
            options.map { Variable(it.key, it.value) }
                .toTypedArray()

        updatedVariables.forEach {
            Timber.i("Updating core variable: ${it.key} ${it.value}")
        }

        retroGameView?.updateVariables(*updatedVariables)
    }

    private fun handleRetroViewError(errorCode: Int) {
        Timber.e("Error in GLRetroView $errorCode")
        val gameLoaderError =
            when (errorCode) {
                GLRetroView.ERROR_GL_NOT_COMPATIBLE -> GameLoaderError.GLIncompatible
                GLRetroView.ERROR_LOAD_GAME -> GameLoaderError.LoadGame
                GLRetroView.ERROR_LOAD_LIBRARY -> GameLoaderError.LoadCore
                GLRetroView.ERROR_SERIALIZATION -> GameLoaderError.Saves
                else -> GameLoaderError.Generic
            }

        // Nostalgia (run 42): this failure path has no throwable, so
        // record the raw error code and its mapping before the finish
        // converts it into a user-facing message.
        com.swordfish.lemuroid.app.nostalgia.NostalgiaStorage.appendLog(
            appContext,
            "ERROR GLRetroView error code=$errorCode mapped=$gameLoaderError",
        )

        sideEffects.requestFailureFinish(getErrorMessage(gameLoaderError))
    }

    private fun getErrorMessage(gameError: GameLoaderError): String {
        val message =
            when (gameError) {
                is GameLoaderError.GLIncompatible -> {
                    appContext.getString(R.string.game_loader_error_gl_incompatible)
                }
                is GameLoaderError.Generic -> {
                    appContext.getString(R.string.game_loader_error_generic)
                }
                is GameLoaderError.LoadCore -> {
                    appContext.getString(com.swordfish.lemuroid.ext.R.string.game_loader_error_load_core)
                }
                is GameLoaderError.LoadGame -> {
                    appContext.getString(R.string.game_loader_error_load_game)
                }
                is GameLoaderError.Saves -> {
                    appContext.getString(R.string.game_loader_error_save)
                }
                is GameLoaderError.UnsupportedArchitecture -> {
                    appContext.getString(R.string.game_loader_error_unsupported_architecture)
                }
                is GameLoaderError.MissingBiosFiles -> {
                    appContext.getString(R.string.game_loader_error_missing_bios, gameError.missingFiles)
                }
            }

        return message
    }
}
