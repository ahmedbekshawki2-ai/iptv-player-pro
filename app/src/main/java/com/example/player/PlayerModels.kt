package com.example.player

import androidx.media3.common.TrackGroup
import com.example.data.local.AspectRatioMode
import com.example.data.local.ContentType

data class PlayableItem(
    val contentType: ContentType,
    val subscriptionId: Long,
    val itemId: Long,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String = "",
    val streamUrl: String,
    val epgChannelId: String = "",
    val startPositionMs: Long = 0L
)

data class TrackOption(
    val id: String,
    val label: String,
    val group: TrackGroup? = null,
    val trackIndex: Int = -1,
    val height: Int = 0,
    val bitrate: Int = 0,
    val isSelected: Boolean = false,
    val isAuto: Boolean = false,
    val isOff: Boolean = false
)

data class PlayerUiState(
    val currentItem: PlayableItem? = null,
    val queue: List<PlayableItem> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isReconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val errorMessage: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLive: Boolean = true,
    val aspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val isBackgroundAudioActive: Boolean = false,
    val videoTracks: List<TrackOption> = emptyList(),
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val activeVideoInfo: String = ""
)
