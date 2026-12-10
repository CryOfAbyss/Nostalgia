package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideogameAsset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidSmallGameImage
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.games.GameUtils
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GAME_FOLDER_PATH = "/storage/emulated/0/NOSTALGIA-Emulator/Game"
private val XmbWhite = Color.White
private val XmbDimmed = Color.White.copy(alpha = 0.50f)
private val XmbSubtitle = Color(0xFF8FB4E3)

private enum class XmbCategory(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    RECENT(R.string.xmb_category_recent, Icons.Outlined.History),
    GAMES(R.string.xmb_category_games, Icons.Outlined.VideogameAsset),
    BROWSE(R.string.xmb_category_browse, Icons.Outlined.FolderOpen),
    SETTINGS(R.string.xmb_category_settings, Icons.Outlined.Settings),
    ABOUT(R.string.xmb_category_about, Icons.Outlined.Info),
}

/**
 * Stage 5a: PS3-XMB-style home. Replaces the content of the HOME
 * destination; game clicks go through the exact same callback (and
 * therefore the same GameInteractor path) as the old HomeScreen.
 */
@Composable
fun XmbHomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onNavigateToRoute: (MainRoute) -> Unit,
    onHelpPressed: () -> Unit,
    // Run 34: while the XMB is composed it publishes its BIOS-checked
    // play handler here, so MainActivity can route the long-press
    // context menu's Play action through the same check as a game tap.
    playHandlerState: MutableState<((Game) -> Unit)?>? = null,
) {
    val context = LocalContext.current

    // Incremented on every ON_RESUME so the settings drill-down can
    // re-read the active core selection after returning from the core
    // selection screen.
    var resumeTick by remember { mutableIntStateOf(0) }

    // Run 39: custom XMB background (still image or animated GIF from
    // the gallery). The state is hoisted here, at the XMB root, because
    // both the rendered backdrop and the Grafis page controls work on
    // it; every change writes through XmbBackgroundStore (the
    // nostalgia_prefs file) and republishes the state, so the backdrop
    // swaps in place, immediately.
    var background by remember { mutableStateOf(XmbBackgroundStore.read(context)) }
    val backgroundScope = rememberCoroutineScope()
    val backgroundPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                backgroundScope.launch {
                    XmbBackgroundStore.importImage(context.applicationContext, uri)
                        ?.let { background = it }
                }
            }
        }

    ComposableLifecycle { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> {
                viewModel.updatePermissions(context.applicationContext)
                resumeTick++
                background = XmbBackgroundStore.read(context)
            }
            else -> { }
        }
    }

    val state by viewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    var selectedCategory by remember { mutableStateOf(XmbCategory.RECENT) }

    // Run 21: BIOS warning. SwanStation cannot boot games without a real
    // PS1 BIOS and otherwise fails silently (black screen), so a game tap
    // is intercepted when the active PSX core is SwanStation and no known
    // PSX BIOS is detected in the libretro system directory.
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    val biosCheckScope = rememberCoroutineScope()
    var biosWarningGame by remember { mutableStateOf<Game?>(null) }

    // Run 31: the PSX touch editor, opened from Pengaturan → Kontrol.
    // It is hosted here, at the root of the XMB, so it covers the whole
    // screen; closing it returns to the Kontrol page underneath.
    var touchEditorOpen by remember { mutableStateOf(false) }

    val handleGameClick: (Game) -> Unit = { game ->
        val activeCore = resolveActivePsxCoreConfig(prefs)
        if (game.systemId != SystemID.PSX.dbname || activeCore.coreID != CoreID.SWANSTATION) {
            onGameClick(game)
        } else {
            biosCheckScope.launch {
                val biosDetected =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            BiosManager(DirectoriesManager(context.applicationContext))
                                .getBiosInfoAsync()
                                .detected
                                .any { it.systemID == SystemID.PSX }
                        }.getOrDefault(false)
                    }
                if (biosDetected) {
                    onGameClick(game)
                } else {
                    biosWarningGame = game
                }
            }
        }
    }

    // Run 34: publish the checked handler while the XMB is composed.
    // The context menu sheet is hosted by MainActivity (outside this
    // composition) and its Play action would otherwise launch directly,
    // bypassing the warning above — which is why the warning only
    // appeared sometimes. The registration is cleared on dispose, so
    // plays launched while the XMB is not composed keep the upstream
    // direct-launch behavior.
    if (playHandlerState != null) {
        val latestHandleGameClick by rememberUpdatedState(handleGameClick)
        DisposableEffect(playHandlerState) {
            val handler: (Game) -> Unit = { game -> latestHandleGameClick(game) }
            playHandlerState.value = handler
            onDispose {
                if (playHandlerState.value === handler) {
                    playHandlerState.value = null
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Run 39: a chosen custom background replaces the Waves behind
        // every category, settings drill-down included. The boot intro
        // composes its own Waves and is not affected.
        val customBackgroundFile = if (background.isCustom) background.file(context) else null
        if (customBackgroundFile != null) {
            AsyncImage(
                model =
                    ImageRequest.Builder(context)
                        .data(customBackgroundFile)
                        // The managed file keeps one stable path across
                        // picks; keying the caches on its mtime keeps a
                        // re-picked image from being served stale.
                        .memoryCacheKey(
                            "${customBackgroundFile.path}:${customBackgroundFile.lastModified()}",
                        )
                        .diskCacheKey(
                            "${customBackgroundFile.path}:${customBackgroundFile.lastModified()}",
                        )
                        .build(),
                contentDescription = null,
                contentScale =
                    when (background.display) {
                        XmbBackgroundStore.DISPLAY_FIT -> ContentScale.Fit
                        XmbBackgroundStore.DISPLAY_STRETCH -> ContentScale.FillBounds
                        else -> ContentScale.Crop
                    },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            WavesBackground(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            XmbHeader()
            Spacer(modifier = Modifier.height(20.dp))
            XmbCategoryBar(
                selected = selectedCategory,
                onSelect = { selectedCategory = it },
            )
            Spacer(modifier = Modifier.height(16.dp))
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    // No size transform: the default one animates the
                    // container's layout size, costing a layout pass on
                    // every frame. The fade/slide below runs entirely
                    // in the graphics layer.
                    ((fadeIn(tween(320)) + slideInHorizontally(tween(320)) { it / 8 }) togetherWith
                        fadeOut(tween(180))) using null
                },
                label = "xmbCategoryContent",
            ) { category ->
                XmbCategoryContent(
                    category = category,
                    state = state,
                    resumeTick = resumeTick,
                    background = background,
                    onBackgroundModeChange = { mode ->
                        background =
                            XmbBackgroundStore.writeMode(context.applicationContext, mode)
                    },
                    onBackgroundDisplayChange = { display ->
                        background =
                            XmbBackgroundStore.writeDisplay(context.applicationContext, display)
                    },
                    onPickBackgroundImage = { backgroundPicker.launch(arrayOf("image/*")) },
                    onGameClick = handleGameClick,
                    onGameLongClick = onGameLongClick,
                    onNavigateToRoute = onNavigateToRoute,
                    onOpenTouchEditor = { touchEditorOpen = true },
                    onHelpPressed = onHelpPressed,
                    onBrowseFolder = { viewModel.changeLocalStorageFolder(context) },
                    onRescan = {
                        LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
                    },
                )
            }
        }

        Text(
            text = GAME_FOLDER_PATH,
            style = MaterialTheme.typography.labelSmall,
            color = XmbWhite.copy(alpha = 0.40f),
            maxLines = 1,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 18.dp),
        )

        // The exit door is composed after (above) the category content
        // so a game row can never swallow its tap. The 48dp box is the
        // touch target; the icon inside stays 30dp in exactly its old
        // spot (15dp + 9dp centering = the old 24dp end / 14dp bottom
        // offsets), so nothing looks different.
        val activity = context as? Activity
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 15.dp, bottom = 5.dp)
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { activity?.finish() },
        ) {
            Icon(
                imageVector = Icons.Outlined.DoorFront,
                contentDescription = stringResource(id = R.string.xmb_exit),
                tint = XmbWhite.copy(alpha = 0.85f),
                modifier = Modifier.size(30.dp),
            )
        }

        if (touchEditorOpen) {
            XmbTouchEditorHost(onExit = { touchEditorOpen = false })
        }
    }

    biosWarningGame?.let { game ->
        AlertDialog(
            onDismissRequest = { biosWarningGame = null },
            title = { Text(text = stringResource(id = R.string.xmb_bios_warning_title)) },
            text = { Text(text = stringResource(id = R.string.xmb_bios_warning_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        // The exact write the XMB Core page performs:
                        // core name under the per-system preference key.
                        prefs.edit()
                            .putString(
                                CoresSelection.computeSystemPreferenceKey(SystemID.PSX),
                                CoreID.PCSX_REARMED.coreName,
                            )
                            .apply()
                        biosWarningGame = null
                        onGameClick(game)
                    },
                ) {
                    Text(text = stringResource(id = R.string.xmb_bios_warning_use_pcsx))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            biosWarningGame = null
                            onGameClick(game)
                        },
                    ) {
                        Text(text = stringResource(id = R.string.xmb_bios_warning_launch_anyway))
                    }
                    TextButton(onClick = { biosWarningGame = null }) {
                        Text(text = stringResource(id = R.string.xmb_bios_warning_cancel))
                    }
                }
            },
        )
    }
}

@Composable
private fun XmbHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(id = R.string.xmb_app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = XmbWhite,
            )
            Text(
                text = stringResource(id = R.string.xmb_app_subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = XmbSubtitle,
            )
        }
        XmbClockText()
    }
}

@Composable
private fun XmbClockText() {
    var clockText by remember { mutableStateOf(formatClock(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatClock(Date())
            delay(15_000L)
        }
    }
    Text(
        text = clockText,
        style = MaterialTheme.typography.titleMedium,
        color = XmbWhite.copy(alpha = 0.90f),
    )
}

private fun formatClock(date: Date): String =
    SimpleDateFormat("d/M HH:mm", Locale.US).format(date)

@Composable
private fun XmbCategoryBar(
    selected: XmbCategory,
    onSelect: (XmbCategory) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        XmbCategory.values().forEach { category ->
            val isSelected = category == selected
            // 34/25 end scale, applied in the graphics layer: animating
            // the dp size instead would re-measure the whole category
            // row on every frame of the 320 ms animation.
            val iconScale by animateFloatAsState(
                targetValue = if (isSelected) 34f / 25f else 1f,
                animationSpec = tween(320),
                label = "xmbCategoryIconScale",
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(category) },
            ) {
                Icon(
                    imageVector = category.icon,
                    contentDescription = stringResource(id = category.labelRes),
                    tint = if (isSelected) XmbWhite else XmbDimmed,
                    modifier =
                        Modifier
                            .size(25.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(id = category.labelRes),
                    style =
                        if (isSelected) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                    color = if (isSelected) XmbWhite else XmbDimmed,
                )
            }
        }
    }
}

@Composable
private fun XmbCategoryContent(
    category: XmbCategory,
    state: HomeViewModel.UIState,
    resumeTick: Int,
    background: XmbBackgroundState,
    onBackgroundModeChange: (String) -> Unit,
    onBackgroundDisplayChange: (String) -> Unit,
    onPickBackgroundImage: () -> Unit,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onNavigateToRoute: (MainRoute) -> Unit,
    onOpenTouchEditor: () -> Unit,
    onHelpPressed: () -> Unit,
    onBrowseFolder: () -> Unit,
    onRescan: () -> Unit,
) {
    when (category) {
        XmbCategory.RECENT ->
            XmbGameList(
                games = state.recentGames,
                emptyTextRes = R.string.xmb_no_recent_games,
                onGameClick = onGameClick,
                onGameLongClick = onGameLongClick,
            )
        XmbCategory.GAMES ->
            XmbGameList(
                games =
                    remember(state.recentGames, state.favoritesGames, state.discoveryGames) {
                        (state.recentGames + state.favoritesGames + state.discoveryGames)
                            .distinctBy { it.id }
                    },
                emptyTextRes = R.string.xmb_no_games,
                onGameClick = onGameClick,
                onGameLongClick = onGameLongClick,
            )
        XmbCategory.BROWSE ->
            XmbActionList {
                XmbActionRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = stringResource(id = R.string.xmb_browse_folder),
                    onClick = onBrowseFolder,
                )
                XmbActionRow(
                    icon = Icons.Outlined.Folder,
                    title = stringResource(id = R.string.xmb_game_folder),
                    subtitle = GAME_FOLDER_PATH,
                    onClick = null,
                )
                XmbActionRow(
                    icon = Icons.Outlined.Refresh,
                    title = stringResource(id = R.string.xmb_refresh),
                    onClick = onRescan,
                )
            }
        XmbCategory.SETTINGS ->
            XmbSettingsContent(
                onNavigateToRoute = onNavigateToRoute,
                onOpenTouchEditor = onOpenTouchEditor,
                resumeTick = resumeTick,
                background = background,
                onBackgroundModeChange = onBackgroundModeChange,
                onBackgroundDisplayChange = onBackgroundDisplayChange,
                onPickBackgroundImage = onPickBackgroundImage,
            )
        XmbCategory.ABOUT -> XmbAboutContent()
    }
}

@Composable
private fun XmbActionList(content: @Composable () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun XmbGameList(
    games: List<Game>,
    @StringRes emptyTextRes: Int,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    if (games.isEmpty()) {
        Text(
            text = stringResource(id = emptyTextRes),
            style = MaterialTheme.typography.bodyMedium,
            color = XmbDimmed,
            modifier = Modifier.padding(top = 12.dp),
        )
        return
    }

    var selectedIndex by remember(games) { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        // Keep rows clear of the bottom-right exit door: the end
        // padding stops row content short of the door's touch target,
        // and the bottom padding lets the last row scroll fully above
        // it instead of resting underneath.
        contentPadding = PaddingValues(end = 48.dp, bottom = 72.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(games, key = { _, game -> game.id }) { index, game ->
            XmbGameRow(
                game = game,
                selected = index == selectedIndex,
                onSelect = { selectedIndex = index },
                onLaunch = {
                    selectedIndex = index
                    onGameClick(game)
                },
                onLongClick = { onGameLongClick(game) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun XmbGameRow(
    game: Game,
    selected: Boolean,
    onSelect: () -> Unit,
    onLaunch: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val subtitle =
        remember(game.id) { GameUtils.getGameSubtitle(context, game) }
    val titleColor = if (selected) XmbWhite else XmbDimmed
    val titleStyle =
        if (selected) {
            MaterialTheme.typography.titleMedium.copy(
                shadow = Shadow(color = Color.White, offset = Offset.Zero, blurRadius = 5f),
            )
        } else {
            MaterialTheme.typography.titleMedium
        }

    // Only the cover icon and the game name launch the game (through
    // the same BIOS-checked handler as before). Tapping the subtitle
    // or the row's empty area just moves the selection glow, so a
    // stray tap near the exit door can no longer start a game by
    // accident. Long-press opens the context menu from the icon, the
    // name, and the row.
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onSelect, onLongClick = onLongClick)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LemuroidSmallGameImage(
            modifier =
                Modifier
                    .size(48.dp)
                    .combinedClickable(onClick = onLaunch, onLongClick = onLongClick),
            game = game,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = game.displayName(),
                style = titleStyle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier.combinedClickable(
                        onClick = onLaunch,
                        onLongClick = onLongClick,
                    ),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) XmbWhite.copy(alpha = 0.75f) else XmbDimmed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun XmbActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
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
