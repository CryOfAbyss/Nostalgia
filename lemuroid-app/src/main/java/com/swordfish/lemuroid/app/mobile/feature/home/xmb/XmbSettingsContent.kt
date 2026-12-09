package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import android.app.Activity
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsPreferenceHelper
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.lib.android.RetrogradeLocale
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.ExposedSetting
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

private val XmbWhite = Color.White
private val XmbDimmed = Color.White.copy(alpha = 0.50f)
private val XmbSubtitle = Color(0xFF8FB4E3)

/**
 * Stage 5b: PPSSPP-Classic-style drill-down settings inside the XMB
 * SETTINGS category. Left column = page list (always visible), right
 * column = the selected page's content, thin divider between them.
 * There is deliberately NO separate "Setelan Grafis" page: the single
 * Grafis page carries every graphics option (no duplicates).
 */
private enum class XmbSettingsPage(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    SEARCH(R.string.xmb_page_search, Icons.Outlined.Search),
    GRAPHICS(R.string.xmb_page_graphics, Icons.Outlined.Tune),
    SOUND(R.string.xmb_page_sound, Icons.Filled.PlayArrow),
    CONTROLS(R.string.xmb_page_controls, Icons.Outlined.VideogameAsset),
    SYSTEM(R.string.xmb_page_system, Icons.Filled.AppShortcut),
    LANGUAGE(R.string.xmb_page_language, Icons.Filled.Edit),
    ADVANCED(R.string.xmb_page_advanced, Icons.Outlined.Settings),
    BIOS(R.string.xmb_page_bios, Icons.Outlined.Memory),
    CORE(R.string.xmb_page_core, Icons.Outlined.Extension),
}

@Composable
fun XmbSettingsContent(
    onNavigateToRoute: (MainRoute) -> Unit,
    resumeTick: Int,
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    val coreConfig = remember(resumeTick) { resolveActivePsxCoreConfig(prefs) }
    val graphicsOptionLabels =
        remember(coreConfig) { resolveGraphicsOptionLabels(context, coreConfig) }

    var selectedPage by remember { mutableStateOf(XmbSettingsPage.GRAPHICS) }

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .width(196.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            XmbSettingsPage.values().forEach { page ->
                XmbPageRow(
                    page = page,
                    selected = page == selectedPage,
                    onClick = { selectedPage = page },
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(XmbWhite.copy(alpha = 0.18f)),
        )

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 20.dp),
        ) {
            AnimatedContent(
                targetState = selectedPage,
                transitionSpec = {
                    (fadeIn(tween(320)) + slideInHorizontally(tween(320)) { it / 8 }) togetherWith
                        fadeOut(tween(180))
                },
                label = "xmbSettingsPageContent",
            ) { page ->
                when (page) {
                    XmbSettingsPage.SEARCH ->
                        XmbSearchPageContent(
                            graphicsOptionLabels = graphicsOptionLabels,
                            onSelectPage = { selectedPage = it },
                        )
                    XmbSettingsPage.GRAPHICS ->
                        XmbGraphicsPageContent(
                            prefs = prefs,
                            coreConfig = coreConfig,
                        )
                    XmbSettingsPage.LANGUAGE -> XmbLanguagePageContent()
                    XmbSettingsPage.SOUND ->
                        XmbSettingsOpenPage(page) { onNavigateToRoute(MainRoute.SETTINGS) }
                    XmbSettingsPage.CONTROLS ->
                        XmbSettingsOpenPage(page) {
                            onNavigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES)
                        }
                    XmbSettingsPage.SYSTEM ->
                        XmbSettingsOpenPage(page) { onNavigateToRoute(MainRoute.SYSTEMS) }
                    XmbSettingsPage.ADVANCED ->
                        XmbSettingsOpenPage(page) {
                            onNavigateToRoute(MainRoute.SETTINGS_ADVANCED)
                        }
                    XmbSettingsPage.BIOS ->
                        XmbSettingsOpenPage(page) { onNavigateToRoute(MainRoute.SETTINGS_BIOS) }
                    XmbSettingsPage.CORE ->
                        XmbSettingsOpenPage(page) {
                            onNavigateToRoute(MainRoute.SETTINGS_CORES_SELECTION)
                        }
                }
            }
        }
    }
}

@Composable
private fun XmbPageRow(
    page: XmbSettingsPage,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val titleColor = if (selected) XmbWhite else XmbDimmed
    val titleStyle =
        if (selected) {
            MaterialTheme.typography.titleMedium.copy(
                shadow = Shadow(color = Color.White, offset = Offset.Zero, blurRadius = 5f),
            )
        } else {
            MaterialTheme.typography.titleMedium
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = page.icon,
            contentDescription = stringResource(id = page.labelRes),
            tint = if (selected) XmbWhite else XmbDimmed,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(id = page.labelRes),
            style = titleStyle,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Interim content for pages whose full screen still lives outside the
 * XMB: a single honest row that opens the existing destination.
 */
@Composable
private fun XmbSettingsOpenPage(
    page: XmbSettingsPage,
    onOpen: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = page.icon,
            contentDescription = stringResource(id = page.labelRes),
            tint = XmbWhite.copy(alpha = 0.85f),
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(id = page.labelRes),
                style = MaterialTheme.typography.titleMedium,
                color = XmbWhite.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(id = R.string.xmb_open_page_hint),
                style = MaterialTheme.typography.labelMedium,
                color = XmbDimmed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------
// Cari (search) page
// ---------------------------------------------------------------------

private data class XmbSearchEntry(
    val label: String,
    val page: XmbSettingsPage,
    val isGraphicsOption: Boolean,
)

@Composable
private fun XmbSearchPageContent(
    graphicsOptionLabels: List<String>,
    onSelectPage: (XmbSettingsPage) -> Unit,
) {
    var query by remember { mutableStateOf("") }

    val pageEntries =
        XmbSettingsPage.values()
            .filter { it != XmbSettingsPage.SEARCH }
            .map { page ->
                XmbSearchEntry(
                    label = stringResource(id = page.labelRes),
                    page = page,
                    isGraphicsOption = false,
                )
            }
    val entries =
        remember(pageEntries, graphicsOptionLabels) {
            pageEntries +
                graphicsOptionLabels.map {
                    XmbSearchEntry(it, XmbSettingsPage.GRAPHICS, isGraphicsOption = true)
                }
        }

    val results =
        remember(query, entries) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                entries
            } else {
                entries
                    .filter { it.label.contains(trimmed, ignoreCase = true) }
                    .sortedBy { if (it.label.startsWith(trimmed, ignoreCase = true)) 0 else 1 }
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = XmbWhite),
            placeholder = {
                Text(
                    text = stringResource(id = R.string.xmb_search_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = XmbDimmed,
                )
            },
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedTextColor = XmbWhite,
                    unfocusedTextColor = XmbWhite,
                    cursorColor = XmbWhite,
                    focusedIndicatorColor = XmbSubtitle,
                    unfocusedIndicatorColor = XmbWhite.copy(alpha = 0.30f),
                ),
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (results.isEmpty()) {
            Text(
                text = stringResource(id = R.string.xmb_search_no_results),
                style = MaterialTheme.typography.bodyMedium,
                color = XmbDimmed,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
            ) {
                results.forEach { entry ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPage(entry.page) }
                                .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = XmbWhite.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.isGraphicsOption) {
                                Text(
                                    text = stringResource(id = R.string.xmb_page_graphics),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = XmbDimmed,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// Grafis page: real core variables for the active PSX core
// ---------------------------------------------------------------------

/**
 * Value lists for the PSX core variables, taken from the cores' own
 * option definitions (SwanStation core options header; PCSX-ReARMed
 * values verified in the bundled core binary). The Grafis page is
 * driven by the active core config's exposed settings list and only
 * renders variables present here, so nothing is ever faked: when
 * PCSX-ReARMed is the active core, the SwanStation options disappear
 * and only the PCSX-ReARMed ones are shown.
 */
private class XmbCoreVariableSpec(
    val values: List<String>,
    val labels: List<String>,
    val fallbackDefault: String,
) {
    val isBooleanSet: Boolean
        get() = values.toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET

    val isTrueFalseSet: Boolean
        get() = values == listOf("true", "false")
}

private fun trueFalseSpec(fallbackDefault: String) =
    XmbCoreVariableSpec(
        values = listOf("true", "false"),
        labels = listOf("true", "false"),
        fallbackDefault = fallbackDefault,
    )

private val XMB_CORE_VARIABLE_SPECS: Map<String, XmbCoreVariableSpec> =
    mapOf(
        "swanstation_GPU_Renderer" to
            XmbCoreVariableSpec(
                values = listOf("OpenGL", "Vulkan", "Auto", "Software"),
                labels = listOf("OpenGL", "Vulkan", "Auto", "Software"),
                fallbackDefault = "Auto",
            ),
        "swanstation_GPU_ResolutionScale" to
            XmbCoreVariableSpec(
                values = (1..16).map { it.toString() },
                labels = (1..16).map { "${it}x" },
                fallbackDefault = "1",
            ),
        "swanstation_GPU_TextureFilter" to
            XmbCoreVariableSpec(
                values =
                    listOf(
                        "Nearest",
                        "Bilinear",
                        "BilinearBinAlpha",
                        "JINC2",
                        "JINC2BinAlpha",
                        "xBR",
                        "xBRBinAlpha",
                    ),
                labels =
                    listOf(
                        "Nearest",
                        "Bilinear",
                        "BilinearBinAlpha",
                        "JINC2",
                        "JINC2BinAlpha",
                        "xBR",
                        "xBRBinAlpha",
                    ),
                fallbackDefault = "Nearest",
            ),
        "swanstation_GPU_PGXPEnable" to trueFalseSpec("false"),
        "swanstation_TextureReplacements_EnableVRAMWriteReplacements" to trueFalseSpec("false"),
        "swanstation_TextureReplacements_PreloadTextures" to trueFalseSpec("false"),
        "pcsx_rearmed_frameskip" to
            XmbCoreVariableSpec(
                values = listOf("disabled", "auto", "auto_threshold", "fixed_interval"),
                labels = listOf("Disabled", "Auto", "Auto (Threshold)", "Fixed Interval"),
                fallbackDefault = "disabled",
            ),
        "pcsx_rearmed_drc" to
            XmbCoreVariableSpec(
                values = listOf("enabled", "disabled"),
                labels = listOf("Enabled", "Disabled"),
                fallbackDefault = "enabled",
            ),
    )

private val XMB_GRAPHICS_LABEL_RES: Map<String, Int> =
    mapOf(
        "swanstation_GPU_Renderer" to R.string.xmb_graphics_renderer,
        "swanstation_GPU_ResolutionScale" to R.string.xmb_graphics_resolution_scale,
        "swanstation_GPU_TextureFilter" to R.string.xmb_graphics_texture_filter,
        "swanstation_GPU_PGXPEnable" to R.string.xmb_graphics_pgxp,
        "swanstation_TextureReplacements_EnableVRAMWriteReplacements" to
            R.string.xmb_graphics_hd_textures,
        "swanstation_TextureReplacements_PreloadTextures" to
            R.string.xmb_graphics_preload_hd_textures,
    )

private val XMB_GRAPHICS_ORDER =
    listOf(
        "swanstation_GPU_Renderer",
        "swanstation_GPU_ResolutionScale",
        "swanstation_GPU_TextureFilter",
        "swanstation_GPU_PGXPEnable",
        "swanstation_TextureReplacements_EnableVRAMWriteReplacements",
        "swanstation_TextureReplacements_PreloadTextures",
        "pcsx_rearmed_frameskip",
        "pcsx_rearmed_drc",
    )

/**
 * Mirrors [CoresSelection]: the selected core name is stored under
 * [CoresSelection.computeSystemPreferenceKey]; when unset, SwanStation
 * is the default on 64-bit devices and PCSX-ReARMed on 32-bit-only
 * hardware (the Stage 4a rule). Read-only: the launch path keeps using
 * CoresSelection itself, this only decides what the page displays.
 */
private fun resolveActivePsxCoreConfig(prefs: SharedPreferences): SystemCoreConfig {
    val psxSystem = GameSystem.all().first { it.id == SystemID.PSX }
    val storedName =
        runCatching {
            prefs.getString(CoresSelection.computeSystemPreferenceKey(SystemID.PSX), null)
        }.getOrNull()
    val defaultName =
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty()) {
            CoreID.PCSX_REARMED.coreName
        } else {
            CoreID.SWANSTATION.coreName
        }
    val coreName = storedName ?: defaultName
    return psxSystem.systemCoreConfigs.firstOrNull { it.coreID.coreName == coreName }
        ?: psxSystem.systemCoreConfigs.first()
}

private fun resolveGraphicsOptionLabels(
    context: android.content.Context,
    coreConfig: SystemCoreConfig,
): List<String> {
    val settings = coreConfig.exposedSettings + coreConfig.exposedAdvancedSettings
    return settings.mapNotNull { setting ->
        if (setting.key !in XMB_CORE_VARIABLE_SPECS) {
            null
        } else {
            XMB_GRAPHICS_LABEL_RES[setting.key]?.let { context.getString(it) }
                ?: context.getString(setting.titleId)
        }
    }
}

/** Stored custom value for a core variable, in CoreVariablesManager's terms. */
private fun readStoredCoreVariable(
    prefs: SharedPreferences,
    prefKey: String,
): String? =
    when (val stored = prefs.all[prefKey]) {
        is String -> stored
        is Boolean -> if (stored) "enabled" else "disabled"
        else -> null
    }

/** Config default (defaultSettings) wins over the core's own fallback. */
private fun resolveDefaultValue(
    coreConfig: SystemCoreConfig,
    spec: XmbCoreVariableSpec,
    key: String,
): String =
    coreConfig.defaultSettings.firstOrNull { it.key == key }?.value ?: spec.fallbackDefault

@Composable
private fun XmbGraphicsPageContent(
    prefs: SharedPreferences,
    coreConfig: SystemCoreConfig,
) {
    val context = LocalContext.current
    val settings =
        remember(coreConfig) {
            (coreConfig.exposedSettings + coreConfig.exposedAdvancedSettings)
                .filter { it.key in XMB_CORE_VARIABLE_SPECS }
                .sortedBy { setting ->
                    XMB_GRAPHICS_ORDER.indexOf(setting.key).let {
                        if (it < 0) Int.MAX_VALUE else it
                    }
                }
        }

    var pickerKey by remember { mutableStateOf<String?>(null) }
    val pickerSetting = settings.firstOrNull { it.key == pickerKey }
    val pickerSpec = pickerSetting?.let { XMB_CORE_VARIABLE_SPECS[it.key] }

    if (pickerSetting != null && pickerSpec != null) {
        XmbCoreVariablePicker(
            title = graphicsOptionTitle(context, pickerSetting),
            prefKey =
                CoreVariablesManager.computeSharedPreferenceKey(
                    pickerSetting.key,
                    SystemID.PSX.dbname,
                ),
            spec = pickerSpec,
            defaultValue = resolveDefaultValue(coreConfig, pickerSpec, pickerSetting.key),
            onBack = { pickerKey = null },
        )
        return
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text =
                stringResource(
                    id = R.string.xmb_graphics_active_core,
                    coreConfig.coreID.coreDisplayName,
                ),
            style = MaterialTheme.typography.labelMedium,
            color = XmbSubtitle,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(id = R.string.xmb_graphics_group_rendering),
            style = MaterialTheme.typography.titleSmall,
            color = XmbWhite.copy(alpha = 0.75f),
        )
        Spacer(modifier = Modifier.height(4.dp))
        settings.forEach { setting ->
            val spec = XMB_CORE_VARIABLE_SPECS.getValue(setting.key)
            val prefKey =
                CoreVariablesManager.computeSharedPreferenceKey(setting.key, SystemID.PSX.dbname)
            val defaultValue = resolveDefaultValue(coreConfig, spec, setting.key)
            val title = graphicsOptionTitle(context, setting)
            key(setting.key) {
                when {
                    spec.isBooleanSet ->
                        XmbCoreBooleanSwitchRow(
                            title = title,
                            prefKey = prefKey,
                            defaultValue = defaultValue,
                        )
                    spec.isTrueFalseSet ->
                        XmbCoreStringSwitchRow(
                            title = title,
                            prefs = prefs,
                            prefKey = prefKey,
                            defaultValue = defaultValue,
                        )
                    else ->
                        XmbCoreValueRow(
                            title = title,
                            prefKey = prefKey,
                            spec = spec,
                            defaultValue = defaultValue,
                            onClick = { pickerKey = setting.key },
                        )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // One-tap return to core defaults: clears every stored PSX core
        // variable (cv_psx_*), so a bad stored combination (e.g. an old
        // Vulkan + 4x preset) can always be undone from this page.
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        val prefix =
                            CoreVariablesManager.computeSharedPreferenceKey(
                                "",
                                SystemID.PSX.dbname,
                            )
                        val editor = prefs.edit()
                        prefs.all.keys
                            .filter { it.startsWith(prefix) }
                            .forEach { editor.remove(it) }
                        editor.apply()
                        (context as? Activity)?.recreate()
                    }
                    .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(id = R.string.xmb_graphics_reset),
                style = MaterialTheme.typography.bodyLarge,
                color = XmbWhite,
            )
        }
    }
}

private fun graphicsOptionTitle(
    context: android.content.Context,
    setting: ExposedSetting,
): String =
    XMB_GRAPHICS_LABEL_RES[setting.key]?.let { context.getString(it) }
        ?: context.getString(setting.titleId)

@Composable
private fun XmbSwitchRowLayout(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = XmbWhite.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Options whose value set is {enabled, disabled}: stored as a Boolean
 * under the core-variable preference key, exactly like the stock
 * game-menu core options screen (booleanPreferenceState), which
 * CoreVariablesManager translates back to enabled/disabled at launch.
 */
@Composable
private fun XmbCoreBooleanSwitchRow(
    title: String,
    prefKey: String,
    defaultValue: String,
) {
    val state = booleanPreferenceState(prefKey, defaultValue == "enabled")
    XmbSwitchRowLayout(
        title = title,
        checked = state.value,
        onCheckedChange = { state.value = it },
    )
}

/**
 * Options whose value set is {true, false} (all SwanStation toggles):
 * the stock UI stores these as the literal strings "true"/"false"
 * (a Boolean would be translated to enabled/disabled by
 * CoreVariablesManager, which SwanStation does not accept), so the
 * switch writes strings through the same preference key.
 */
@Composable
private fun XmbCoreStringSwitchRow(
    title: String,
    prefs: SharedPreferences,
    prefKey: String,
    defaultValue: String,
) {
    var current by
        remember(prefKey) {
            mutableStateOf(readStoredCoreVariable(prefs, prefKey) ?: defaultValue)
        }
    XmbSwitchRowLayout(
        title = title,
        checked = current == "true",
        onCheckedChange = { checked ->
            val newValue = if (checked) "true" else "false"
            current = newValue
            prefs.edit().putString(prefKey, newValue).apply()
        },
    )
}

@Composable
private fun XmbCoreValueRow(
    title: String,
    prefKey: String,
    spec: XmbCoreVariableSpec,
    defaultValue: String,
    onClick: () -> Unit,
) {
    val state = indexPreferenceState(prefKey, defaultValue, spec.values)
    val currentIndex = state.value.coerceIn(0, spec.values.lastIndex)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = XmbWhite.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = spec.labels[currentIndex],
            style = MaterialTheme.typography.titleMedium,
            color = XmbDimmed,
            maxLines = 1,
        )
    }
}

@Composable
private fun XmbCoreVariablePicker(
    title: String,
    prefKey: String,
    spec: XmbCoreVariableSpec,
    defaultValue: String,
    onBack: () -> Unit,
) {
    val state = indexPreferenceState(prefKey, defaultValue, spec.values)
    val currentIndex = state.value.coerceIn(0, spec.values.lastIndex)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        XmbBackRow(onBack = onBack)
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = XmbWhite.copy(alpha = 0.75f),
            modifier = Modifier.padding(vertical = 6.dp),
        )
        spec.values.indices.forEach { index ->
            val isCurrent = index == currentIndex
            val labelStyle =
                if (isCurrent) {
                    MaterialTheme.typography.titleMedium.copy(
                        shadow =
                            Shadow(color = Color.White, offset = Offset.Zero, blurRadius = 5f),
                    )
                } else {
                    MaterialTheme.typography.titleMedium
                }
            Text(
                text = spec.labels[index],
                style = labelStyle,
                color = if (isCurrent) XmbWhite else XmbDimmed,
                maxLines = 1,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            state.value = index
                            onBack()
                        }
                        .padding(vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun XmbBackRow(onBack: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onBack() }
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(id = R.string.xmb_back),
            tint = XmbWhite.copy(alpha = 0.85f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(id = R.string.xmb_back),
            style = MaterialTheme.typography.titleMedium,
            color = XmbWhite.copy(alpha = 0.92f),
        )
    }
}

// ---------------------------------------------------------------------
// Bahasa (language) page
// ---------------------------------------------------------------------

@Composable
private fun XmbLanguagePageContent() {
    val context = LocalContext.current
    var current by remember { mutableStateOf(RetrogradeLocale.readLanguage(context)) }
    val options =
        listOf(
            RetrogradeLocale.LANGUAGE_SYSTEM to stringResource(id = R.string.xmb_language_system),
            RetrogradeLocale.LANGUAGE_INDONESIAN to
                stringResource(id = R.string.xmb_language_indonesian),
            RetrogradeLocale.LANGUAGE_ENGLISH to stringResource(id = R.string.xmb_language_english),
        )
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        options.forEach { (code, label) ->
            val isSelected = current == code
            val labelStyle =
                if (isSelected) {
                    MaterialTheme.typography.titleMedium.copy(
                        shadow =
                            Shadow(color = Color.White, offset = Offset.Zero, blurRadius = 5f),
                    )
                } else {
                    MaterialTheme.typography.titleMedium
                }
            Text(
                text = label,
                style = labelStyle,
                color = if (isSelected) XmbWhite else XmbDimmed,
                maxLines = 1,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (current != code) {
                                RetrogradeLocale.writeLanguage(context, code)
                                current = code
                                (context as? Activity)?.recreate()
                            }
                        }
                        .padding(vertical = 10.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------
// Tentang (About) content: Versi / Kredit / Lisensi, each its own view
// ---------------------------------------------------------------------

private enum class XmbAboutSection {
    MENU,
    CREDITS,
    LICENSE,
}

@Composable
fun XmbAboutContent() {
    var section by remember { mutableStateOf(XmbAboutSection.MENU) }
    when (section) {
        XmbAboutSection.MENU -> XmbAboutMenu(onSelect = { section = it })
        XmbAboutSection.CREDITS ->
            XmbAboutTextPage(
                title = stringResource(id = R.string.xmb_about_credits),
                blocks =
                    listOf(
                        stringResource(id = R.string.xmb_credits_line_app) to null,
                        stringResource(id = R.string.xmb_credits_line_frontend) to null,
                        stringResource(id = R.string.xmb_credits_line_cores) to null,
                        stringResource(id = R.string.xmb_credits_line_license) to null,
                    ),
                onBack = { section = XmbAboutSection.MENU },
            )
        XmbAboutSection.LICENSE ->
            XmbAboutTextPage(
                title = stringResource(id = R.string.xmb_about_license),
                blocks =
                    listOf(
                        stringResource(id = R.string.xmb_license_app_title) to
                            stringResource(id = R.string.xmb_license_app_summary),
                        stringResource(id = R.string.xmb_license_swanstation_title) to
                            stringResource(id = R.string.xmb_license_swanstation_summary),
                        stringResource(id = R.string.xmb_license_pcsx_title) to
                            stringResource(id = R.string.xmb_license_pcsx_summary),
                        stringResource(id = R.string.xmb_license_full_text_note) to null,
                    ),
                onBack = { section = XmbAboutSection.MENU },
            )
    }
}

@Composable
private fun XmbAboutMenu(onSelect: (XmbAboutSection) -> Unit) {
    val context = LocalContext.current
    val versionName =
        remember {
            runCatching {
                context.packageManager
                    .getPackageInfo(context.packageName, 0)
                    .versionName
            }.getOrNull() ?: ""
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        XmbAboutRow(
            icon = Icons.Outlined.Info,
            title = stringResource(id = R.string.xmb_about_version),
            subtitle = versionName,
            onClick = null,
        )
        XmbAboutRow(
            icon = Icons.Outlined.People,
            title = stringResource(id = R.string.xmb_about_credits),
            subtitle = null,
            onClick = { onSelect(XmbAboutSection.CREDITS) },
        )
        XmbAboutRow(
            icon = Icons.Outlined.Description,
            title = stringResource(id = R.string.xmb_about_license),
            subtitle = null,
            onClick = { onSelect(XmbAboutSection.LICENSE) },
        )
    }
}

@Composable
private fun XmbAboutRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
) {
    val rowModifier =
        if (onClick != null) {
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = XmbWhite.copy(alpha = 0.85f),
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = XmbWhite.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = XmbDimmed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Plain-text content page used by Kredit and Lisensi. Each block is a
 * bright heading line with an optional dimmed body line under it, all
 * directly on the Waves background (no panels).
 */
@Composable
private fun XmbAboutTextPage(
    title: String,
    blocks: List<Pair<String, String?>>,
    onBack: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        XmbBackRow(onBack = onBack)
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = XmbWhite.copy(alpha = 0.75f),
            modifier = Modifier.padding(vertical = 6.dp),
        )
        blocks.forEach { (heading, body) ->
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                color = XmbWhite.copy(alpha = 0.92f),
                modifier = Modifier.padding(top = 8.dp),
            )
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = XmbDimmed,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
