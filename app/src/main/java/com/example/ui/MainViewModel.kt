package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.IptvApplication
import com.example.data.local.AppSettings
import com.example.data.local.ChannelEntity
import com.example.data.local.ChannelSortMode
import com.example.data.local.ChannelViewMode
import com.example.data.local.ContentType
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.MovieEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.repository.DecryptedSubscriptionForm
import com.example.data.repository.IptvRepository
import com.example.player.PlayableItem
import com.example.player.PlayerController
import com.example.player.PlayerUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainDestination {
    LIVE,
    MOVIES,
    SERIES,
    FAVORITES,
    HISTORY,
    SUBSCRIPTIONS,
    SETTINGS
}

sealed interface OverlayScreen {
    data object None : OverlayScreen
    data object Player : OverlayScreen
    data class MovieDetail(val movie: MovieEntity, val isLoading: Boolean = false) : OverlayScreen
    data class SeriesDetail(val series: SeriesEntity, val isLoading: Boolean = false) : OverlayScreen
    data class SubscriptionEditor(val form: DecryptedSubscriptionForm) : OverlayScreen
    data class ChannelEpgSheet(val channel: ChannelEntity) : OverlayScreen
    data object HiddenChannels : OverlayScreen
}

data class LiveFilterState(
    val query: String = "",
    val selectedCountry: String = "",
    val selectedCategory: String = ""
)

data class CatalogFilterState(
    val query: String = "",
    val selectedGenre: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: IptvRepository,
    private val settingsStore: SettingsDataStore,
    val playerController: PlayerController
) : ViewModel() {

    private val _selectedDestination = MutableStateFlow(MainDestination.LIVE)
    val selectedDestination: StateFlow<MainDestination> = _selectedDestination.asStateFlow()

    private val _overlayScreen = MutableStateFlow<OverlayScreen>(OverlayScreen.None)
    val overlayScreen: StateFlow<OverlayScreen> = _overlayScreen.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _liveFilter = MutableStateFlow(LiveFilterState())
    val liveFilter: StateFlow<LiveFilterState> = _liveFilter.asStateFlow()

    private val _movieFilter = MutableStateFlow(CatalogFilterState())
    val movieFilter: StateFlow<CatalogFilterState> = _movieFilter.asStateFlow()

    private val _seriesFilter = MutableStateFlow(CatalogFilterState())
    val seriesFilter: StateFlow<CatalogFilterState> = _seriesFilter.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val playerState: StateFlow<PlayerUiState> = playerController.state

    val subscriptions: StateFlow<List<SubscriptionEntity>> = repository.observeSubscriptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSubscriptions: StateFlow<List<SubscriptionEntity>> = repository.observeActiveSubscriptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val activeSubIdFlow = settings.map { it.activeSubscriptionId }

    val allVisibleChannels: StateFlow<List<ChannelEntity>> = activeSubIdFlow
        .flatMapLatest { subId -> repository.observeVisibleChannels(subId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hiddenChannels: StateFlow<List<ChannelEntity>> = repository.observeHiddenChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteChannels: StateFlow<List<ChannelEntity>> = repository.observeFavoriteChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMovies: StateFlow<List<MovieEntity>> = activeSubIdFlow
        .flatMapLatest { subId -> repository.observeMovies(subId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteMovies: StateFlow<List<MovieEntity>> = repository.observeFavoriteMovies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSeries: StateFlow<List<SeriesEntity>> = activeSubIdFlow
        .flatMapLatest { subId -> repository.observeSeries(subId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSeries: StateFlow<List<SeriesEntity>> = repository.observeFavoriteSeries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchProgressEntity>> = repository.observeWatchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentEpgMap: StateFlow<Map<String, List<EpgProgramEntity>>> =
        repository.observeEpgWindow(
            windowStart = System.currentTimeMillis() - 3600_000L,
            windowEnd = System.currentTimeMillis() + 12L * 3600_000L
        ).map { programs ->
            programs.groupBy { it.channelEpgId.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val filteredChannels: StateFlow<List<ChannelEntity>> = combine(
        allVisibleChannels,
        _liveFilter,
        settings
    ) { channels, filter, appSettings ->
        val q = filter.query.trim().lowercase()
        val filtered = channels.filter { ch ->
            (filter.selectedCountry.isEmpty() || ch.country == filter.selectedCountry) &&
                (filter.selectedCategory.isEmpty() || ch.category == filter.selectedCategory) &&
                (q.isEmpty() || ch.name.lowercase().contains(q) ||
                    ch.category.lowercase().contains(q) ||
                    ch.country.lowercase().contains(q))
        }
        when (ChannelSortMode.fromId(appSettings.channelSortMode)) {
            ChannelSortMode.DEFAULT -> filtered.sortedWith(compareBy({ it.sortOrder }, { it.name }))
            ChannelSortMode.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            ChannelSortMode.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
            ChannelSortMode.FAVORITES_FIRST -> filtered.sortedWith(
                compareByDescending<ChannelEntity> { it.isFavorite }.thenBy { it.sortOrder }
            )
            ChannelSortMode.RECENT -> filtered.sortedByDescending { it.lastWatchedAt }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredMovies: StateFlow<List<MovieEntity>> = combine(allMovies, _movieFilter) { movies, filter ->
        val q = filter.query.trim().lowercase()
        movies.filter { m ->
            (filter.selectedGenre.isEmpty() || m.genre == filter.selectedGenre || m.category == filter.selectedGenre) &&
                (q.isEmpty() || m.name.lowercase().contains(q) || m.genre.lowercase().contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredSeries: StateFlow<List<SeriesEntity>> = combine(allSeries, _seriesFilter) { series, filter ->
        val q = filter.query.trim().lowercase()
        series.filter { s ->
            (filter.selectedGenre.isEmpty() || s.genre == filter.selectedGenre || s.category == filter.selectedGenre) &&
                (q.isEmpty() || s.name.lowercase().contains(q) || s.genre.lowercase().contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSeriesEpisodes: StateFlow<List<EpisodeEntity>> = _overlayScreen
        .flatMapLatest { screen ->
            if (screen is OverlayScreen.SeriesDetail) {
                repository.observeEpisodes(screen.series.subscriptionId, screen.series.seriesId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            settings.collect { appSettings ->
                playerController.applySettings(appSettings)
            }
        }
        playerController.setProgressCallback { item, posMs, durMs ->
            viewModelScope.launch {
                repository.recordWatchProgress(
                    contentType = item.contentType,
                    subscriptionId = item.subscriptionId,
                    itemId = item.itemId,
                    title = item.title,
                    subtitle = item.subtitle,
                    imageUrl = item.imageUrl,
                    streamUrl = item.streamUrl,
                    positionMs = posMs,
                    durationMs = durMs
                )
            }
        }
    }

    fun selectDestination(dest: MainDestination) {
        _selectedDestination.value = dest
    }

    fun dismissOverlay() {
        _overlayScreen.value = OverlayScreen.None
    }

    fun openPlayerOverlay() {
        if (playerState.value.currentItem != null) {
            _overlayScreen.value = OverlayScreen.Player
        }
    }

    fun closePlayer(stopPlayback: Boolean) {
        if (stopPlayback) {
            playerController.stopPlayback()
        } else {
            playerController.enableBackgroundServiceIfAllowed()
        }
        _overlayScreen.value = OverlayScreen.None
    }

    fun updateLiveQuery(query: String) = _liveFilter.update { it.copy(query = query) }
    fun updateLiveCountry(country: String) = _liveFilter.update { it.copy(selectedCountry = country) }
    fun updateLiveCategory(category: String) = _liveFilter.update { it.copy(selectedCategory = category) }

    fun updateMovieQuery(query: String) = _movieFilter.update { it.copy(query = query) }
    fun updateMovieGenre(genre: String) = _movieFilter.update { it.copy(selectedGenre = genre) }

    fun updateSeriesQuery(query: String) = _seriesFilter.update { it.copy(query = query) }
    fun updateSeriesGenre(genre: String) = _seriesFilter.update { it.copy(selectedGenre = genre) }

    fun playChannel(channel: ChannelEntity, queue: List<ChannelEntity> = filteredChannels.value) {
        val list = if (queue.any { it.id == channel.id }) queue else listOf(channel)
        val playableQueue = list.map { ch ->
            PlayableItem(
                contentType = ContentType.LIVE,
                subscriptionId = ch.subscriptionId,
                itemId = ch.id,
                title = ch.name,
                subtitle = "${ch.category} • ${ch.country}",
                imageUrl = ch.logoUrl,
                streamUrl = ch.streamUrl,
                epgChannelId = ch.epgChannelId
            )
        }
        val target = playableQueue.first { it.itemId == channel.id }
        playerController.playItem(target, playableQueue)
        _overlayScreen.value = OverlayScreen.Player
    }

    fun resumeLastChannel() {
        viewModelScope.launch {
            val id = settings.value.lastPlayedChannelId
            if (id <= 0L) return@launch
            val channel = repository.getChannelById(id) ?: return@launch
            playChannel(channel)
        }
    }

    fun openMovieDetail(movie: MovieEntity) {
        _overlayScreen.value = OverlayScreen.MovieDetail(movie, isLoading = true)
        viewModelScope.launch {
            val detailed = repository.loadMovieDetailsIfNeeded(movie)
            if (_overlayScreen.value is OverlayScreen.MovieDetail) {
                _overlayScreen.value = OverlayScreen.MovieDetail(detailed, isLoading = false)
            }
        }
    }

    fun playMovie(movie: MovieEntity) {
        viewModelScope.launch {
            val savedPos = repository.getSavedPositionMs(ContentType.MOVIE, movie.id)
            val item = PlayableItem(
                contentType = ContentType.MOVIE,
                subscriptionId = movie.subscriptionId,
                itemId = movie.id,
                title = movie.name,
                subtitle = listOf(movie.year, movie.genre).filter { it.isNotBlank() }.joinToString(" • "),
                imageUrl = movie.posterUrl,
                streamUrl = movie.streamUrl,
                startPositionMs = savedPos
            )
            playerController.playItem(item)
            _overlayScreen.value = OverlayScreen.Player
        }
    }

    fun openSeriesDetail(series: SeriesEntity) {
        _overlayScreen.value = OverlayScreen.SeriesDetail(series, isLoading = true)
        viewModelScope.launch {
            val detailed = repository.loadSeriesDetailsAndEpisodes(series)
            if (_overlayScreen.value is OverlayScreen.SeriesDetail) {
                _overlayScreen.value = OverlayScreen.SeriesDetail(detailed, isLoading = false)
            }
        }
    }

    fun playEpisode(series: SeriesEntity, episode: EpisodeEntity, allEpisodes: List<EpisodeEntity>) {
        viewModelScope.launch {
            val savedPos = repository.getSavedPositionMs(ContentType.EPISODE, episode.id)
            val queue = allEpisodes.map { ep ->
                PlayableItem(
                    contentType = ContentType.EPISODE,
                    subscriptionId = ep.subscriptionId,
                    itemId = ep.id,
                    title = "${series.name} • S${ep.seasonNumber}E${ep.episodeNumber}",
                    subtitle = ep.title,
                    imageUrl = ep.stillUrl.ifBlank { series.posterUrl },
                    streamUrl = ep.streamUrl,
                    startPositionMs = if (ep.id == episode.id) savedPos else 0L
                )
            }
            val target = queue.firstOrNull { it.itemId == episode.id } ?: return@launch
            playerController.playItem(target, queue)
            _overlayScreen.value = OverlayScreen.Player
        }
    }

    fun resumeHistoryItem(entry: WatchProgressEntity) {
        val type = runCatching { ContentType.valueOf(entry.contentType) }.getOrDefault(ContentType.LIVE)
        val startPos = if (type == ContentType.LIVE) 0L else {
            if (entry.durationMs > 0L && entry.positionMs > entry.durationMs - 15_000L) 0L else entry.positionMs
        }
        val item = PlayableItem(
            contentType = type,
            subscriptionId = entry.subscriptionId,
            itemId = entry.itemId,
            title = entry.title,
            subtitle = entry.subtitle,
            imageUrl = entry.imageUrl,
            streamUrl = entry.streamUrl,
            startPositionMs = startPos
        )
        playerController.playItem(item)
        _overlayScreen.value = OverlayScreen.Player
    }

    fun openAddSubscription() {
        _overlayScreen.value = OverlayScreen.SubscriptionEditor(DecryptedSubscriptionForm())
    }

    fun openEditSubscription(id: Long) {
        viewModelScope.launch {
            val form = repository.getDecryptedSubscriptionForm(id) ?: return@launch
            _overlayScreen.value = OverlayScreen.SubscriptionEditor(form)
        }
    }

    fun openChannelEpg(channel: ChannelEntity) {
        _overlayScreen.value = OverlayScreen.ChannelEpgSheet(channel)
    }

    fun openHiddenChannels() {
        _overlayScreen.value = OverlayScreen.HiddenChannels
    }

    fun saveM3uUrlSubscription(id: Long, name: String, url: String, epgUrl: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addOrUpdateM3uUrlSubscription(id, name, url, epgUrl)
            _isBusy.value = false
            res.onSuccess { summary ->
                _overlayScreen.value = OverlayScreen.None
                emitMessage("${summary.channelsCount} ch • ${summary.moviesCount} vod • ${summary.seriesCount} series")
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to sync M3U URL")
            }
        }
    }

    fun importM3uFileSubscription(name: String, uri: Uri, epgUrl: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.importM3uFileSubscription(name, uri, epgUrl)
            _isBusy.value = false
            res.onSuccess { summary ->
                _overlayScreen.value = OverlayScreen.None
                emitMessage("${summary.channelsCount} ch • ${summary.moviesCount} vod • ${summary.seriesCount} series")
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to import M3U file")
            }
        }
    }

    fun saveXtreamSubscription(
        id: Long,
        name: String,
        serverUrl: String,
        username: String,
        password: String,
        epgUrl: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addOrUpdateXtreamSubscription(id, name, serverUrl, username, password, epgUrl)
            _isBusy.value = false
            res.onSuccess { summary ->
                _overlayScreen.value = OverlayScreen.None
                emitMessage("${summary.channelsCount} ch • ${summary.moviesCount} vod • ${summary.seriesCount} series")
            }.onFailure { err ->
                emitMessage(err.message ?: "Failed to connect to Xtream server")
            }
        }
    }

    fun refreshSubscription(id: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncSubscription(id)
            _isBusy.value = false
            res.onSuccess { summary ->
                emitMessage("${summary.channelsCount} ch • ${summary.moviesCount} vod • ${summary.seriesCount} series")
            }.onFailure { err ->
                emitMessage(err.message ?: "Refresh failed")
            }
        }
    }

    fun refreshAllPlaylists(successLabel: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncAllActiveSubscriptions()
            _isBusy.value = false
            res.onSuccess { count -> emitMessage("$successLabel ($count)") }
                .onFailure { err -> emitMessage(err.message ?: "Sync failed") }
        }
    }

    fun refreshAllEpg(successLabel: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.refreshAllEpg()
            _isBusy.value = false
            res.onSuccess { count -> emitMessage("$successLabel ($count)") }
                .onFailure { err -> emitMessage(err.message ?: "EPG sync failed") }
        }
    }

    fun importXmltvFile(uri: Uri, successLabel: String) {
        viewModelScope.launch {
            val targetSub = activeSubscriptions.value.firstOrNull()?.id ?: subscriptions.value.firstOrNull()?.id
            if (targetSub == null) {
                emitMessage("Add a subscription first")
                return@launch
            }
            _isBusy.value = true
            val res = repository.importEpgFromFile(targetSub, uri)
            _isBusy.value = false
            res.onSuccess { count -> emitMessage("$successLabel ($count)") }
                .onFailure { err -> emitMessage(err.message ?: "XMLTV import failed") }
        }
    }

    fun toggleSubscriptionActive(id: Long, active: Boolean) {
        viewModelScope.launch { repository.toggleSubscriptionActive(id, active) }
    }

    fun deleteSubscription(id: Long) {
        viewModelScope.launch {
            repository.deleteSubscription(id)
            if (settings.value.activeSubscriptionId == id) {
                updateSettings { it.copy(activeSubscriptionId = -1L) }
            }
        }
    }

    fun selectActiveSubscriptionFilter(id: Long) {
        updateSettings { it.copy(activeSubscriptionId = id) }
    }

    fun toggleChannelFavorite(channel: ChannelEntity) {
        viewModelScope.launch { repository.toggleChannelFavorite(channel.id, !channel.isFavorite) }
    }

    fun toggleChannelHidden(channel: ChannelEntity, hidden: Boolean) {
        viewModelScope.launch { repository.toggleChannelHidden(channel.id, hidden) }
    }

    fun moveChannelOrder(channel: ChannelEntity, moveUp: Boolean) {
        val list = filteredChannels.value
        val index = list.indexOfFirst { it.id == channel.id }
        if (index < 0) return
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in list.indices) return
        viewModelScope.launch {
            repository.swapChannelOrder(list[index], list[targetIndex])
        }
    }

    fun toggleMovieFavorite(movie: MovieEntity) {
        viewModelScope.launch {
            repository.toggleMovieFavorite(movie.id, !movie.isFavorite)
            val current = _overlayScreen.value
            if (current is OverlayScreen.MovieDetail && current.movie.id == movie.id) {
                _overlayScreen.value = current.copy(movie = current.movie.copy(isFavorite = !movie.isFavorite))
            }
        }
    }

    fun toggleSeriesFavorite(series: SeriesEntity) {
        viewModelScope.launch {
            repository.toggleSeriesFavorite(series.id, !series.isFavorite)
            val current = _overlayScreen.value
            if (current is OverlayScreen.SeriesDetail && current.series.id == series.id) {
                _overlayScreen.value = current.copy(series = current.series.copy(isFavorite = !series.isFavorite))
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun clearCache(doneMessage: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.clearCache()
            _isBusy.value = false
            emitMessage(doneMessage)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsStore.updateSettings(transform) }
    }

    fun toggleChannelViewMode() {
        val next = if (settings.value.channelViewMode == ChannelViewMode.LIST.id) {
            ChannelViewMode.GRID.id
        } else {
            ChannelViewMode.LIST.id
        }
        updateSettings { it.copy(channelViewMode = next) }
    }

    suspend fun exportBackupJson(): String = repository.exportSettingsBackup()

    fun importBackupJson(json: String, successMsg: String) {
        viewModelScope.launch {
            val res = repository.importSettingsBackup(json)
            res.onSuccess { emitMessage(successMsg) }
                .onFailure { err -> emitMessage(err.message ?: "Invalid backup file") }
        }
    }

    fun emitMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }

    companion object {
        fun factory(app: IptvApplication): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    repository = app.repository,
                    settingsStore = app.settingsDataStore,
                    playerController = app.playerController
                ) as T
            }
        }
    }
}
