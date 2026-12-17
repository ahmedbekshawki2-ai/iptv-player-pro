package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.EpisodeEntity
import com.example.data.local.MovieEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.WatchProgressEntity
import com.example.ui.CatalogFilterState
import com.example.ui.components.FilterChipRow
import com.example.ui.components.SearchFieldBar
import com.example.ui.components.formatDurationMs
import com.example.ui.components.tvFocusableBorder
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberGold

@Composable
fun MoviesScreen(
    movies: List<MovieEntity>,
    allMovies: List<MovieEntity>,
    filterState: CatalogFilterState,
    onQueryChange: (String) -> Unit,
    onGenreChange: (String) -> Unit,
    onSelectMovie: (MovieEntity) -> Unit,
    onToggleFavorite: (MovieEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val genres = remember(allMovies) {
        allMovies.map { it.genre.ifBlank { it.category } }.filter { it.isNotBlank() }.distinct().sorted()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "${strings.movies} (${movies.size})",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
        SearchFieldBar(
            query = filterState.query,
            onQueryChange = onQueryChange,
            placeholder = strings.searchMovies,
            testTag = "movies_search_input",
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (genres.size > 1) {
            FilterChipRow(
                items = genres,
                selectedItem = filterState.selectedGenre,
                allLabel = strings.allCategories,
                onSelect = onGenreChange
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (movies.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noMoviesFound,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 136.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("movies_grid"),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(movies, key = { it.id }) { movie ->
                    MediaPosterCard(
                        title = movie.name,
                        posterUrl = movie.posterUrl,
                        year = movie.year,
                        rating = movie.rating,
                        isFavorite = movie.isFavorite,
                        isSeries = false,
                        onClick = { onSelectMovie(movie) },
                        onToggleFavorite = { onToggleFavorite(movie) }
                    )
                }
            }
        }
    }
}

@Composable
fun SeriesScreen(
    seriesList: List<SeriesEntity>,
    allSeries: List<SeriesEntity>,
    filterState: CatalogFilterState,
    onQueryChange: (String) -> Unit,
    onGenreChange: (String) -> Unit,
    onSelectSeries: (SeriesEntity) -> Unit,
    onToggleFavorite: (SeriesEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val genres = remember(allSeries) {
        allSeries.map { it.genre.ifBlank { it.category } }.filter { it.isNotBlank() }.distinct().sorted()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "${strings.series} (${seriesList.size})",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
        SearchFieldBar(
            query = filterState.query,
            onQueryChange = onQueryChange,
            placeholder = strings.searchSeries,
            testTag = "series_search_input",
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (genres.size > 1) {
            FilterChipRow(
                items = genres,
                selectedItem = filterState.selectedGenre,
                allLabel = strings.allCategories,
                onSelect = onGenreChange
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (seriesList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noSeriesFound,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 136.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("series_grid"),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(seriesList, key = { it.id }) { series ->
                    MediaPosterCard(
                        title = series.name,
                        posterUrl = series.posterUrl,
                        year = series.year,
                        rating = series.rating,
                        isFavorite = series.isFavorite,
                        isSeries = true,
                        onClick = { onSelectSeries(series) },
                        onToggleFavorite = { onToggleFavorite(series) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPosterCard(
    title: String,
    posterUrl: String,
    year: String,
    rating: String,
    isFavorite: Boolean,
    isSeries: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .tvFocusableBorder(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (posterUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = posterUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = {
                            PosterFallback(isSeries = isSeries)
                        }
                    )
                } else {
                    PosterFallback(isSeries = isSeries)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
                )

                if (rating.isNotBlank() && rating != "0") {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = rating.take(4),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = strings.favorites,
                        tint = if (isFavorite) AmberGold else Color.White
                    )
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (year.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = year,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterFallback(isSeries: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = if (isSeries) Icons.Filled.Tv else Icons.Filled.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(44.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovieDetailScreen(
    movie: MovieEntity,
    isLoading: Boolean,
    watchProgress: WatchProgressEntity?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(movie.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (movie.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = strings.favorites,
                            tint = if (movie.isFavorite) AmberGold else MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                val heroImg = movie.backdropUrl.ifBlank { movie.posterUrl }
                if (heroImg.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = heroImg,
                        contentDescription = movie.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                            )
                        )
                )
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = movie.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (movie.year.isNotBlank()) {
                        MetaBadge(movie.year)
                    }
                    if (movie.rating.isNotBlank() && movie.rating != "0") {
                        MetaBadge("★ ${movie.rating.take(4)}")
                    }
                    if (movie.duration.isNotBlank()) {
                        MetaBadge(movie.duration)
                    }
                    if (movie.genre.isNotBlank()) {
                        MetaBadge(movie.genre)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                val hasResume = watchProgress != null && watchProgress.positionMs > 10_000L
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("movie_play_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasResume) {
                            "${strings.continueWatching} (${formatDurationMs(watchProgress!!.positionMs)})"
                        } else strings.watchNow,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (isLoading) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(strings.loadingDetails, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (movie.plot.isNotBlank()) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(strings.plot, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = movie.plot,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (movie.director.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("${strings.director}: ${movie.director}", style = MaterialTheme.typography.bodyMedium)
                }
                if (movie.cast.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${strings.cast}: ${movie.cast}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreen(
    series: SeriesEntity,
    episodes: List<EpisodeEntity>,
    isLoading: Boolean,
    onPlayEpisode: (EpisodeEntity, List<EpisodeEntity>) -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onBack)

    val seasons = remember(episodes) { episodes.map { it.seasonNumber }.distinct().sorted() }
    var selectedSeason by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.seasonNumber == selectedSeason }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(series.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (series.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = strings.favorites,
                            tint = if (series.isFavorite) AmberGold else MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    val hero = series.backdropUrl.ifBlank { series.posterUrl }
                    if (hero.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = hero,
                            contentDescription = series.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))
                            )
                    )
                }
            }

            item(key = "meta") {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(series.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (series.year.isNotBlank()) MetaBadge(series.year)
                        if (series.rating.isNotBlank() && series.rating != "0") MetaBadge("★ ${series.rating.take(4)}")
                        if (series.genre.isNotBlank()) MetaBadge(series.genre)
                    }
                    if (series.plot.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = series.plot,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isLoading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.loadingDetails, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (seasons.isNotEmpty()) {
                item(key = "seasons") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(seasons, key = { it }) { seasonNum ->
                            FilterChip(
                                selected = seasonNum == selectedSeason,
                                onClick = { selectedSeason = seasonNum },
                                label = { Text("${strings.season} $seasonNum") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            items(seasonEpisodes, key = { it.id }) { ep ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPlayEpisode(ep, seasonEpisodes) }
                        .tvFocusableBorder(RoundedCornerShape(14.dp)),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = strings.watchNow,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.episode} ${ep.episodeNumber} • ${ep.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ep.overview.isNotBlank()) {
                                Text(
                                    text = ep.overview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (ep.duration.isNotBlank()) {
                                Text(
                                    text = ep.duration,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
