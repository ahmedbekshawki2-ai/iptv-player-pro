package com.example.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.data.local.AppSettings
import com.example.data.local.AspectRatioMode
import com.example.data.local.BufferProfile
import com.example.data.local.ContentType
import com.example.data.local.VideoQualityPref
import com.example.security.UrlValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Manages the Android Media3 ExoPlayer lifecycle, HLS/MPEG-TS/VOD playback,
 * adaptive track selection (quality, multi-audio, subtitles), automatic reconnection,
 * and background playback handoff.
 */
class PlayerController(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var exoPlayer: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var currentSettings: AppSettings = AppSettings()
    private var progressJob: Job? = null
    private var reconnectJob: Job? = null
    private var onProgressCallback: ((PlayableItem, Long, Long) -> Unit)? = null

    private val mediaHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun setProgressCallback(callback: (PlayableItem, Long, Long) -> Unit) {
        onProgressCallback = callback
    }

    fun applySettings(settings: AppSettings) {
        currentSettings = settings
        _state.update { it.copy(aspectRatio = AspectRatioMode.fromId(settings.defaultAspectRatio)) }
        applyDefaultQualityConstraint(VideoQualityPref.fromId(settings.defaultQuality))
    }

    @OptIn(UnstableApi::class)
    fun getOrCreatePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        val buffer = BufferProfile.fromId(currentSettings.bufferProfile)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                buffer.minBufferMs,
                buffer.maxBufferMs,
                buffer.playbackStartMs,
                buffer.playbackStartMs + 1000
            )
            .build()

        val selector = DefaultTrackSelector(appContext).also { trackSelector = it }
        val dataSourceFactory = OkHttpDataSource.Factory(mediaHttpClient)
            .setUserAgent("IPTVPlayerPro/1.0 (Android; Media3)")
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val renderersFactory = DefaultRenderersFactory(appContext).apply {
            setExtensionRendererMode(
                if (currentSettings.hardwareDecoding) {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                } else {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                }
            )
            setEnableDecoderFallback(true)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                exoPlayer = player
                applyDefaultQualityConstraint(VideoQualityPref.fromId(currentSettings.defaultQuality))
                player.addListener(playerListener)
            }
    }

    fun playItem(item: PlayableItem, queue: List<PlayableItem> = listOf(item)) {
        if (!UrlValidator.isSafeStreamUrl(item.streamUrl)) {
            _state.update {
                it.copy(
                    currentItem = item,
                    errorMessage = "Invalid or unsupported stream URL",
                    isBuffering = false,
                    isPlaying = false
                )
            }
            return
        }

        reconnectJob?.cancel()
        val player = getOrCreatePlayer()
        val idx = queue.indexOfFirst { it.itemId == item.itemId && it.contentType == item.contentType }
            .let { if (it >= 0) it else 0 }

        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setSubtitle(item.subtitle)
            .apply {
                if (UrlValidator.isValidHttpUrl(item.imageUrl)) {
                    setArtworkUri(Uri.parse(item.imageUrl))
                }
            }
            .build()

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(item.streamUrl)
            .setMediaId("${item.contentType.name}_${item.itemId}")
            .setMediaMetadata(metadata)

        inferMimeType(item.streamUrl)?.let { mime ->
            mediaItemBuilder.setMimeType(mime)
        }

        _state.update {
            it.copy(
                currentItem = item,
                queue = queue,
                queueIndex = idx,
                isBuffering = true,
                isReconnecting = false,
                reconnectAttempt = 0,
                errorMessage = null,
                isLive = item.contentType == ContentType.LIVE,
                positionMs = item.startPositionMs,
                durationMs = 0L,
                videoTracks = emptyList(),
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                activeVideoInfo = ""
            )
        }

        player.stop()
        player.setMediaItem(mediaItemBuilder.build())
        if (item.startPositionMs > 0L && item.contentType != ContentType.LIVE) {
            player.seekTo(item.startPositionMs)
        }
        player.prepare()
        player.playWhenReady = true
        startProgressTicker()
    }

    fun playNext(): Boolean {
        val st = _state.value
        if (st.queue.size <= 1 || st.queueIndex < 0) return false
        val nextIndex = (st.queueIndex + 1) % st.queue.size
        playItem(st.queue[nextIndex], st.queue)
        return true
    }

    fun playPrevious(): Boolean {
        val st = _state.value
        if (st.queue.size <= 1 || st.queueIndex < 0) return false
        val prevIndex = if (st.queueIndex - 1 < 0) st.queue.lastIndex else st.queueIndex - 1
        playItem(st.queue[prevIndex], st.queue)
        return true
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                player.prepare()
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun retryCurrentStream() {
        val current = _state.value.currentItem ?: return
        val resumePos = if (current.contentType != ContentType.LIVE) {
            exoPlayer?.currentPosition ?: current.startPositionMs
        } else 0L
        playItem(current.copy(startPositionMs = resumePos), _state.value.queue)
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        _state.update { it.copy(aspectRatio = mode) }
    }

    fun cycleAspectRatio(): AspectRatioMode {
        val all = AspectRatioMode.entries
        val next = all[(all.indexOf(_state.value.aspectRatio) + 1) % all.size]
        setAspectRatio(next)
        return next
    }

    @OptIn(UnstableApi::class)
    fun selectVideoQuality(option: TrackOption) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (option.isAuto || option.group == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        } else {
            builder.setOverrideForType(TrackSelectionOverride(option.group, option.trackIndex))
        }
        selector.setParameters(builder.build())
        exoPlayer?.currentTracks?.let { refreshTracks(it) }
    }

    @OptIn(UnstableApi::class)
    fun selectAudioTrack(option: TrackOption) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (option.isAuto || option.group == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        } else {
            builder.setOverrideForType(TrackSelectionOverride(option.group, option.trackIndex))
        }
        selector.setParameters(builder.build())
        exoPlayer?.currentTracks?.let { refreshTracks(it) }
    }

    @OptIn(UnstableApi::class)
    fun selectSubtitleTrack(option: TrackOption) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (option.isOff) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else if (option.group != null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(option.group, option.trackIndex))
        }
        selector.setParameters(builder.build())
        exoPlayer?.currentTracks?.let { refreshTracks(it) }
    }

    fun enableBackgroundServiceIfAllowed(): Boolean {
        if (!currentSettings.backgroundPlayback) return false
        val player = exoPlayer ?: return false
        if (!player.playWhenReady) return false
        return runCatching {
            val intent = Intent(appContext, IptvPlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
            _state.update { it.copy(isBackgroundAudioActive = true) }
            true
        }.getOrDefault(false)
    }

    fun stopPlayback() {
        persistCurrentProgress()
        reconnectJob?.cancel()
        progressJob?.cancel()
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        runCatching { appContext.stopService(Intent(appContext, IptvPlaybackService::class.java)) }
        _state.update {
            it.copy(
                currentItem = null,
                isPlaying = false,
                isBuffering = false,
                isReconnecting = false,
                isBackgroundAudioActive = false,
                errorMessage = null
            )
        }
    }

    fun pauseIfBackgroundDisabled() {
        persistCurrentProgress()
        if (!currentSettings.backgroundPlayback) {
            exoPlayer?.pause()
        } else {
            enableBackgroundServiceIfAllowed()
        }
    }

    fun onForegroundReturned() {
        _state.update { it.copy(isBackgroundAudioActive = false) }
    }

    @OptIn(UnstableApi::class)
    private fun applyDefaultQualityConstraint(pref: VideoQualityPref) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (pref == VideoQualityPref.AUTO) {
            builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        } else {
            builder.setMaxVideoSize(Int.MAX_VALUE, pref.maxHeight)
        }
        selector.setParameters(builder.build())
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tickCount = 0
            while (true) {
                val player = exoPlayer
                if (player != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = player.isPlaying
                        )
                    }
                    if (++tickCount % 5 == 0) {
                        persistCurrentProgress()
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun persistCurrentProgress() {
        val item = _state.value.currentItem ?: return
        val player = exoPlayer ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        onProgressCallback?.invoke(item, pos, dur)
    }

    private fun scheduleReconnect(error: PlaybackException) {
        if (!currentSettings.autoReconnect) {
            _state.update {
                it.copy(
                    isBuffering = false,
                    isReconnecting = false,
                    errorMessage = friendlyError(error)
                )
            }
            return
        }

        val nextAttempt = _state.value.reconnectAttempt + 1
        if (nextAttempt > MAX_RECONNECT_ATTEMPTS) {
            _state.update {
                it.copy(
                    isBuffering = false,
                    isReconnecting = false,
                    errorMessage = friendlyError(error)
                )
            }
            return
        }

        _state.update {
            it.copy(
                isReconnecting = true,
                isBuffering = true,
                reconnectAttempt = nextAttempt,
                errorMessage = null
            )
        }

        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val backoffMs = (nextAttempt * 1800L).coerceAtMost(10_000L)
            delay(backoffMs)
            val player = exoPlayer ?: return@launch
            player.prepare()
            player.playWhenReady = true
        }
    }

    private fun friendlyError(error: PlaybackException): String {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Connection lost. Check your internet or stream availability."
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Stream server unavailable or subscription expired."
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "Codec error while decoding this video stream."
            else -> "Stream playback interrupted (${error.errorCodeName})."
        }
    }

    private fun inferMimeType(url: String): String? {
        val clean = url.lowercase().substringBefore('?')
        return when {
            clean.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            clean.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    @OptIn(UnstableApi::class)
    private fun refreshTracks(tracks: Tracks) {
        val videoList = mutableListOf<TrackOption>()
        val audioList = mutableListOf<TrackOption>()
        val subList = mutableListOf<TrackOption>()

        val selectorParams = trackSelector?.parameters
        val hasVideoOverride = selectorParams?.overrides?.values?.any { it.type == C.TRACK_TYPE_VIDEO } == true
        videoList.add(TrackOption(id = "video_auto", label = "Auto", isAuto = true, isSelected = !hasVideoOverride))

        val isTextDisabled = selectorParams?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true
        var anyTextSelected = false
        var activeVideoSummary = ""

        for ((gIdx, group) in tracks.groups.withIndex()) {
            val mediaGroup = group.mediaTrackGroup
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (tIdx in 0 until group.length) {
                        if (!group.isTrackSupported(tIdx)) continue
                        val format = group.getTrackFormat(tIdx)
                        val selected = group.isTrackSelected(tIdx)
                        if (selected && format.height > 0) {
                            activeVideoSummary = "${format.height}p" +
                                if (format.frameRate > 0f) " • ${format.frameRate.toInt()}fps" else ""
                        }
                        val label = buildString {
                            if (format.height > 0) append("${format.height}p") else append("Track ${tIdx + 1}")
                            if (format.bitrate > 0) append(" (${format.bitrate / 1000} kbps)")
                        }
                        videoList.add(
                            TrackOption(
                                id = "v_${gIdx}_$tIdx",
                                label = label,
                                group = mediaGroup,
                                trackIndex = tIdx,
                                height = format.height,
                                bitrate = format.bitrate,
                                isSelected = hasVideoOverride && selected
                            )
                        )
                    }
                }

                C.TRACK_TYPE_AUDIO -> {
                    for (tIdx in 0 until group.length) {
                        if (!group.isTrackSupported(tIdx)) continue
                        val format = group.getTrackFormat(tIdx)
                        val lang = format.language?.uppercase() ?: "Audio ${audioList.size + 1}"
                        val label = format.label?.takeIf { it.isNotBlank() } ?: lang
                        audioList.add(
                            TrackOption(
                                id = "a_${gIdx}_$tIdx",
                                label = label,
                                group = mediaGroup,
                                trackIndex = tIdx,
                                isSelected = group.isTrackSelected(tIdx)
                            )
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (tIdx in 0 until group.length) {
                        if (!group.isTrackSupported(tIdx)) continue
                        val format = group.getTrackFormat(tIdx)
                        val selected = !isTextDisabled && group.isTrackSelected(tIdx)
                        if (selected) anyTextSelected = true
                        val label = format.label?.takeIf { it.isNotBlank() }
                            ?: format.language?.uppercase()
                            ?: "Subtitle ${subList.size + 1}"
                        subList.add(
                            TrackOption(
                                id = "s_${gIdx}_$tIdx",
                                label = label,
                                group = mediaGroup,
                                trackIndex = tIdx,
                                isSelected = selected
                            )
                        )
                    }
                }
            }
        }

        val sortedVideos = listOf(videoList.first()) +
            videoList.drop(1).distinctBy { "${it.height}_${it.bitrate / 100_000}" }
                .sortedByDescending { it.height }

        val finalSubs = listOf(
            TrackOption(id = "sub_off", label = "Off", isOff = true, isSelected = isTextDisabled || !anyTextSelected)
        ) + subList

        _state.update {
            it.copy(
                videoTracks = sortedVideos,
                audioTracks = audioList,
                subtitleTracks = finalSubs,
                activeVideoInfo = activeVideoSummary
            )
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _state.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    reconnectJob?.cancel()
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isReconnecting = false,
                            reconnectAttempt = 0,
                            errorMessage = null
                        )
                    }
                    persistCurrentProgress()
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(isPlaying = false, isBuffering = false) }
                    persistCurrentProgress()
                }
                Player.STATE_IDLE -> {
                    _state.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            scheduleReconnect(error)
        }
    }

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 5
    }
}
