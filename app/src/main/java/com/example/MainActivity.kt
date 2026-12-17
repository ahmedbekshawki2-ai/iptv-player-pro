package com.example

import android.app.PictureInPictureParams
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppLanguage
import com.example.data.local.AppThemeMode
import com.example.ui.MainDestination
import com.example.ui.MainViewModel
import com.example.ui.OverlayScreen
import com.example.ui.components.MiniNowPlayingBar
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.ChannelEpgDialog
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HiddenChannelsScreen
import com.example.ui.screens.LiveTvScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SeriesDetailScreen
import com.example.ui.screens.SeriesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionEditorScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.screens.WatchHistoryScreen
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.IptvPlayerProTheme
import com.example.ui.theme.RoyalViolet

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory(application as IptvApplication)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IptvPlayerProRoot(
                viewModel = viewModel,
                onEnterPip = { enterPictureInPictureIfSupported() }
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (viewModel.overlayScreen.value is OverlayScreen.Player &&
            viewModel.playerState.value.isPlaying
        ) {
            enterPictureInPictureIfSupported()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.playerController.pauseIfBackgroundDisabled()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.playerController.onForegroundReturned()
    }

    private fun enterPictureInPictureIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }
}

private data class NavSpec(
    val dest: MainDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IptvPlayerProRoot(
    viewModel: MainViewModel,
    onEnterPip: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedDestination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val overlayScreen by viewModel.overlayScreen.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()

    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val allVisibleChannels by viewModel.allVisibleChannels.collectAsStateWithLifecycle()
    val filteredChannels by viewModel.filteredChannels.collectAsStateWithLifecycle()
    val hiddenChannels by viewModel.hiddenChannels.collectAsStateWithLifecycle()
    val favoriteChannels by viewModel.favoriteChannels.collectAsStateWithLifecycle()
    val allMovies by viewModel.allMovies.collectAsStateWithLifecycle()
    val filteredMovies by viewModel.filteredMovies.collectAsStateWithLifecycle()
    val favoriteMovies by viewModel.favoriteMovies.collectAsStateWithLifecycle()
    val allSeries by viewModel.allSeries.collectAsStateWithLifecycle()
    val filteredSeries by viewModel.filteredSeries.collectAsStateWithLifecycle()
    val favoriteSeries by viewModel.favoriteSeries.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val epgMap by viewModel.currentEpgMap.collectAsStateWithLifecycle()
    val activeSeriesEpisodes by viewModel.activeSeriesEpisodes.collectAsStateWithLifecycle()

    val liveFilter by viewModel.liveFilter.collectAsStateWithLifecycle()
    val movieFilter by viewModel.movieFilter.collectAsStateWithLifecycle()
    val seriesFilter by viewModel.seriesFilter.collectAsStateWithLifecycle()

    val language = AppLanguage.fromCode(settings.language)
    val themeMode = AppThemeMode.fromId(settings.themeMode)
    val strings = remember(language) { stringsFor(language) }
    val layoutDirection = if (language == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppStrings provides strings
    ) {
        IptvPlayerProTheme(themeMode = themeMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                when (val overlay = overlayScreen) {
                    is OverlayScreen.Player -> {
                        PlayerScreen(
                            playerController = viewModel.playerController,
                            playerState = playerState,
                            epgMap = epgMap,
                            backgroundPlaybackEnabled = settings.backgroundPlayback,
                            onEnterPip = onEnterPip,
                            onClose = { stop -> viewModel.closePlayer(stop) }
                        )
                    }

                    is OverlayScreen.MovieDetail -> {
                        val progress = watchHistory.firstOrNull { it.contentKey == "movie:${overlay.movie.id}" }
                        MovieDetailScreen(
                            movie = overlay.movie,
                            isLoading = overlay.isLoading,
                            watchProgress = progress,
                            onPlay = { viewModel.playMovie(overlay.movie) },
                            onToggleFavorite = { viewModel.toggleMovieFavorite(overlay.movie) },
                            onBack = { viewModel.dismissOverlay() }
                        )
                    }

                    is OverlayScreen.SeriesDetail -> {
                        SeriesDetailScreen(
                            series = overlay.series,
                            episodes = activeSeriesEpisodes,
                            isLoading = overlay.isLoading,
                            onPlayEpisode = { ep, list -> viewModel.playEpisode(overlay.series, ep, list) },
                            onToggleFavorite = { viewModel.toggleSeriesFavorite(overlay.series) },
                            onBack = { viewModel.dismissOverlay() }
                        )
                    }

                    is OverlayScreen.SubscriptionEditor -> {
                        SubscriptionEditorScreen(
                            initialForm = overlay.form,
                            isBusy = isBusy,
                            onSaveM3uUrl = { id, name, url, epg ->
                                viewModel.saveM3uUrlSubscription(id, name, url, epg)
                            },
                            onImportM3uFile = { name, uri, epg ->
                                viewModel.importM3uFileSubscription(name, uri, epg)
                            },
                            onSaveXtream = { id, name, server, user, pass, epg ->
                                viewModel.saveXtreamSubscription(id, name, server, user, pass, epg)
                            },
                            onBack = { viewModel.dismissOverlay() }
                        )
                    }

                    is OverlayScreen.HiddenChannels -> {
                        HiddenChannelsScreen(
                            hiddenChannels = hiddenChannels,
                            onUnhide = { viewModel.toggleChannelHidden(it, false) },
                            onBack = { viewModel.dismissOverlay() }
                        )
                    }

                    OverlayScreen.None, is OverlayScreen.ChannelEpgSheet -> {
                        MainShellScaffold(
                            strings = strings,
                            selectedDestination = selectedDestination,
                            favoritesCount = favoriteChannels.size + favoriteMovies.size + favoriteSeries.size,
                            playerState = playerState,
                            snackbarHostState = snackbarHostState,
                            onSelectDestination = { viewModel.selectDestination(it) },
                            onOpenPlayer = { viewModel.openPlayerOverlay() },
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onStopPlayer = { viewModel.playerController.stopPlayback() }
                        ) {
                            when (selectedDestination) {
                                MainDestination.LIVE -> LiveTvScreen(
                                    channels = filteredChannels,
                                    allVisibleChannels = allVisibleChannels,
                                    subscriptions = subscriptions,
                                    epgMap = epgMap,
                                    filterState = liveFilter,
                                    settings = settings,
                                    onQueryChange = viewModel::updateLiveQuery,
                                    onCountryChange = viewModel::updateLiveCountry,
                                    onCategoryChange = viewModel::updateLiveCategory,
                                    onSelectSubscription = viewModel::selectActiveSubscriptionFilter,
                                    onToggleViewMode = viewModel::toggleChannelViewMode,
                                    onSelectSortMode = { mode ->
                                        viewModel.updateSettings { it.copy(channelSortMode = mode.id) }
                                    },
                                    onPlayChannel = { ch -> viewModel.playChannel(ch) },
                                    onResumeLastChannel = viewModel::resumeLastChannel,
                                    onToggleFavorite = viewModel::toggleChannelFavorite,
                                    onHideChannel = { ch -> viewModel.toggleChannelHidden(ch, true) },
                                    onMoveChannel = viewModel::moveChannelOrder,
                                    onOpenEpg = viewModel::openChannelEpg,
                                    onOpenHiddenChannels = viewModel::openHiddenChannels,
                                    onAddSubscription = viewModel::openAddSubscription
                                )

                                MainDestination.MOVIES -> MoviesScreen(
                                    movies = filteredMovies,
                                    allMovies = allMovies,
                                    filterState = movieFilter,
                                    onQueryChange = viewModel::updateMovieQuery,
                                    onGenreChange = viewModel::updateMovieGenre,
                                    onSelectMovie = viewModel::openMovieDetail,
                                    onToggleFavorite = viewModel::toggleMovieFavorite
                                )

                                MainDestination.SERIES -> SeriesScreen(
                                    seriesList = filteredSeries,
                                    allSeries = allSeries,
                                    filterState = seriesFilter,
                                    onQueryChange = viewModel::updateSeriesQuery,
                                    onGenreChange = viewModel::updateSeriesGenre,
                                    onSelectSeries = viewModel::openSeriesDetail,
                                    onToggleFavorite = viewModel::toggleSeriesFavorite
                                )

                                MainDestination.FAVORITES -> FavoritesScreen(
                                    favoriteChannels = favoriteChannels,
                                    favoriteMovies = favoriteMovies,
                                    favoriteSeries = favoriteSeries,
                                    onPlayChannel = { viewModel.playChannel(it, favoriteChannels) },
                                    onSelectMovie = viewModel::openMovieDetail,
                                    onSelectSeries = viewModel::openSeriesDetail,
                                    onRemoveChannelFavorite = viewModel::toggleChannelFavorite,
                                    onRemoveMovieFavorite = viewModel::toggleMovieFavorite,
                                    onRemoveSeriesFavorite = viewModel::toggleSeriesFavorite
                                )

                                MainDestination.HISTORY -> WatchHistoryScreen(
                                    history = watchHistory,
                                    onResumeItem = viewModel::resumeHistoryItem,
                                    onClearHistory = viewModel::clearHistory
                                )

                                MainDestination.SUBSCRIPTIONS -> SubscriptionsScreen(
                                    subscriptions = subscriptions,
                                    activeFilterId = settings.activeSubscriptionId,
                                    isBusy = isBusy,
                                    onAddSubscription = viewModel::openAddSubscription,
                                    onEditSubscription = viewModel::openEditSubscription,
                                    onRefreshSubscription = viewModel::refreshSubscription,
                                    onToggleActive = viewModel::toggleSubscriptionActive,
                                    onDeleteSubscription = viewModel::deleteSubscription,
                                    onSelectFilter = viewModel::selectActiveSubscriptionFilter
                                )

                                MainDestination.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    onUpdateSettings = viewModel::updateSettings,
                                    onRefreshAllPlaylists = { viewModel.refreshAllPlaylists(strings.syncCompleted) },
                                    onSyncEpgNow = { viewModel.refreshAllEpg(strings.epgUpdated) },
                                    onImportXmltvFile = { uri -> viewModel.importXmltvFile(uri, strings.epgUpdated) },
                                    onClearCache = { viewModel.clearCache(strings.cacheCleared) },
                                    onExportBackupJson = viewModel::exportBackupJson,
                                    onImportBackupJson = { json -> viewModel.importBackupJson(json, strings.backupRestored) },
                                    onNotify = viewModel::emitMessage
                                )
                            }
                        }

                        if (overlay is OverlayScreen.ChannelEpgSheet) {
                            val progs = epgMap[overlay.channel.epgChannelId.lowercase()].orEmpty()
                            ChannelEpgDialog(
                                channel = overlay.channel,
                                programs = progs,
                                onDismiss = { viewModel.dismissOverlay() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShellScaffold(
    strings: AppStrings,
    selectedDestination: MainDestination,
    favoritesCount: Int,
    playerState: com.example.player.PlayerUiState,
    snackbarHostState: SnackbarHostState,
    onSelectDestination: (MainDestination) -> Unit,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStopPlayer: () -> Unit,
    content: @Composable () -> Unit
) {
    val allNavSpecs = remember(strings) {
        listOf(
            NavSpec(MainDestination.LIVE, strings.liveTv, Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_live"),
            NavSpec(MainDestination.MOVIES, strings.movies, Icons.Filled.Movie, Icons.Outlined.Movie, "nav_movies"),
            NavSpec(MainDestination.SERIES, strings.series, Icons.Filled.Tv, Icons.Outlined.Tv, "nav_series"),
            NavSpec(MainDestination.FAVORITES, strings.favorites, Icons.Filled.Star, Icons.Outlined.StarOutline, "nav_favorites"),
            NavSpec(MainDestination.HISTORY, strings.history, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
            NavSpec(MainDestination.SUBSCRIPTIONS, strings.subscriptions, Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions, "nav_subscriptions"),
            NavSpec(MainDestination.SETTINGS, strings.settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val compactBottomSpecs = remember(allNavSpecs) {
        allNavSpecs.filter {
            it.dest in setOf(
                MainDestination.LIVE,
                MainDestination.MOVIES,
                MainDestination.SERIES,
                MainDestination.SUBSCRIPTIONS,
                MainDestination.SETTINGS
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { padding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.size(8.dp))
                        BrandBadgeIcon()
                        Spacer(modifier = Modifier.size(12.dp))
                        allNavSpecs.forEach { spec ->
                            val selected = selectedDestination == spec.dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectDestination(spec.dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = spec.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = spec.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag(spec.testTag)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Box(modifier = Modifier.weight(1f)) {
                            content()
                        }
                        if (playerState.currentItem != null) {
                            MiniNowPlayingBar(
                                playerState = playerState,
                                onOpenPlayer = onOpenPlayer,
                                onTogglePlayPause = onTogglePlayPause,
                                onStop = onStopPlayer
                            )
                        }
                    }
                }
            }
        } else {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BrandBadgeIcon()
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { onSelectDestination(MainDestination.FAVORITES) },
                                modifier = Modifier.testTag("top_favorites_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (favoritesCount > 0) {
                                            Badge { Text(favoritesCount.coerceAtMost(99).toString()) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (selectedDestination == MainDestination.FAVORITES) {
                                            Icons.Filled.Star
                                        } else Icons.Outlined.StarOutline,
                                        contentDescription = strings.favorites,
                                        tint = if (selectedDestination == MainDestination.FAVORITES) {
                                            MaterialTheme.colorScheme.primary
                                        } else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onSelectDestination(MainDestination.HISTORY) },
                                modifier = Modifier.testTag("top_history_button")
                            ) {
                                Icon(
                                    imageVector = if (selectedDestination == MainDestination.HISTORY) {
                                        Icons.Filled.History
                                    } else Icons.Outlined.History,
                                    contentDescription = strings.history,
                                    tint = if (selectedDestination == MainDestination.HISTORY) {
                                        MaterialTheme.colorScheme.primary
                                    } else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                },
                bottomBar = {
                    Column {
                        if (playerState.currentItem != null) {
                            MiniNowPlayingBar(
                                playerState = playerState,
                                onOpenPlayer = onOpenPlayer,
                                onTogglePlayPause = onTogglePlayPause,
                                onStop = onStopPlayer
                            )
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            compactBottomSpecs.forEach { spec ->
                                val selected = selectedDestination == spec.dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { onSelectDestination(spec.dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                            contentDescription = spec.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = spec.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag(spec.testTag)
                                )
                            }
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun BrandBadgeIcon() {
    Surface(
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.size(32.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(ElectricSapphire, RoyalViolet))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.LiveTv,
                contentDescription = "IPTV Player Pro",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
