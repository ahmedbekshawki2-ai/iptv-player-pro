package com.example.data.repository

import android.content.Context
import android.net.Uri
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import com.example.data.local.ChannelEntity
import com.example.data.local.ContentType
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.IptvDatabase
import com.example.data.local.MovieEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.SubscriptionEntity
import com.example.data.local.SubscriptionType
import com.example.data.local.WatchProgressEntity
import com.example.data.parser.M3uParseResult
import com.example.data.parser.M3uParser
import com.example.data.parser.XmltvParser
import com.example.data.remote.XtreamApiClient
import com.example.security.CredentialCipher
import com.example.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader

data class DecryptedSubscriptionForm(
    val id: Long = 0L,
    val name: String = "",
    val type: SubscriptionType = SubscriptionType.M3U_URL,
    val m3uUrl: String = "",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val epgUrl: String = "",
    val isActive: Boolean = true
)

data class SyncSummary(
    val subscriptionId: Long,
    val channelsCount: Int,
    val moviesCount: Int,
    val seriesCount: Int,
    val epgProgramsCount: Int = 0
)

class IptvRepository(
    private val context: Context,
    private val db: IptvDatabase,
    private val settingsStore: SettingsDataStore,
    private val cipher: CredentialCipher = CredentialCipher(context),
    private val httpClient: OkHttpClient = XtreamApiClient.defaultClient(),
    private val xtreamClient: XtreamApiClient = XtreamApiClient(httpClient)
) {

    fun observeSubscriptions(): Flow<List<SubscriptionEntity>> = db.subscriptionDao().observeAll()
    fun observeActiveSubscriptions(): Flow<List<SubscriptionEntity>> = db.subscriptionDao().observeActive()
    fun observeVisibleChannels(subscriptionId: Long): Flow<List<ChannelEntity>> =
        db.channelDao().observeVisibleChannels(subscriptionId)
    fun observeHiddenChannels(): Flow<List<ChannelEntity>> = db.channelDao().observeHiddenChannels()
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>> = db.channelDao().observeFavoriteChannels()
    fun observeMovies(subscriptionId: Long): Flow<List<MovieEntity>> = db.movieDao().observeMovies(subscriptionId)
    fun observeFavoriteMovies(): Flow<List<MovieEntity>> = db.movieDao().observeFavoriteMovies()
    fun observeSeries(subscriptionId: Long): Flow<List<SeriesEntity>> = db.seriesDao().observeSeries(subscriptionId)
    fun observeFavoriteSeries(): Flow<List<SeriesEntity>> = db.seriesDao().observeFavoriteSeries()
    fun observeEpisodes(subscriptionId: Long, seriesId: String): Flow<List<EpisodeEntity>> =
        db.episodeDao().observeEpisodes(subscriptionId, seriesId)
    fun observeWatchHistory(): Flow<List<WatchProgressEntity>> = db.watchProgressDao().observeHistory()
    fun observeEpgWindow(windowStart: Long, windowEnd: Long): Flow<List<EpgProgramEntity>> =
        db.epgDao().observeProgramsInWindow(windowStart, windowEnd)
    fun observeChannelEpg(epgChannelId: String, nowMillis: Long): Flow<List<EpgProgramEntity>> =
        db.epgDao().observeChannelSchedule(epgChannelId, nowMillis)

    suspend fun getDecryptedSubscriptionForm(id: Long): DecryptedSubscriptionForm? = withContext(Dispatchers.IO) {
        val entity = db.subscriptionDao().getById(id) ?: return@withContext null
        DecryptedSubscriptionForm(
            id = entity.id,
            name = entity.name,
            type = runCatching { SubscriptionType.valueOf(entity.type) }.getOrDefault(SubscriptionType.M3U_URL),
            m3uUrl = cipher.decrypt(entity.m3uUrlEncrypted),
            serverUrl = cipher.decrypt(entity.serverUrlEncrypted),
            username = cipher.decrypt(entity.usernameEncrypted),
            password = cipher.decrypt(entity.passwordEncrypted),
            epgUrl = entity.epgUrl,
            isActive = entity.isActive
        )
    }

    suspend fun addOrUpdateM3uUrlSubscription(
        id: Long = 0L,
        name: String,
        rawUrl: String,
        epgUrl: String = ""
    ): Result<SyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim().ifBlank { throw IllegalArgumentException("Subscription name is required") }
            val cleanUrl = rawUrl.trim()
            if (!UrlValidator.isValidHttpUrl(cleanUrl)) {
                throw IllegalArgumentException("Invalid M3U/M3U8 URL. Must start with http:// or https://")
            }
            val cleanEpg = epgUrl.trim().takeIf { it.isNotEmpty() && UrlValidator.isValidHttpUrl(it) }.orEmpty()

            val existing = if (id > 0L) db.subscriptionDao().getById(id) else null
            val entity = (existing ?: SubscriptionEntity(name = cleanName, type = SubscriptionType.M3U_URL.name))
                .copy(
                    name = cleanName,
                    type = SubscriptionType.M3U_URL.name,
                    m3uUrlEncrypted = cipher.encrypt(cleanUrl),
                    epgUrl = cleanEpg,
                    isActive = existing?.isActive ?: true
                )
            val savedId = if (existing == null) db.subscriptionDao().insert(entity) else {
                db.subscriptionDao().update(entity)
                entity.id
            }
            syncSubscriptionInternal(savedId)
        }
    }

    suspend fun importM3uFileSubscription(
        name: String,
        fileUri: Uri,
        epgUrl: String = ""
    ): Result<SyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim().ifBlank { "M3U Playlist" }
            val parsed = context.contentResolver.openInputStream(fileUri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                    M3uParser.parse(reader)
                }
            } ?: throw IOException("Unable to read selected M3U file")

            if (parsed.channels.isEmpty() && parsed.movies.isEmpty() && parsed.episodes.isEmpty()) {
                throw IllegalArgumentException("No valid streams found in the selected M3U file")
            }

            val resolvedEpg = epgUrl.trim().takeIf { UrlValidator.isValidHttpUrl(it) }
                ?: parsed.epgUrl
            val entity = SubscriptionEntity(
                name = cleanName,
                type = SubscriptionType.M3U_FILE.name,
                epgUrl = resolvedEpg,
                isActive = true,
                status = "Local File",
                lastSyncedAt = System.currentTimeMillis()
            )
            val savedId = db.subscriptionDao().insert(entity)
            persistM3uParsedData(savedId, parsed, resolvedEpg)
        }
    }

    suspend fun addOrUpdateXtreamSubscription(
        id: Long = 0L,
        name: String,
        rawServerUrl: String,
        username: String,
        password: String,
        customEpgUrl: String = ""
    ): Result<SyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim().ifBlank { throw IllegalArgumentException("Subscription name is required") }
            val normalizedServer = UrlValidator.normalizeServerUrl(rawServerUrl)
                ?: throw IllegalArgumentException("Invalid Server URL")
            val cleanUser = username.trim().ifBlank { throw IllegalArgumentException("Username is required") }
            val cleanPass = password.trim().ifBlank { throw IllegalArgumentException("Password is required") }
            val cleanEpg = customEpgUrl.trim().takeIf { UrlValidator.isValidHttpUrl(it) }.orEmpty()

            val existing = if (id > 0L) db.subscriptionDao().getById(id) else null
            val entity = (existing ?: SubscriptionEntity(name = cleanName, type = SubscriptionType.XTREAM.name))
                .copy(
                    name = cleanName,
                    type = SubscriptionType.XTREAM.name,
                    serverUrlEncrypted = cipher.encrypt(normalizedServer),
                    usernameEncrypted = cipher.encrypt(cleanUser),
                    passwordEncrypted = cipher.encrypt(cleanPass),
                    epgUrl = cleanEpg,
                    isActive = existing?.isActive ?: true
                )
            val savedId = if (existing == null) db.subscriptionDao().insert(entity) else {
                db.subscriptionDao().update(entity)
                entity.id
            }
            syncSubscriptionInternal(savedId)
        }
    }

    suspend fun syncSubscription(subscriptionId: Long): Result<SyncSummary> = withContext(Dispatchers.IO) {
        runCatching { syncSubscriptionInternal(subscriptionId) }
    }

    suspend fun syncAllActiveSubscriptions(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val active = db.subscriptionDao().getAllOnce().filter { it.isActive }
            var synced = 0
            for (sub in active) {
                if (sub.type != SubscriptionType.M3U_FILE.name) {
                    runCatching { syncSubscriptionInternal(sub.id) }.onSuccess { synced++ }
                }
            }
            synced
        }
    }

    private suspend fun syncSubscriptionInternal(subscriptionId: Long): SyncSummary {
        val sub = db.subscriptionDao().getById(subscriptionId)
            ?: throw IllegalArgumentException("Subscription not found")
        val type = runCatching { SubscriptionType.valueOf(sub.type) }.getOrDefault(SubscriptionType.M3U_URL)

        return when (type) {
            SubscriptionType.M3U_URL -> {
                val url = cipher.decrypt(sub.m3uUrlEncrypted)
                if (!UrlValidator.isValidHttpUrl(url)) {
                    throw IllegalArgumentException("Stored M3U URL is invalid")
                }
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "IPTVPlayerPro/1.0 (Android)")
                    .build()
                val parsed = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Playlist server returned HTTP ${response.code}")
                    }
                    val stream = response.body?.byteStream() ?: throw IOException("Empty playlist response")
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                        M3uParser.parse(reader)
                    }
                }
                if (parsed.channels.isEmpty() && parsed.movies.isEmpty() && parsed.episodes.isEmpty()) {
                    throw IOException("Playlist contained no valid playable streams")
                }
                val resolvedEpg = sub.epgUrl.ifBlank { parsed.epgUrl }
                persistM3uParsedData(subscriptionId, parsed, resolvedEpg)
            }

            SubscriptionType.XTREAM -> {
                val server = cipher.decrypt(sub.serverUrlEncrypted)
                val user = cipher.decrypt(sub.usernameEncrypted)
                val pass = cipher.decrypt(sub.passwordEncrypted)
                val payload = xtreamClient.syncAll(subscriptionId, server, user, pass)

                // Preserve user preferences (favorites, hidden, sort order)
                val existingChannels = db.channelDao().getBySubscription(subscriptionId)
                val favChannels = existingChannels.filter { it.isFavorite }.map { it.streamId.ifBlank { it.streamUrl } }.toSet()
                val hiddenChannels = existingChannels.filter { it.isHidden }.map { it.streamId.ifBlank { it.streamUrl } }.toSet()
                val favMovies = db.movieDao().getFavoriteStreamIds(subscriptionId).toSet()
                val favSeries = db.seriesDao().getFavoriteSeriesIds(subscriptionId).toSet()

                val mergedChannels = payload.channels.map { ch ->
                    val key = ch.streamId.ifBlank { ch.streamUrl }
                    ch.copy(
                        isFavorite = key in favChannels,
                        isHidden = key in hiddenChannels
                    )
                }
                val mergedMovies = payload.movies.map { m -> m.copy(isFavorite = m.streamId in favMovies) }
                val mergedSeries = payload.series.map { s -> s.copy(isFavorite = s.seriesId in favSeries) }

                db.channelDao().deleteBySubscription(subscriptionId)
                mergedChannels.chunked(BATCH_SIZE).forEach { db.channelDao().insertAll(it) }

                db.movieDao().deleteBySubscription(subscriptionId)
                mergedMovies.chunked(BATCH_SIZE).forEach { db.movieDao().insertAll(it) }

                db.seriesDao().deleteBySubscription(subscriptionId)
                mergedSeries.chunked(BATCH_SIZE).forEach { db.seriesDao().insertAll(it) }

                val epgUrl = sub.epgUrl.ifBlank { payload.accountInfo.epgUrl }
                db.subscriptionDao().update(
                    sub.copy(
                        status = payload.accountInfo.status,
                        expirationDateMillis = payload.accountInfo.expirationDateMillis,
                        activeConnections = payload.accountInfo.activeConnections,
                        maxConnections = payload.accountInfo.maxConnections,
                        epgUrl = epgUrl,
                        channelCount = mergedChannels.size,
                        movieCount = mergedMovies.size,
                        seriesCount = mergedSeries.size,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                )

                SyncSummary(
                    subscriptionId = subscriptionId,
                    channelsCount = mergedChannels.size,
                    moviesCount = mergedMovies.size,
                    seriesCount = mergedSeries.size
                )
            }

            SubscriptionType.M3U_FILE -> {
                val count = db.channelDao().countBySubscription(subscriptionId)
                SyncSummary(subscriptionId, count, sub.movieCount, sub.seriesCount)
            }
        }
    }

    private suspend fun persistM3uParsedData(
        subscriptionId: Long,
        parsed: M3uParseResult,
        resolvedEpgUrl: String
    ): SyncSummary {
        val existing = db.channelDao().getBySubscription(subscriptionId)
        val favUrls = existing.filter { it.isFavorite }.map { it.streamUrl }.toSet()
        val hiddenUrls = existing.filter { it.isHidden }.map { it.streamUrl }.toSet()

        val channels = parsed.channels.mapIndexed { index, item ->
            ChannelEntity(
                subscriptionId = subscriptionId,
                streamId = "m3u_$index",
                name = item.name,
                logoUrl = item.logoUrl,
                streamUrl = item.streamUrl,
                category = item.category,
                country = item.country,
                epgChannelId = item.epgChannelId,
                isFavorite = item.streamUrl in favUrls,
                isHidden = item.streamUrl in hiddenUrls,
                sortOrder = index
            )
        }

        val movies = parsed.movies.mapIndexed { index, item ->
            MovieEntity(
                subscriptionId = subscriptionId,
                streamId = "m3u_vod_$index",
                name = item.name,
                posterUrl = item.logoUrl,
                streamUrl = item.streamUrl,
                category = item.category,
                genre = item.category,
                year = item.year
            )
        }

        val groupedSeries = parsed.episodes.groupBy { it.seriesName.ifBlank { it.name } }
        val seriesList = mutableListOf<SeriesEntity>()
        val episodeList = mutableListOf<EpisodeEntity>()
        var seriesIdx = 0
        groupedSeries.forEach { (seriesTitle, eps) ->
            val sid = "m3u_series_${seriesIdx++}"
            val first = eps.first()
            seriesList.add(
                SeriesEntity(
                    subscriptionId = subscriptionId,
                    seriesId = sid,
                    name = seriesTitle,
                    posterUrl = first.logoUrl,
                    category = first.category,
                    genre = first.category,
                    year = first.year
                )
            )
            eps.forEachIndexed { epIdx, ep ->
                episodeList.add(
                    EpisodeEntity(
                        subscriptionId = subscriptionId,
                        seriesId = sid,
                        episodeStreamId = "${sid}_$epIdx",
                        seasonNumber = ep.seasonNumber,
                        episodeNumber = ep.episodeNumber,
                        title = ep.name,
                        streamUrl = ep.streamUrl,
                        stillUrl = ep.logoUrl
                    )
                )
            }
        }

        db.channelDao().deleteBySubscription(subscriptionId)
        channels.chunked(BATCH_SIZE).forEach { db.channelDao().insertAll(it) }

        db.movieDao().deleteBySubscription(subscriptionId)
        movies.chunked(BATCH_SIZE).forEach { db.movieDao().insertAll(it) }

        db.seriesDao().deleteBySubscription(subscriptionId)
        seriesList.chunked(BATCH_SIZE).forEach { db.seriesDao().insertAll(it) }
        episodeList.chunked(BATCH_SIZE).forEach { db.episodeDao().insertAll(it) }

        db.subscriptionDao().getById(subscriptionId)?.let { sub ->
            db.subscriptionDao().update(
                sub.copy(
                    epgUrl = resolvedEpgUrl,
                    channelCount = channels.size,
                    movieCount = movies.size,
                    seriesCount = seriesList.size,
                    status = "Active",
                    lastSyncedAt = System.currentTimeMillis()
                )
            )
        }

        return SyncSummary(
            subscriptionId = subscriptionId,
            channelsCount = channels.size,
            moviesCount = movies.size,
            seriesCount = seriesList.size
        )
    }

    suspend fun loadMovieDetailsIfNeeded(movie: MovieEntity): MovieEntity = withContext(Dispatchers.IO) {
        if (movie.plot.isNotBlank() && movie.duration.isNotBlank()) return@withContext movie
        val sub = db.subscriptionDao().getById(movie.subscriptionId) ?: return@withContext movie
        if (sub.type != SubscriptionType.XTREAM.name) return@withContext movie

        val server = cipher.decrypt(sub.serverUrlEncrypted)
        val user = cipher.decrypt(sub.usernameEncrypted)
        val pass = cipher.decrypt(sub.passwordEncrypted)
        val details = xtreamClient.fetchMovieDetails(server, user, pass, movie.streamId) ?: return@withContext movie
        val updated = movie.copy(
            plot = details.plot.ifBlank { movie.plot },
            cast = details.cast.ifBlank { movie.cast },
            director = details.director.ifBlank { movie.director },
            genre = details.genre.ifBlank { movie.genre },
            year = details.year.ifBlank { movie.year },
            rating = details.rating.ifBlank { movie.rating },
            duration = details.duration.ifBlank { movie.duration },
            backdropUrl = details.backdropUrl.ifBlank { movie.backdropUrl }
        )
        db.movieDao().update(updated)
        updated
    }

    suspend fun loadSeriesDetailsAndEpisodes(series: SeriesEntity): SeriesEntity = withContext(Dispatchers.IO) {
        val sub = db.subscriptionDao().getById(series.subscriptionId) ?: return@withContext series
        if (sub.type != SubscriptionType.XTREAM.name) return@withContext series

        val server = cipher.decrypt(sub.serverUrlEncrypted)
        val user = cipher.decrypt(sub.usernameEncrypted)
        val pass = cipher.decrypt(sub.passwordEncrypted)
        val details = xtreamClient.fetchSeriesDetails(
            subscriptionId = series.subscriptionId,
            rawServerUrl = server,
            username = user,
            password = pass,
            seriesId = series.seriesId
        ) ?: return@withContext series

        if (details.episodes.isNotEmpty()) {
            db.episodeDao().deleteForSeries(series.subscriptionId, series.seriesId)
            details.episodes.chunked(BATCH_SIZE).forEach { db.episodeDao().insertAll(it) }
        }

        val updated = series.copy(
            plot = details.plot.ifBlank { series.plot },
            cast = details.cast.ifBlank { series.cast },
            director = details.director.ifBlank { series.director },
            genre = details.genre.ifBlank { series.genre },
            year = details.year.ifBlank { series.year },
            rating = details.rating.ifBlank { series.rating },
            backdropUrl = details.backdropUrl.ifBlank { series.backdropUrl }
        )
        db.seriesDao().update(updated)
        updated
    }

    suspend fun syncEpgFromUrl(subscriptionId: Long, epgUrl: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!UrlValidator.isValidHttpUrl(epgUrl)) {
                throw IllegalArgumentException("Invalid XMLTV EPG URL")
            }
            val offsetMinutes = settingsStore.getCurrentSettings().epgTimeOffsetMinutes
            val request = Request.Builder()
                .url(epgUrl.trim())
                .header("User-Agent", "IPTVPlayerPro/1.0 (Android)")
                .build()
            val programs = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("EPG server returned HTTP ${response.code}")
                val stream = response.body?.byteStream() ?: throw IOException("Empty EPG response")
                XmltvParser.parse(stream, subscriptionId, offsetMinutes)
            }
            db.epgDao().deleteBySubscription(subscriptionId)
            programs.chunked(BATCH_SIZE).forEach { db.epgDao().insertAll(it) }
            programs.size
        }
    }

    suspend fun importEpgFromFile(subscriptionId: Long, fileUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val offsetMinutes = settingsStore.getCurrentSettings().epgTimeOffsetMinutes
            val programs = context.contentResolver.openInputStream(fileUri)?.use { stream ->
                XmltvParser.parse(stream, subscriptionId, offsetMinutes)
            } ?: throw IOException("Unable to read XMLTV file")
            db.epgDao().deleteBySubscription(subscriptionId)
            programs.chunked(BATCH_SIZE).forEach { db.epgDao().insertAll(it) }
            programs.size
        }
    }

    suspend fun refreshAllEpg(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsStore.getCurrentSettings()
            val subs = db.subscriptionDao().getAllOnce().filter { it.isActive }
            var total = 0
            for (sub in subs) {
                val url = sub.epgUrl.ifBlank { settings.customEpgUrl }
                if (UrlValidator.isValidHttpUrl(url)) {
                    syncEpgFromUrl(sub.id, url).onSuccess { total += it }
                }
            }
            if (total == 0 && subs.isNotEmpty() && UrlValidator.isValidHttpUrl(settings.customEpgUrl)) {
                syncEpgFromUrl(subs.first().id, settings.customEpgUrl).onSuccess { total += it }
            }
            total
        }
    }

    suspend fun toggleSubscriptionActive(id: Long, active: Boolean) = withContext(Dispatchers.IO) {
        db.subscriptionDao().setActive(id, active)
    }

    suspend fun deleteSubscription(id: Long) = withContext(Dispatchers.IO) {
        db.subscriptionDao().deleteById(id)
    }

    suspend fun toggleChannelFavorite(channelId: Long, favorite: Boolean) = withContext(Dispatchers.IO) {
        db.channelDao().setFavorite(channelId, favorite)
    }

    suspend fun toggleChannelHidden(channelId: Long, hidden: Boolean) = withContext(Dispatchers.IO) {
        db.channelDao().setHidden(channelId, hidden)
    }

    suspend fun swapChannelOrder(first: ChannelEntity, second: ChannelEntity) = withContext(Dispatchers.IO) {
        db.channelDao().updateSortOrder(first.id, second.sortOrder)
        db.channelDao().updateSortOrder(second.id, first.sortOrder)
    }

    suspend fun toggleMovieFavorite(movieId: Long, favorite: Boolean) = withContext(Dispatchers.IO) {
        db.movieDao().setFavorite(movieId, favorite)
    }

    suspend fun toggleSeriesFavorite(seriesId: Long, favorite: Boolean) = withContext(Dispatchers.IO) {
        db.seriesDao().setFavorite(seriesId, favorite)
    }

    suspend fun recordWatchProgress(
        contentType: ContentType,
        subscriptionId: Long,
        itemId: Long,
        title: String,
        subtitle: String,
        imageUrl: String,
        streamUrl: String,
        positionMs: Long,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val key = "${contentType.name.lowercase()}:$itemId"
        db.watchProgressDao().upsert(
            WatchProgressEntity(
                contentKey = key,
                subscriptionId = subscriptionId,
                contentType = contentType.name,
                itemId = itemId,
                title = title,
                subtitle = subtitle,
                imageUrl = imageUrl,
                streamUrl = streamUrl,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                updatedAt = now
            )
        )
        if (contentType == ContentType.LIVE) {
            db.channelDao().updateLastWatched(itemId, now)
            settingsStore.updateSettings { it.copy(lastPlayedChannelId = itemId) }
        }
    }

    suspend fun getSavedPositionMs(contentType: ContentType, itemId: Long): Long = withContext(Dispatchers.IO) {
        val key = "${contentType.name.lowercase()}:$itemId"
        val entry = db.watchProgressDao().getByKey(key) ?: return@withContext 0L
        if (entry.durationMs > 0L && entry.positionMs > entry.durationMs - 15_000L) {
            0L // Already near the end
        } else {
            entry.positionMs
        }
    }

    suspend fun getChannelById(id: Long): ChannelEntity? = withContext(Dispatchers.IO) {
        db.channelDao().getById(id)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        db.watchProgressDao().clearAll()
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearCache(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            db.epgDao().clearAll()
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.name != "iptv_player_pro.db") {
                    file.deleteRecursively()
                }
            }
            Unit
        }
    }

    suspend fun exportSettingsBackup(): String = withContext(Dispatchers.IO) {
        val subs = db.subscriptionDao().getAllOnce()
        settingsStore.exportBackupJson(subs)
    }

    suspend fun importSettingsBackup(json: String) = withContext(Dispatchers.IO) {
        settingsStore.importBackupJson(json)
    }

    companion object {
        private const val BATCH_SIZE = 500
    }
}
