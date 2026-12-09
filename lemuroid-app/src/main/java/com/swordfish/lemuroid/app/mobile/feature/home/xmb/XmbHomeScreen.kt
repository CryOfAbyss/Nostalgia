package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidSmallGameImage
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.games.GameUtils
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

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
) {
    val context = LocalContext.current

    ComposableLifecycle { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> viewModel.updatePermissions(context.applicationContext)
            else -> { }
        }
    }

    val state by viewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    var selectedCategory by remember { mutableStateOf(XmbCategory.RECENT) }

    Box(modifier = modifier.fillMaxSize()) {
        WavesBackground(modifier = Modifier.fillMaxSize())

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
                    (fadeIn(tween(320)) + slideInHorizontally(tween(320)) { it / 8 }) togetherWith
                        fadeOut(tween(180))
                },
                label = "xmbCategoryContent",
            ) { category ->
                XmbCategoryContent(
                    category = category,
                    state = state,
                    onGameClick = onGameClick,
                    onGameLongClick = onGameLongClick,
                    onNavigateToRoute = onNavigateToRoute,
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

        val activity = context as? Activity
        Icon(
            imageVector = Icons.Outlined.DoorFront,
            contentDescription = stringResource(id = R.string.xmb_exit),
            tint = XmbWhite.copy(alpha = 0.85f),
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 14.dp)
                    .size(30.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { activity?.finish() },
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
            val iconSize by animateDpAsState(
                targetValue = if (isSelected) 34.dp else 25.dp,
                animationSpec = tween(320),
                label = "xmbCategoryIconSize",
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
                    modifier = Modifier.size(iconSize),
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
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onNavigateToRoute: (MainRoute) -> Unit,
    onHelpPressed: () -> Unit,
    onBrowseFolder: () -> Unit,
    onRescan: () -> Unit,
) {
    when (category) {
        XmbCategory.RECENT ->
            XmbGameList(
                games = state.recentGames,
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
            XmbActionList {
                XmbActionRow(
                    icon = Icons.Outlined.VideogameAsset,
                    title = stringResource(id = R.string.xmb_settings_system),
                    onClick = { onNavigateToRoute(MainRoute.SYSTEMS) },
                )
                XmbActionRow(
                    icon = Icons.Outlined.Settings,
                    title = stringResource(id = R.string.xmb_settings_main),
                    onClick = { onNavigateToRoute(MainRoute.SETTINGS) },
                )
                XmbActionRow(
                    icon = Icons.Outlined.Tune,
                    title = stringResource(id = R.string.xmb_settings_advanced),
                    onClick = { onNavigateToRoute(MainRoute.SETTINGS_ADVANCED) },
                )
                XmbActionRow(
                    icon = Icons.Outlined.Memory,
                    title = stringResource(id = R.string.xmb_settings_bios),
                    onClick = { onNavigateToRoute(MainRoute.SETTINGS_BIOS) },
                )
                XmbActionRow(
                    icon = Icons.Outlined.Extension,
                    title = stringResource(id = R.string.xmb_settings_cores),
                    onClick = { onNavigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
                )
                XmbActionRow(
                    icon = Icons.Outlined.VideogameAsset,
                    title = stringResource(id = R.string.xmb_settings_controls),
                    onClick = { onNavigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
                )
            }
        XmbCategory.ABOUT -> {
            val context = LocalContext.current
            val versionName =
                remember {
                    runCatching {
                        context.packageManager
                            .getPackageInfo(context.packageName, 0)
                            .versionName
                    }.getOrNull() ?: ""
                }
            XmbActionList {
                XmbActionRow(
                    icon = Icons.Outlined.Info,
                    title = stringResource(id = R.string.xmb_about_version),
                    subtitle = versionName,
                    onClick = null,
                )
                XmbActionRow(
                    icon = Icons.Outlined.People,
                    title = stringResource(id = R.string.xmb_about_credits),
                    onClick = onHelpPressed,
                )
                XmbActionRow(
                    icon = Icons.Outlined.Description,
                    title = stringResource(id = R.string.xmb_about_license),
                    onClick = onHelpPressed,
                )
            }
        }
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
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    if (games.isEmpty()) {
        Text(
            text = stringResource(id = R.string.xmb_no_games),
            style = MaterialTheme.typography.bodyMedium,
            color = XmbDimmed,
            modifier = Modifier.padding(top = 12.dp),
        )
        return
    }

    var selectedIndex by remember(games) { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(games, key = { _, game -> game.id }) { index, game ->
            XmbGameRow(
                game = game,
                selected = index == selectedIndex,
                onClick = {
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
    onClick: () -> Unit,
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

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LemuroidSmallGameImage(
            modifier = Modifier.size(48.dp),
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
