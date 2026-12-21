package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.nostalgia.NostalgiaStorage
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsPreferenceHelper
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.lib.android.RetrogradeLocale
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.ExposedSetting
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.cache.CacheCleaner
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    val icon: ImageVector? = null,
    // Nostalgia (run 44): the Support page's row icon is the Sociabuzz
    // "S" mark, a white raster crop of the official wordmark — it has
    // no Material vector equivalent, so it ships as a drawable instead.
    @DrawableRes val iconRes: Int = 0,
) {
    SEARCH(R.string.xmb_page_search, Icons.Outlined.Search),
    SUPPORT(R.string.xmb_support_title, iconRes = R.drawable.nostalgia_sociabuzz_mark),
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
    onOpenTouchEditor: () -> Unit,
    resumeTick: Int,
    background: XmbBackgroundState,
    onBackgroundModeChange: (String) -> Unit,
    onBackgroundDisplayChange: (String) -> Unit,
    onPickBackgroundImage: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    // Held as state (not just remember) so the Core page can switch the
    // active core in place and the Grafis page re-renders against the new
    // core immediately; resumeTick still re-reads the stored selection
    // whenever the XMB resumes (e.g. after the touch editor closes).
    var coreConfig by remember { mutableStateOf(resolveActivePsxCoreConfig(prefs)) }
    LaunchedEffect(resumeTick) { coreConfig = resolveActivePsxCoreConfig(prefs) }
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
                    // No size transform: the default one animates the
                    // container's layout size, costing a layout pass on
                    // every frame. The fade/slide below runs entirely
                    // in the graphics layer.
                    ((fadeIn(tween(320)) + slideInHorizontally(tween(320)) { it / 8 }) togetherWith
                        fadeOut(tween(180))) using null
                },
                label = "xmbSettingsPageContent",
            ) { page ->
                when (page) {
                    XmbSettingsPage.SEARCH ->
                        XmbSearchPageContent(
                            graphicsOptionLabels = graphicsOptionLabels,
                            onSelectPage = { selectedPage = it },
                        )
                    XmbSettingsPage.SUPPORT ->
                        XmbSupportPageContent()
                    XmbSettingsPage.GRAPHICS ->
                        XmbGraphicsPageContent(
                            prefs = prefs,
                            coreConfig = coreConfig,
                            background = background,
                            onBackgroundModeChange = onBackgroundModeChange,
                            onBackgroundDisplayChange = onBackgroundDisplayChange,
                            onPickBackgroundImage = onPickBackgroundImage,
                        )
                    XmbSettingsPage.LANGUAGE -> XmbLanguagePageContent()
                    XmbSettingsPage.SOUND ->
                        XmbSoundPageContent(page)
                    XmbSettingsPage.CONTROLS ->
                        XmbControlsPageContent(
                            page = page,
                            onOpenTouchEditor = onOpenTouchEditor,
                            onOpenFullPage = {
                                onNavigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES)
                            },
                        )
                    XmbSettingsPage.SYSTEM ->
                        XmbSystemPageContent()
                    XmbSettingsPage.ADVANCED ->
                        XmbAdvancedPageContent()
                    XmbSettingsPage.BIOS ->
                        XmbBiosPageContent()
                    XmbSettingsPage.CORE ->
                        XmbCorePageContent(
                            prefs = prefs,
                            activeCoreConfig = coreConfig,
                            onCoreSelected = { coreConfig = it },
                        )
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
        XmbPageIcon(
            page = page,
            contentDescription = stringResource(id = page.labelRes),
            tint = if (selected) XmbWhite else XmbDimmed,
            iconSize = 22.dp,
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
 * Icon for a settings page row. Every page uses a Material vector
 * except Support (run 44), whose icon is the Sociabuzz "S" mark — a
 * white raster crop (47x60) with no vector equivalent. The mark is
 * tinted exactly like the vector icons and keeps its own aspect ratio
 * instead of being stretched into the square icon box.
 */
@Composable
private fun XmbPageIcon(
    page: XmbSettingsPage,
    contentDescription: String,
    tint: Color,
    iconSize: Dp,
) {
    if (page.iconRes != 0) {
        Icon(
            painter = painterResource(id = page.iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier =
                Modifier
                    .height(iconSize)
                    .aspectRatio(47f / 60f),
        )
    } else {
        Icon(
            imageVector = page.icon!!,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Row that opens a screen outside the settings drill-down. Since run
 * 36 only the Kontrol page still uses it (the touch editor overlay and
 * the physical-gamepad settings); every other page absorbed the unique
 * items of its stock screen and dropped this row — the stock screens
 * duplicated the XMB pages (user rule: no duplicates, one tidy path).
 */
@Composable
private fun XmbOpenPageRow(
    page: XmbSettingsPage,
    onOpen: () -> Unit,
    // Nostalgia (run 29): a page may override the row's title/hint when
    // the destination is narrower than the page itself (the Kontrol
    // page's row leads to the physical-gamepad settings only).
    titleRes: Int = page.labelRes,
    hintRes: Int = R.string.xmb_open_page_hint,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        XmbPageIcon(
            page = page,
            contentDescription = stringResource(id = titleRes),
            tint = XmbWhite.copy(alpha = 0.85f),
            iconSize = 24.dp,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(id = titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = XmbWhite.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(id = hintRes),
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
// Support page (run 44): mirrors PPSSPP Classic's Support page — the
// Sociabuzz wordmark, one body line, and one tappable link row that
// opens the team's Sociabuzz page in the browser. The page lives
// entirely inside the drill-down; the link row is the only element
// that fires an external intent.
// ---------------------------------------------------------------------

@Composable
private fun XmbSupportPageContent() {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        Image(
            painter = painterResource(id = R.drawable.nostalgia_sociabuzz_logo),
            contentDescription = stringResource(id = R.string.xmb_support_title),
            modifier = Modifier.size(width = 220.dp, height = 44.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(id = R.string.xmb_support_body),
            style = MaterialTheme.typography.bodyLarge,
            color = XmbWhite.copy(alpha = 0.92f),
        )
        Spacer(modifier = Modifier.height(6.dp))
        XmbSupportLinkRow(
            onClick = {
                // runCatching: a device with no browser must not be
                // able to crash the settings screen from here.
                runCatching {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://sociabuzz.com/cryofabyss_team"),
                        ),
                    )
                }
            },
        )
    }
}

/**
 * The Sociabuzz link row: plain text with the house press effect —
 * while pressed the label turns pure white with a tight glyph glow
 * and sinks slightly, returning on release (no ripple, no background).
 */
@Composable
private fun XmbSupportLinkRow(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "sociabuzz.com/cryofabyss_team",
            style =
                MaterialTheme.typography.titleMedium.copy(
                    shadow =
                        if (pressed) {
                            Shadow(color = Color.White, offset = Offset.Zero, blurRadius = 5f)
                        } else {
                            null
                        },
                ),
            color = if (pressed) XmbWhite else XmbSubtitle,
            maxLines = 1,
            modifier =
                Modifier.graphicsLayer {
                    translationY = if (pressed) 1.5.dp.toPx() else 0f
                },
        )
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
        // Nostalgia (run 49): no "Vulkan" here. The frontend
        // (LibretroDroid) is OpenGL ES only and has no Vulkan
        // HW-render path, so offering it was a dead option that
        // only ever produced a black screen. A stored "Vulkan"
        // value is migrated to "OpenGL" (see XmbGraphicsPageContent
        // and CoreVariablesManager).
        "swanstation_GPU_Renderer" to
            XmbCoreVariableSpec(
                values = listOf("OpenGL", "Auto", "Software"),
                labels = listOf("OpenGL", "Auto", "Software"),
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
internal fun resolveActivePsxCoreConfig(prefs: SharedPreferences): SystemCoreConfig {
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
    background: XmbBackgroundState,
    onBackgroundModeChange: (String) -> Unit,
    onBackgroundDisplayChange: (String) -> Unit,
    onPickBackgroundImage: () -> Unit,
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

    // Nostalgia (run 49): migrate a stored "Vulkan" renderer value
    // (dead option, removed from the picker) to "OpenGL" so the page
    // displays truthfully and launch variables never request Vulkan.
    // CoreVariablesManager applies the same migration on the launch
    // path for users who never open this page.
    LaunchedEffect(Unit) {
        val rendererKey =
            CoreVariablesManager.computeSharedPreferenceKey(
                "swanstation_GPU_Renderer",
                SystemID.PSX.dbname,
            )
        if (prefs.getString(rendererKey, null) == "Vulkan") {
            prefs.edit().putString(rendererKey, "OpenGL").apply()
        }
    }

    var pickerKey by remember { mutableStateOf<String?>(null) }
    val pickerSetting = settings.firstOrNull { it.key == pickerKey }
    val pickerSpec = pickerSetting?.let { XMB_CORE_VARIABLE_SPECS[it.key] }
    // Run 39: which custom-background sub-picker is open ("mode" /
    // "display"), if any. Declared with the other page state, before
    // the sub-screen early returns below.
    var backgroundPicker by remember { mutableStateOf<String?>(null) }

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

    // Run 39: the custom-background sub-pickers. The background values
    // live in nostalgia_prefs (not the harmony preferences the core
    // variables use), so these pickers are value/callback driven; the
    // visuals are the same as the core-variable picker above.
    when (backgroundPicker) {
        "mode" ->
            XmbValuePicker(
                title = stringResource(id = R.string.xmb_graphics_background),
                values =
                    listOf(
                        XmbBackgroundStore.MODE_DEFAULT,
                        XmbBackgroundStore.MODE_CUSTOM,
                    ),
                labels =
                    listOf(
                        stringResource(id = R.string.xmb_graphics_background_default),
                        stringResource(id = R.string.xmb_graphics_background_custom),
                    ),
                currentValue = background.mode,
                onSelect = onBackgroundModeChange,
                onBack = { backgroundPicker = null },
            )
        "display" ->
            XmbValuePicker(
                title = stringResource(id = R.string.xmb_graphics_background_display_mode),
                values =
                    listOf(
                        XmbBackgroundStore.DISPLAY_FILL,
                        XmbBackgroundStore.DISPLAY_FIT,
                        XmbBackgroundStore.DISPLAY_STRETCH,
                    ),
                labels =
                    listOf(
                        stringResource(id = R.string.xmb_graphics_background_fill),
                        stringResource(id = R.string.xmb_graphics_background_fit),
                        stringResource(id = R.string.xmb_graphics_background_stretch),
                    ),
                currentValue = background.display,
                onSelect = onBackgroundDisplayChange,
                onBack = { backgroundPicker = null },
            )
    }
    if (backgroundPicker != null) {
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
            // Run 40: SwanStation reads HD texture packs from the
            // app-private system directory; this hint points at the
            // user folder NostalgiaStorage.syncTextureFiles mirrors
            // from at startup. Placed under the Preload row, the last
            // of the two HD-texture toggles.
            if (setting.key == "swanstation_TextureReplacements_PreloadTextures" &&
                coreConfig.coreID == CoreID.SWANSTATION
            ) {
                Text(
                    text = stringResource(id = R.string.xmb_graphics_textures_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = XmbDimmed,
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        XmbGroupHeader(R.string.xmb_graphics_group_display)
        Spacer(modifier = Modifier.height(4.dp))
        // Show FPS: the single home of this switch (PPSSPP Graphic Setup
        // layout). It drives the in-game overlay in MobileGameScreen,
        // which counts GLRetroView FrameRendered events; the watermark
        // is drawn together with the counter there.
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_graphics_show_fps),
            prefKey = stringResource(id = R.string.pref_key_show_fps),
            default = false,
        )
        // Run 39: custom XMB background (image or animated GIF from the
        // gallery), the Dolphin fork's background feature mirrored.
        // Backed by XmbBackgroundStore / nostalgia_prefs; the XMB root
        // re-renders its backdrop from the same state the moment any of
        // these controls changes it.
        XmbValueRow(
            title = stringResource(id = R.string.xmb_graphics_background),
            valueLabel =
                stringResource(
                    id =
                        if (background.isCustom) {
                            R.string.xmb_graphics_background_custom
                        } else {
                            R.string.xmb_graphics_background_default
                        },
                ),
            onClick = { backgroundPicker = "mode" },
        )
        if (background.isCustom) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPickBackgroundImage() }
                        .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(id = R.string.xmb_graphics_background_choose),
                    style = MaterialTheme.typography.bodyLarge,
                    color = XmbWhite,
                )
            }
            XmbValueRow(
                title = stringResource(id = R.string.xmb_graphics_background_display_mode),
                valueLabel =
                    stringResource(
                        id =
                            when (background.display) {
                                XmbBackgroundStore.DISPLAY_FIT ->
                                    R.string.xmb_graphics_background_fit
                                XmbBackgroundStore.DISPLAY_STRETCH ->
                                    R.string.xmb_graphics_background_stretch
                                else -> R.string.xmb_graphics_background_fill
                            },
                    ),
                onClick = { backgroundPicker = "display" },
            )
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
    enabled: Boolean = true,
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
            color = if (enabled) XmbWhite.copy(alpha = 0.92f) else XmbDimmed,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * Switch bound to a plain boolean app preference through the same
 * state helper (and the same harmony SharedPreferences) the stock
 * settings screens use, so both UIs always agree on the value.
 */
@Composable
private fun XmbPrefSwitchRow(
    title: String,
    prefKey: String,
    default: Boolean,
    enabled: Boolean = true,
) {
    val state = booleanPreferenceState(prefKey, default)
    XmbSwitchRowLayout(
        title = title,
        checked = state.value,
        onCheckedChange = { state.value = it },
        enabled = enabled,
    )
}

/** A string-valued app preference rendered as a value row + picker. */
private class XmbStringPref(
    val id: String,
    @StringRes val titleRes: Int,
    val prefKey: String,
    val defaultValue: String,
    val values: List<String>,
    val labels: List<String>,
)

/** Value-row rendering of a string preference (see [XmbStringPref]). */
@Composable
private fun XmbStringPrefRow(
    pref: XmbStringPref,
    onClick: () -> Unit,
) {
    XmbCoreValueRow(
        title = stringResource(id = pref.titleRes),
        prefKey = pref.prefKey,
        spec = XmbCoreVariableSpec(pref.values, pref.labels, pref.defaultValue),
        defaultValue = pref.defaultValue,
        onClick = onClick,
    )
}

/**
 * Picker for a string preference: the shared picker component of the
 * Grafis page, writing through indexPreferenceState exactly like the
 * stock settings lists do.
 */
@Composable
private fun XmbStringPrefPicker(
    pref: XmbStringPref,
    onBack: () -> Unit,
) {
    XmbCoreVariablePicker(
        title = stringResource(id = pref.titleRes),
        prefKey = pref.prefKey,
        spec = XmbCoreVariableSpec(pref.values, pref.labels, pref.defaultValue),
        defaultValue = pref.defaultValue,
        onBack = onBack,
    )
}

/** Group header used by the filled settings pages. */
@Composable
private fun XmbGroupHeader(@StringRes titleRes: Int) {
    Text(
        text = stringResource(id = titleRes),
        style = MaterialTheme.typography.titleSmall,
        color = XmbWhite.copy(alpha = 0.75f),
    )
}

/** Non-interactive row: bright label on the left, dimmed value on the right. */
@Composable
private fun XmbInfoRow(
    title: String,
    value: String,
    subtitle: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = XmbDimmed,
            maxLines = 1,
        )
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

/**
 * Value row with the exact visuals of [XmbCoreValueRow], but driven by
 * an explicit value label instead of indexPreferenceState — for values
 * that live outside the harmony preferences (run 39's background
 * settings in nostalgia_prefs).
 */
@Composable
private fun XmbValueRow(
    title: String,
    valueLabel: String,
    onClick: () -> Unit,
) {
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
            text = valueLabel,
            style = MaterialTheme.typography.titleMedium,
            color = XmbDimmed,
            maxLines = 1,
        )
    }
}

/**
 * Picker sub-screen with the exact visuals of [XmbCoreVariablePicker]
 * (back row, group title, current value glowing), but value/callback
 * driven — see [XmbValueRow].
 */
@Composable
private fun XmbValuePicker(
    title: String,
    values: List<String>,
    labels: List<String>,
    currentValue: String,
    onSelect: (String) -> Unit,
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
        values.indices.forEach { index ->
            val isCurrent = values[index] == currentValue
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
                text = labels[index],
                style = labelStyle,
                color = if (isCurrent) XmbWhite else XmbDimmed,
                maxLines = 1,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelect(values[index])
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
// Suara / Kontrol / Sistem / Lanjutan / BIOS / Core pages (run 20).
// Every control below reads and writes the same preference keys, with
// the same defaults, as the stock settings screens (via the same
// preference state helpers over the same harmony SharedPreferences),
// so the XMB and the stock UI can never disagree. Since run 36 no page
// links out to the stock screen it mirrors anymore: the unique stock
// items were absorbed into these pages and the rest was duplication.
// (The Kontrol page's physical-gamepad row stays — it is not a mirror
// of that page, and the user ordered it kept.)
// ---------------------------------------------------------------------

@Composable
private fun XmbSoundPageContent(
    page: XmbSettingsPage,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        // The app's only real audio preference; the stock UI binds it in
        // AdvancedSettingsScreen with default false.
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_sound_low_latency),
            prefKey = stringResource(id = R.string.pref_key_low_latency_audio),
            default = false,
        )
        // Nostalgia (run 35): no "open full page" row here. It led to the
        // stock Settings hub, which duplicates every XMB settings page —
        // the user rejected both the old "Suara" label and the run-34
        // "Pengaturan Lengkap" relabel. The switch above is the complete
        // sound page (user rule: no duplicates, one tidy path).
    }
}

@Composable
private fun XmbControlsPageContent(
    page: XmbSettingsPage,
    onOpenTouchEditor: () -> Unit,
    onOpenFullPage: () -> Unit,
) {
    val hapticPref =
        XmbStringPref(
            id = "haptic_feedback",
            titleRes = R.string.xmb_controls_haptic_feedback,
            prefKey = stringResource(id = R.string.pref_key_haptic_feedback_mode),
            defaultValue = "press",
            values = stringListResource(R.array.pref_key_haptic_feedback_mode_values),
            labels =
                stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
        )
    var showTiltPicker by remember { mutableStateOf(false) }
    if (showTiltPicker) {
        XmbTiltSensitivityPicker(onBack = { showTiltPicker = false })
        return
    }
    var showHapticPicker by remember { mutableStateOf(false) }
    if (showHapticPicker) {
        XmbStringPrefPicker(pref = hapticPref, onBack = { showHapticPicker = false })
        return
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        XmbStringPrefRow(pref = hapticPref, onClick = { showHapticPicker = true })
        Spacer(modifier = Modifier.height(14.dp))
        XmbGroupHeader(R.string.xmb_controls_group_vibrator)
        Spacer(modifier = Modifier.height(4.dp))
        // Same keys/defaults as the stock Advanced settings screen; the
        // device-vibrator switch is only enabled while game rumble is
        // on, mirroring the stock dependency.
        val rumbleState =
            booleanPreferenceState(
                stringResource(id = R.string.pref_key_enable_rumble),
                false,
            )
        XmbSwitchRowLayout(
            title = stringResource(id = R.string.xmb_controls_rumble),
            checked = rumbleState.value,
            onCheckedChange = { rumbleState.value = it },
        )
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_controls_device_rumble),
            prefKey = stringResource(id = R.string.pref_key_enable_device_rumble),
            default = false,
            enabled = rumbleState.value,
        )
        Spacer(modifier = Modifier.height(14.dp))
        XmbTiltSensitivityRow(onClick = { showTiltPicker = true })
        Spacer(modifier = Modifier.height(16.dp))
        // Nostalgia (run 31): the PSX touch editor also lives here, not
        // only in-game (the PPSSPP arrangement). It opens full-screen
        // over the XMB and writes the same persisted pad settings as
        // the in-game editor.
        XmbOpenPageRow(
            page = page,
            onOpen = onOpenTouchEditor,
            titleRes = R.string.xmb_controls_edit_touch,
            hintRes = R.string.xmb_controls_edit_touch_hint,
        )
        Spacer(modifier = Modifier.height(16.dp))
        // Nostalgia (run 29): this row opens the physical-gamepad
        // settings only — label it as such, and point touch-control
        // editing at the in-game Edit Controls, so the row no longer
        // reads as the place to edit the touch pad.
        XmbOpenPageRow(
            page = page,
            onOpen = onOpenFullPage,
            titleRes = R.string.xmb_controls_physical_controllers,
            hintRes = R.string.xmb_controls_physical_hint,
        )
    }
}

@Composable
private fun XmbTiltSensitivityRow(onClick: () -> Unit) {
    val state =
        intPreferenceState(
            stringResource(id = R.string.pref_key_tilt_sensitivity_index),
            6,
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.xmb_controls_tilt_sensitivity),
            style = MaterialTheme.typography.titleMedium,
            color = XmbWhite.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = state.value.coerceIn(0, 10).toString(),
            style = MaterialTheme.typography.titleMedium,
            color = XmbDimmed,
            maxLines = 1,
        )
    }
}

@Composable
private fun XmbTiltSensitivityPicker(onBack: () -> Unit) {
    val state =
        intPreferenceState(
            stringResource(id = R.string.pref_key_tilt_sensitivity_index),
            6,
        )
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        XmbBackRow(onBack = onBack)
        Text(
            text = stringResource(id = R.string.xmb_controls_tilt_sensitivity),
            style = MaterialTheme.typography.titleSmall,
            color = XmbWhite.copy(alpha = 0.75f),
            modifier = Modifier.padding(vertical = 6.dp),
        )
        // Stock range: an Int index 0..10 (SettingsManager maps it to a
        // fraction of 10), edited by the stock UI as a slider.
        (0..10).forEach { value ->
            val isCurrent = state.value == value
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
                text = value.toString(),
                style = labelStyle,
                color = if (isCurrent) XmbWhite else XmbDimmed,
                maxLines = 1,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            state.value = value
                            onBack()
                        }
                        .padding(vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun XmbSystemPageContent() {
    val context = LocalContext.current
    var showFactoryResetDialog by remember { mutableStateOf(false) }
    val stringPrefs =
        listOf(
            XmbStringPref(
                id = "screen_filter",
                titleRes = R.string.xmb_system_screen_filter,
                prefKey = stringResource(id = R.string.pref_key_shader_filter),
                defaultValue = "auto",
                values = stringListResource(R.array.pref_key_shader_filter_values),
                labels = stringListResource(R.array.pref_key_shader_filter_display_names),
            ),
            XmbStringPref(
                id = "viewport_alignment",
                titleRes = R.string.xmb_system_viewport_alignment,
                prefKey = stringResource(id = R.string.pref_key_viewport_alignment),
                defaultValue = "center",
                values = stringListResource(R.array.pref_key_viewport_alignment_values),
                labels =
                    stringListResource(R.array.pref_key_viewport_alignment_display_names),
            ),
        )
    var pickerId by remember { mutableStateOf<String?>(null) }
    val picker = stringPrefs.firstOrNull { it.id == pickerId }
    if (picker != null) {
        XmbStringPrefPicker(pref = picker, onBack = { pickerId = null })
        return
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_system_autosave),
            prefKey = stringResource(id = R.string.pref_key_autosave),
            default = true,
        )
        stringPrefs.forEach { pref ->
            key(pref.id) {
                XmbStringPrefRow(pref = pref, onClick = { pickerId = pref.id })
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // Factory reset (run 36): absorbed from the stock Advanced
        // screen, where it was the one item not duplicated anywhere in
        // the XMB. The row that used to open the stock Systems screen
        // is gone — that screen is only a library browser (a grid of
        // systems with games), not a settings page.
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { showFactoryResetDialog = true }
                    .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(id = R.string.xmb_system_factory_reset),
                    style = MaterialTheme.typography.titleMedium,
                    color = XmbWhite.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(id = R.string.xmb_system_factory_reset_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = XmbDimmed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showFactoryResetDialog) {
            // Mirrors the stock FactoryResetDialog: same confirmation
            // gate, then SettingsInteractor.resetAllSettings() — clears
            // both SharedPreferences files, schedules a library sync,
            // enqueues a full cache clean and deletes downloaded cores.
            // Where the stock screen pops back to the settings root,
            // the XMB recreates the activity so every page re-reads the
            // cleared preferences (the Grafis reset row's pattern).
            AlertDialog(
                onDismissRequest = { showFactoryResetDialog = false },
                title = { Text(text = stringResource(id = R.string.xmb_factory_reset_title)) },
                text = { Text(text = stringResource(id = R.string.xmb_factory_reset_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showFactoryResetDialog = false
                            val appContext = context.applicationContext
                            SettingsInteractor(
                                appContext,
                                DirectoriesManager(appContext),
                            ).resetAllSettings()
                            (context as? Activity)?.recreate()
                        },
                    ) {
                        Text(text = stringResource(id = R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showFactoryResetDialog = false }) {
                        Text(text = stringResource(id = R.string.xmb_bios_warning_cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun XmbAdvancedPageContent() {
    val context = LocalContext.current
    // Same values/labels/default the stock Advanced screen derives in
    // AdvancedSettingsViewModel from CacheCleaner.
    val cachePref =
        remember {
            val limits = CacheCleaner.getSupportedCacheLimits()
            XmbStringPref(
                id = "max_cache_size",
                titleRes = R.string.xmb_advanced_max_cache_size,
                prefKey = context.getString(R.string.pref_key_max_cache_size),
                defaultValue = CacheCleaner.getDefaultCacheLimit().toString(),
                values = limits.map { it.toString() },
                labels = limits.map { Formatter.formatShortFileSize(context, it) },
            )
        }
    var showCachePicker by remember { mutableStateOf(false) }
    if (showCachePicker) {
        XmbStringPrefPicker(pref = cachePref, onBack = { showCachePicker = false })
        return
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        // Same keys/defaults as SaveSyncSettingsScreen.
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_advanced_save_sync),
            prefKey = stringResource(id = R.string.pref_key_save_sync_enable),
            default = false,
        )
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_advanced_save_sync_auto),
            prefKey = stringResource(id = R.string.pref_key_save_sync_auto),
            default = false,
        )
        XmbStringPrefRow(pref = cachePref, onClick = { showCachePicker = true })
        // Direct game load (run 36): absorbed from the stock Advanced
        // screen — same key and same default (true) the stock switch
        // and SettingsManager.allowDirectGameLoad() use. Everything
        // else on that screen already lived in the XMB (rumble/tilt on
        // Kontrol, low-latency audio on Suara, cache size above), so
        // the row that opened it is gone.
        XmbPrefSwitchRow(
            title = stringResource(id = R.string.xmb_advanced_direct_game_load),
            prefKey = stringResource(id = R.string.pref_key_allow_direct_game_load),
            default = true,
        )
    }
}

private data class XmbBiosData(
    val knownDetected: List<Bios>,
    val knownMissing: List<Bios>,
    val systemFiles: List<File>,
    val externalFiles: List<File>,
)

@Composable
private fun XmbBiosPageContent() {
    val context = LocalContext.current
    val dataState =
        produceState<XmbBiosData?>(initialValue = null) {
            value =
                withContext(Dispatchers.IO) {
                    val appContext = context.applicationContext
                    val directoriesManager = DirectoriesManager(appContext)
                    // BiosManager does track PSX: its SUPPORTED_BIOS list
                    // holds the known PS1 dumps, detected by file name in
                    // the libretro system directory.
                    val biosInfo = BiosManager(directoriesManager).getBiosInfoAsync()
                    fun binFiles(dir: File): List<File> =
                        dir.listFiles { file ->
                            file.isFile && file.extension.equals("bin", ignoreCase = true)
                        }?.sortedBy { it.name.lowercase() } ?: emptyList()
                    XmbBiosData(
                        knownDetected =
                            biosInfo.detected.filter { it.systemID == SystemID.PSX },
                        knownMissing =
                            biosInfo.notDetected.filter { it.systemID == SystemID.PSX },
                        systemFiles = binFiles(directoriesManager.getSystemDirectory()),
                        externalFiles = binFiles(File(NostalgiaStorage.rootDir(), "BIOS")),
                    )
                }
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        val data = dataState.value
        if (data != null) {
            XmbGroupHeader(R.string.xmb_bios_group_known)
            Spacer(modifier = Modifier.height(4.dp))
            data.knownDetected.forEach { bios ->
                key(bios.libretroFileName) {
                    XmbInfoRow(
                        title = bios.libretroFileName,
                        value = stringResource(id = R.string.xmb_bios_detected),
                        subtitle = bios.description,
                    )
                }
            }
            data.knownMissing.forEach { bios ->
                key("missing_" + bios.libretroFileName) {
                    XmbInfoRow(
                        title = bios.libretroFileName,
                        value = stringResource(id = R.string.xmb_bios_missing),
                        subtitle = bios.description,
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            XmbGroupHeader(R.string.xmb_bios_group_system_files)
            Spacer(modifier = Modifier.height(4.dp))
            if (data.systemFiles.isEmpty()) {
                Text(
                    text = stringResource(id = R.string.xmb_bios_no_files),
                    style = MaterialTheme.typography.bodyMedium,
                    color = XmbDimmed,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                data.systemFiles.forEach { file ->
                    key("system_" + file.name) {
                        XmbInfoRow(
                            title = file.name,
                            value = Formatter.formatShortFileSize(context, file.length()),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            XmbGroupHeader(R.string.xmb_bios_group_external_files)
            Spacer(modifier = Modifier.height(4.dp))
            if (data.externalFiles.isEmpty()) {
                Text(
                    text = stringResource(id = R.string.xmb_bios_no_files),
                    style = MaterialTheme.typography.bodyMedium,
                    color = XmbDimmed,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                data.externalFiles.forEach { file ->
                    key("external_" + file.name) {
                        XmbInfoRow(
                            title = file.name,
                            value = Formatter.formatShortFileSize(context, file.length()),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(id = R.string.xmb_bios_guidance),
                style = MaterialTheme.typography.bodyMedium,
                color = XmbDimmed,
            )
        }
        // Run 36: the row that opened the stock BIOS screen is gone.
        // That screen only lists the same BiosManager detected/missing
        // entries shown above (its rows are no-ops) plus other systems'
        // BIOS files, which are meaningless in a PS1-only build.
    }
}

@Composable
private fun XmbCorePageContent(
    prefs: SharedPreferences,
    activeCoreConfig: SystemCoreConfig,
    onCoreSelected: (SystemCoreConfig) -> Unit,
) {
    val psxConfigs =
        remember {
            GameSystem.all().first { it.id == SystemID.PSX }.systemCoreConfigs
        }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        psxConfigs.forEach { config ->
            val isActive = config.coreID == activeCoreConfig.coreID
            val titleStyle =
                if (isActive) {
                    MaterialTheme.typography.titleMedium.copy(
                        shadow =
                            Shadow(color = Color.White, offset = Offset.Zero, blurRadius = 5f),
                    )
                } else {
                    MaterialTheme.typography.titleMedium
                }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!isActive) {
                                // The exact write CoresSelection performs:
                                // core name under the per-system key. (Its
                                // extra scheduleCoreUpdate call is not
                                // mirrored: CoreUpdateWork is meaningless
                                // for bundled cores and was the Stage 4a
                                // foreground-service crash source.)
                                prefs.edit()
                                    .putString(
                                        CoresSelection.computeSystemPreferenceKey(
                                            SystemID.PSX,
                                        ),
                                        config.coreID.coreName,
                                    )
                                    .apply()
                                onCoreSelected(config)
                            }
                        }
                        .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = config.coreID.coreDisplayName,
                    style = titleStyle,
                    color = if (isActive) XmbWhite else XmbDimmed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isActive) {
                    Text(
                        text = stringResource(id = R.string.xmb_core_active),
                        style = MaterialTheme.typography.titleMedium,
                        color = XmbSubtitle,
                        maxLines = 1,
                    )
                }
            }
        }
        // Run 36: the row that opened the stock core-selection screen
        // is gone. That screen's PSX picker performs the same
        // CoresSelection write as the list above; its remaining entries
        // are other systems' cores (plus an NDS banner), meaningless in
        // a PS1-only build.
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
