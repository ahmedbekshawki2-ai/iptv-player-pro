package com.example.data.remote

import com.example.data.local.ChannelEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.MovieEntity
import com.example.data.local.SeriesEntity
import com.example.data.parser.M3uParser
import com.example.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class XtreamAccountInfo(
    val status: String,
    val expirationDateMillis: Long?,
    val activeConnections: Int?,
    val maxConnections: Int?,
    val preferredLiveExtension: String,
    val epgUrl: String
)

data class XtreamMovieDetails(
    val plot: String,
    val cast: String,
    val director: String,
    val genre: String,
    val year: String,
    val rating: String,
    val duration: String,
    val backdropUrl: String
)

data class XtreamSeriesDetails(
    val plot: String,
    val cast: String,
    val director: String,
    val genre: String,
    val year: String,
    val rating: String,
    val backdropUrl: String,
    val episodes: List<EpisodeEntity>
)

data class XtreamSyncPayload(
    val accountInfo: XtreamAccountInfo,
    val channels: List<ChannelEntity>,
    val movies: List<MovieEntity>,
    val series: List<SeriesEntity>
)

/**
 * Real Xtream Codes API client (player_api.php & xmltv.php).
 * Never logs credentials, sanitizes URLs on error, and retries transient network drops.
 */
class XtreamApiClient(
    private val httpClient: OkHttpClient = defaultClient()
) {

    suspend fun syncAll(
        subscriptionId: Long,
        rawServerUrl: String,
        username: String,
        password: String
    ): XtreamSyncPayload = withContext(Dispatchers.IO) {
        val baseUrl = UrlValidator.normalizeServerUrl(rawServerUrl)
            ?: throw IllegalArgumentException("Invalid server URL")

        val authJson = fetchJsonObject(buildPlayerApiUrl(baseUrl, username, password, null))
        val userInfo = authJson.optJSONObject("user_info")
            ?: throw IOException("Authentication failed: server returned invalid response")

        val authFlag = userInfo.optString("auth", "0")
        if (authFlag == "0" || authFlag.equals("false", ignoreCase = true)) {
            throw IOException("Invalid Xtream username or password")
        }

        val status = userInfo.optString("status", "Active").ifBlank { "Active" }
        val expSeconds = userInfo.optString("exp_date", "").toLongOrNull()
        val expMillis = expSeconds?.takeIf { it > 0L }?.times(1000L)
        val activeCons = userInfo.optString("active_cons", "").toIntOrNull()
        val maxCons = userInfo.optString("max_connections", "").toIntOrNull()
        val allowedFormats = mutableListOf<String>()
        userInfo.optJSONArray("allowed_output_formats")?.let { arr ->
            for (i in 0 until arr.length()) {
                allowedFormats.add(arr.optString(i).lowercase())
            }
        }
        val liveExt = when {
            "m3u8" in allowedFormats -> "m3u8"
            "ts" in allowedFormats -> "ts"
            else -> "m3u8"
        }

        val epgUrl = buildXmltvUrl(baseUrl, username, password)
        val accountInfo = XtreamAccountInfo(
            status = status,
            expirationDateMillis = expMillis,
            activeConnections = activeCons,
            maxConnections = maxCons,
            preferredLiveExtension = liveExt,
            epgUrl = epgUrl
        )

        val liveCatMap = fetchCategoryMap(baseUrl, username, password, "get_live_categories")
        val vodCatMap = fetchCategoryMap(baseUrl, username, password, "get_vod_categories")
        val seriesCatMap = fetchCategoryMap(baseUrl, username, password, "get_series_categories")

        val liveArray = runCatching {
            fetchJsonArray(buildPlayerApiUrl(baseUrl, username, password, "get_live_streams"))
        }.getOrDefault(JSONArray())

        val channels = parseLiveStreams(
            array = liveArray,
            subscriptionId = subscriptionId,
            baseUrl = baseUrl,
            username = username,
            password = password,
            liveExt = liveExt,
            categoryMap = liveCatMap
        )

        val vodArray = runCatching {
            fetchJsonArray(buildPlayerApiUrl(baseUrl, username, password, "get_vod_streams"))
        }.getOrDefault(JSONArray())

        val movies = parseVodStreams(
            array = vodArray,
            subscriptionId = subscriptionId,
            baseUrl = baseUrl,
            username = username,
            password = password,
            categoryMap = vodCatMap
        )

        val seriesArray = runCatching {
            fetchJsonArray(buildPlayerApiUrl(baseUrl, username, password, "get_series"))
        }.getOrDefault(JSONArray())

        val series = parseSeriesList(
            array = seriesArray,
            subscriptionId = subscriptionId,
            categoryMap = seriesCatMap
        )

        XtreamSyncPayload(
            accountInfo = accountInfo,
            channels = channels,
            movies = movies,
            series = series
        )
    }

    suspend fun fetchMovieDetails(
        rawServerUrl: String,
        username: String,
        password: String,
        vodId: String
    ): XtreamMovieDetails? = withContext(Dispatchers.IO) {
        val baseUrl = UrlValidator.normalizeServerUrl(rawServerUrl) ?: return@withContext null
        val url = buildPlayerApiUrl(baseUrl, username, password, "get_vod_info", mapOf("vod_id" to vodId))
        val root = runCatching { fetchJsonObject(url) }.getOrNull() ?: return@withContext null
        val info = root.optJSONObject("info") ?: return@withContext null
        val backdrop = extractBackdrop(info)
        XtreamMovieDetails(
            plot = info.optString("plot", info.optString("description", "")).trim(),
            cast = info.optString("cast", info.optString("actors", "")).trim(),
            director = info.optString("director", "").trim(),
            genre = info.optString("genre", "").trim(),
            year = info.optString("releasedate", info.optString("releaseDate", "")).take(4),
            rating = info.optString("rating", "").trim(),
            duration = info.optString("duration", "").trim(),
            backdropUrl = backdrop
        )
    }

    suspend fun fetchSeriesDetails(
        subscriptionId: Long,
        rawServerUrl: String,
        username: String,
        password: String,
        seriesId: String
    ): XtreamSeriesDetails? = withContext(Dispatchers.IO) {
        val baseUrl = UrlValidator.normalizeServerUrl(rawServerUrl) ?: return@withContext null
        val url = buildPlayerApiUrl(baseUrl, username, password, "get_series_info", mapOf("series_id" to seriesId))
        val root = runCatching { fetchJsonObject(url) }.getOrNull() ?: return@withContext null
        val info = root.optJSONObject("info") ?: JSONObject()
        val episodesNode = root.optJSONObject("episodes")

        val episodes = mutableListOf<EpisodeEntity>()
        if (episodesNode != null) {
            val seasonKeys = episodesNode.keys()
            while (seasonKeys.hasNext()) {
                val seasonKey = seasonKeys.next()
                val seasonNum = seasonKey.toIntOrNull() ?: 1
                val epArray = episodesNode.optJSONArray(seasonKey) ?: continue
                for (i in 0 until epArray.length()) {
                    val obj = epArray.optJSONObject(i) ?: continue
                    val epId = obj.optString("id", "").trim()
                    if (epId.isEmpty()) continue
                    val ext = obj.optString("container_extension", "mp4").ifBlank { "mp4" }
                    val epNum = obj.optString("episode_num", "${i + 1}").toIntOrNull() ?: (i + 1)
                    val title = obj.optString("title", "Episode $epNum").ifBlank { "Episode $epNum" }
                    val epInfo = obj.optJSONObject("info")
                    val overview = epInfo?.optString("plot", "")?.trim().orEmpty()
                    val duration = epInfo?.optString("duration", "")?.trim().orEmpty()
                    val still = epInfo?.optString("movie_image", "")?.trim().orEmpty()
                    val streamUrl = "$baseUrl/series/$username/$password/$epId.$ext"
                    if (UrlValidator.isSafeStreamUrl(streamUrl)) {
                        episodes.add(
                            EpisodeEntity(
                                subscriptionId = subscriptionId,
                                seriesId = seriesId,
                                episodeStreamId = epId,
                                seasonNumber = seasonNum,
                                episodeNumber = epNum,
                                title = title,
                                overview = overview,
                                streamUrl = streamUrl,
                                containerExtension = ext,
                                duration = duration,
                                stillUrl = if (UrlValidator.isValidHttpUrl(still)) still else ""
                            )
                        )
                    }
                }
            }
        }

        XtreamSeriesDetails(
            plot = info.optString("plot", "").trim(),
            cast = info.optString("cast", "").trim(),
            director = info.optString("director", "").trim(),
            genre = info.optString("genre", "").trim(),
            year = info.optString("releaseDate", info.optString("releasedate", "")).take(4),
            rating = info.optString("rating", "").trim(),
            backdropUrl = extractBackdrop(info),
            episodes = episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        )
    }

    private suspend fun fetchCategoryMap(
        baseUrl: String,
        username: String,
        password: String,
        action: String
    ): Map<String, String> {
        val array = runCatching {
            fetchJsonArray(buildPlayerApiUrl(baseUrl, username, password, action))
        }.getOrDefault(JSONArray())
        val map = HashMap<String, String>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("category_id", "")
            val name = obj.optString("category_name", "")
            if (id.isNotEmpty() && name.isNotEmpty()) {
                map[id] = name.trim()
            }
        }
        return map
    }

    private fun parseLiveStreams(
        array: JSONArray,
        subscriptionId: Long,
        baseUrl: String,
        username: String,
        password: String,
        liveExt: String,
        categoryMap: Map<String, String>
    ): List<ChannelEntity> {
        val result = ArrayList<ChannelEntity>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val streamId = obj.optString("stream_id", "").trim()
            val name = obj.optString("name", "").trim()
            if (streamId.isEmpty() || name.isEmpty()) continue

            val categoryId = obj.optString("category_id", "")
            val categoryName = categoryMap[categoryId] ?: "Live TV"
            val icon = obj.optString("stream_icon", "").trim()
            val epgId = obj.optString("epg_channel_id", "").trim()
            val streamUrl = "$baseUrl/live/$username/$password/$streamId.$liveExt"
            if (!UrlValidator.isSafeStreamUrl(streamUrl)) continue

            result.add(
                ChannelEntity(
                    subscriptionId = subscriptionId,
                    streamId = streamId,
                    name = name,
                    logoUrl = if (UrlValidator.isValidHttpUrl(icon)) icon else "",
                    streamUrl = streamUrl,
                    category = categoryName,
                    country = M3uParser.detectCountry("", categoryName, name),
                    epgChannelId = epgId,
                    sortOrder = i
                )
            )
        }
        return result
    }

    private fun parseVodStreams(
        array: JSONArray,
        subscriptionId: Long,
        baseUrl: String,
        username: String,
        password: String,
        categoryMap: Map<String, String>
    ): List<MovieEntity> {
        val result = ArrayList<MovieEntity>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val streamId = obj.optString("stream_id", "").trim()
            val name = obj.optString("name", "").trim()
            if (streamId.isEmpty() || name.isEmpty()) continue

            val ext = obj.optString("container_extension", "mp4").ifBlank { "mp4" }
            val categoryId = obj.optString("category_id", "")
            val categoryName = categoryMap[categoryId] ?: "Movies"
            val poster = obj.optString("stream_icon", "").trim()
            val rating = obj.optString("rating", "").trim()
            val added = obj.optString("added", "").toLongOrNull()?.times(1000L) ?: System.currentTimeMillis()
            val year = Regex("""\b(19\d{2}|20\d{2})\b""").find(name)?.value.orEmpty()
            val streamUrl = "$baseUrl/movie/$username/$password/$streamId.$ext"
            if (!UrlValidator.isSafeStreamUrl(streamUrl)) continue

            result.add(
                MovieEntity(
                    subscriptionId = subscriptionId,
                    streamId = streamId,
                    name = name,
                    posterUrl = if (UrlValidator.isValidHttpUrl(poster)) poster else "",
                    streamUrl = streamUrl,
                    containerExtension = ext,
                    category = categoryName,
                    genre = categoryName,
                    year = year,
                    rating = rating,
                    addedAt = added
                )
            )
        }
        return result
    }

    private fun parseSeriesList(
        array: JSONArray,
        subscriptionId: Long,
        categoryMap: Map<String, String>
    ): List<SeriesEntity> {
        val result = ArrayList<SeriesEntity>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val seriesId = obj.optString("series_id", "").trim()
            val name = obj.optString("name", "").trim()
            if (seriesId.isEmpty() || name.isEmpty()) continue

            val categoryId = obj.optString("category_id", "")
            val categoryName = categoryMap[categoryId] ?: "Series"
            val cover = obj.optString("cover", "").trim()
            val backdrop = extractBackdrop(obj)
            val plot = obj.optString("plot", "").trim()
            val cast = obj.optString("cast", "").trim()
            val director = obj.optString("director", "").trim()
            val genre = obj.optString("genre", categoryName).ifBlank { categoryName }
            val year = obj.optString("releaseDate", obj.optString("releasedate", "")).take(4)
            val rating = obj.optString("rating", "").trim()
            val lastMod = obj.optString("last_modified", "").toLongOrNull()?.times(1000L) ?: System.currentTimeMillis()

            result.add(
                SeriesEntity(
                    subscriptionId = subscriptionId,
                    seriesId = seriesId,
                    name = name,
                    posterUrl = if (UrlValidator.isValidHttpUrl(cover)) cover else "",
                    backdropUrl = backdrop,
                    category = categoryName,
                    genre = genre,
                    year = year,
                    rating = rating,
                    plot = plot,
                    cast = cast,
                    director = director,
                    lastModified = lastMod
                )
            )
        }
        return result
    }

    private fun extractBackdrop(obj: JSONObject): String {
        val arr = obj.optJSONArray("backdrop_path")
        if (arr != null && arr.length() > 0) {
            val first = arr.optString(0, "").trim()
            if (UrlValidator.isValidHttpUrl(first)) return first
        }
        val single = obj.optString("backdrop_path", "").trim()
        return if (UrlValidator.isValidHttpUrl(single)) single else ""
    }

    fun buildPlayerApiUrl(
        baseUrl: String,
        username: String,
        password: String,
        action: String?,
        extraParams: Map<String, String> = emptyMap()
    ): String {
        val parsed = "$baseUrl/player_api.php".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid server URL")
        val builder = parsed.newBuilder()
            .addQueryParameter("username", username)
            .addQueryParameter("password", password)
        if (!action.isNullOrBlank()) {
            builder.addQueryParameter("action", action)
        }
        extraParams.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    fun buildXmltvUrl(baseUrl: String, username: String, password: String): String {
        val parsed = "$baseUrl/xmltv.php".toHttpUrlOrNull() ?: return ""
        return parsed.newBuilder()
            .addQueryParameter("username", username)
            .addQueryParameter("password", password)
            .build()
            .toString()
    }

    private suspend fun fetchJsonObject(url: String): JSONObject {
        val body = executeWithRetry(url)
        return JSONObject(body)
    }

    private suspend fun fetchJsonArray(url: String): JSONArray {
        val body = executeWithRetry(url)
        val trimmed = body.trim()
        return if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray()
    }

    private suspend fun executeWithRetry(url: String, maxAttempts: Int = 3): String {
        var lastError: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "IPTVPlayerPro/1.0 (Android)")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Server error HTTP ${response.code}")
                    }
                    return response.body?.string() ?: throw IOException("Empty response from server")
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt < maxAttempts) {
                    delay(attempt * 800L)
                }
            }
        }
        throw IOException(
            lastError?.message?.let { sanitizeError(it) } ?: "Network connection failed"
        )
    }

    private fun sanitizeError(msg: String): String {
        return msg.replace(Regex("""(password|pass|username)=[^&\s]+""", RegexOption.IGNORE_CASE), "$1=***")
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
