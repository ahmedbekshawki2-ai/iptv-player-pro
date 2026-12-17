package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.local.AspectRatioMode
import com.example.data.local.EpgProgramEntity
import com.example.player.PlayerController
import com.example.player.PlayerUiState
import com.example.player.TrackOption
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatDurationMs
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.LivePulseRed
import kotlinx.coroutines.delay

private enum class PlayerModalType {
    NONE, QUALITY, AUDIO, SUBTITLES, ASPECT_RATIO
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    playerController: PlayerController,
    playerState: PlayerUiState,
    epgMap: Map<String, List<EpgProgramEntity>>,
    backgroundPlaybackEnabled: Boolean,
    onEnterPip: () -> Unit,
    onClose: (stopPlayback: Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var activeModal by remember { mutableStateOf(PlayerModalType.NONE) }

    var currentVolumeRatio by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
    }
    var currentBrightness by remember {
        val raw = activity?.window?.attributes?.screenBrightness ?: 0.5f
        mutableFloatStateOf(if (raw < 0f) 0.5f else raw.coerceIn(0.05f, 1f))
    }
    var hudIndicator by remember { mutableStateOf<Pair<String, Float>?>(null) }

    // Immersive fullscreen system bars handling
    DisposableEffect(isLandscapeFullscreen) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            if (isLandscapeFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Auto-hide controls after 4.5s
    LaunchedEffect(showControls, playerState.isPlaying, activeModal, isLocked) {
        if (showControls && playerState.isPlaying && activeModal == PlayerModalType.NONE && !isLocked) {
            delay(4500L)
            showControls = false
        }
    }

    LaunchedEffect(hudIndicator) {
        if (hudIndicator != null) {
            delay(1100L)
            hudIndicator = null
        }
    }

    BackHandler {
        if (activeModal != PlayerModalType.NONE) {
            activeModal = PlayerModalType.NONE
        } else if (isLocked) {
            isLocked = false
        } else {
            onClose(true)
        }
    }

    val currentItem = playerState.currentItem
    val now = System.currentTimeMillis()
    val nowProgram = remember(epgMap, currentItem?.epgChannelId) {
        val id = currentItem?.epgChannelId?.lowercase().orEmpty()
        if (id.isBlank()) null else epgMap[id]?.firstOrNull { now in it.startTimeMillis..it.endTimeMillis }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            playerController.togglePlayPause()
                            showControls = true
                            true
                        }
                        KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_DPAD_UP -> {
                            playerController.playNext()
                            showControls = true
                            true
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_DPAD_DOWN -> {
                            playerController.playPrevious()
                            showControls = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (!playerState.isLive) playerController.seekBy(10_000L)
                            showControls = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (!playerState.isLive) playerController.seekBy(-10_000L)
                            showControls = true
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = {
                        if (!isLocked) playerController.togglePlayPause()
                    }
                )
            }
            .pointerInput(isLocked) {
                detectVerticalDragGestures { change, dragAmount ->
                    if (isLocked) return@detectVerticalDragGestures
                    val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.7f)
                    val isLeftSide = change.position.x < size.width / 2f
                    if (isLeftSide) {
                        val next = (currentBrightness + delta).coerceIn(0.05f, 1f)
                        currentBrightness = next
                        activity?.window?.let { win ->
                            val lp = win.attributes
                            lp.screenBrightness = next
                            win.attributes = lp
                        }
                        hudIndicator = strings.brightness to next
                    } else {
                        val next = (currentVolumeRatio + delta).coerceIn(0f, 1f)
                        currentVolumeRatio = next
                        val targetStep = (next * maxVolume).toInt().coerceIn(0, maxVolume)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                        hudIndicator = strings.volume to next
                    }
                }
            }
            .testTag("video_player_screen")
    ) {
        // Media3 ExoPlayer Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                    player = playerController.getOrCreatePlayer()
                }
            },
            update = { view ->
                view.player = playerController.getOrCreatePlayer()
                view.resizeMode = when (playerState.aspectRatio) {
                    AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    AspectRatioMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                    AspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Buffering / Reconnecting center indicator
        if (playerState.isBuffering || playerState.isReconnecting) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = ElectricSapphire)
                if (playerState.isReconnecting) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.78f)
                    ) {
                        Text(
                            text = "${strings.reconnecting} (${playerState.reconnectAttempt}/5)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Error overlay with Retry
        playerState.errorMessage?.let { err ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xEE111827),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(onClick = { playerController.retryCurrentStream() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.retry)
                    }
                }
            }
        }

        // Brightness / Volume gesture HUD
        hudIndicator?.let { (label, level) ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.75f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(180.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (label == strings.brightness) Icons.Filled.BrightnessHigh else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = label,
                        tint = ElectricSapphire
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "$label ${(level * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { level },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = ElectricSapphire
                    )
                }
            }
        }

        // Controls Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(20.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.7f),
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        IconButton(onClick = { isLocked = false }) {
                            Icon(Icons.Filled.LockOpen, contentDescription = strings.unlockScreen, tint = Color.White)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.78f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.86f)
                                )
                            )
                        )
                        .safeDrawingPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onClose(true) },
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close, tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (playerState.isLive) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = LivePulseRed
                                    ) {
                                        Text(
                                            text = strings.liveBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = currentItem?.title.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val subLine = buildString {
                                if (nowProgram != null) {
                                    append("${formatClockTime(nowProgram.startTimeMillis)} ${nowProgram.title}")
                                } else if (!currentItem?.subtitle.isNullOrBlank()) {
                                    append(currentItem?.subtitle)
                                }
                                if (playerState.activeVideoInfo.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(playerState.activeVideoInfo)
                                }
                            }
                            if (subLine.isNotBlank()) {
                                Text(
                                    text = subLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (backgroundPlaybackEnabled) {
                            IconButton(
                                onClick = { onClose(false) },
                                modifier = Modifier.testTag("player_background_button")
                            ) {
                                Icon(Icons.Filled.Headphones, contentDescription = strings.backgroundMode, tint = Color.White)
                            }
                        }
                        IconButton(onClick = onEnterPip) {
                            Icon(Icons.Filled.PictureInPictureAlt, contentDescription = strings.pipMode, tint = Color.White)
                        }
                        IconButton(onClick = { isLocked = true }) {
                            Icon(Icons.Filled.Lock, contentDescription = strings.lockScreen, tint = Color.White)
                        }
                    }

                    // Center Playback Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (playerState.queue.size > 1) {
                            IconButton(
                                onClick = { playerController.playPrevious() },
                                modifier = Modifier.testTag("player_prev_button")
                            ) {
                                Icon(
                                    Icons.Filled.SkipPrevious,
                                    contentDescription = strings.prevChannel,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                        }

                        if (!playerState.isLive) {
                            IconButton(onClick = { playerController.seekBy(-10_000L) }) {
                                Icon(Icons.Filled.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                        }

                        Surface(
                            shape = CircleShape,
                            color = ElectricSapphire,
                            modifier = Modifier.size(64.dp)
                        ) {
                            IconButton(
                                onClick = { playerController.togglePlayPause() },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("player_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = strings.watchNow,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        if (!playerState.isLive) {
                            Spacer(modifier = Modifier.width(12.dp))
                            IconButton(onClick = { playerController.seekBy(10_000L) }) {
                                Icon(Icons.Filled.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                        }

                        if (playerState.queue.size > 1) {
                            Spacer(modifier = Modifier.width(12.dp))
                            IconButton(
                                onClick = { playerController.playNext() },
                                modifier = Modifier.testTag("player_next_button")
                            ) {
                                Icon(
                                    Icons.Filled.SkipNext,
                                    contentDescription = strings.nextChannel,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    // Bottom Bar (Seekbar + Track / Aspect / Fullscreen actions)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!playerState.isLive && playerState.durationMs > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatDurationMs(playerState.positionMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                                Slider(
                                    value = playerState.positionMs.toFloat().coerceIn(0f, playerState.durationMs.toFloat()),
                                    onValueChange = { playerController.seekTo(it.toLong()) },
                                    valueRange = 0f..playerState.durationMs.toFloat().coerceAtLeast(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = ElectricSapphire,
                                        activeTrackColor = ElectricSapphire
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                )
                                Text(
                                    text = formatDurationMs(playerState.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlayerControlIcon(
                                icon = Icons.Filled.HighQuality,
                                label = strings.quality,
                                onClick = { activeModal = PlayerModalType.QUALITY }
                            )
                            PlayerControlIcon(
                                icon = Icons.Filled.Audiotrack,
                                label = strings.audioTracks,
                                onClick = { activeModal = PlayerModalType.AUDIO }
                            )
                            PlayerControlIcon(
                                icon = Icons.Filled.Subtitles,
                                label = strings.subtitles,
                                onClick = { activeModal = PlayerModalType.SUBTITLES }
                            )
                            PlayerControlIcon(
                                icon = Icons.Filled.AspectRatio,
                                label = playerState.aspectRatio.id.uppercase(),
                                onClick = { activeModal = PlayerModalType.ASPECT_RATIO }
                            )
                            PlayerControlIcon(
                                icon = if (isLandscapeFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                label = strings.fullscreen,
                                onClick = { isLandscapeFullscreen = !isLandscapeFullscreen }
                            )
                        }
                    }
                }
            }
        }
    }

    // Track & Aspect Ratio Modals
    when (activeModal) {
        PlayerModalType.QUALITY -> TrackPickerDialog(
            title = strings.quality,
            options = playerState.videoTracks,
            emptyText = strings.autoQuality,
            onSelect = {
                playerController.selectVideoQuality(it)
                activeModal = PlayerModalType.NONE
            },
            onDismiss = { activeModal = PlayerModalType.NONE }
        )

        PlayerModalType.AUDIO -> TrackPickerDialog(
            title = strings.audioTracks,
            options = playerState.audioTracks,
            emptyText = strings.noAudioTracks,
            onSelect = {
                playerController.selectAudioTrack(it)
                activeModal = PlayerModalType.NONE
            },
            onDismiss = { activeModal = PlayerModalType.NONE }
        )

        PlayerModalType.SUBTITLES -> TrackPickerDialog(
            title = strings.subtitles,
            options = playerState.subtitleTracks,
            emptyText = strings.noSubtitles,
            onSelect = {
                playerController.selectSubtitleTrack(it)
                activeModal = PlayerModalType.NONE
            },
            onDismiss = { activeModal = PlayerModalType.NONE }
        )

        PlayerModalType.ASPECT_RATIO -> {
            AlertDialog(
                onDismissRequest = { activeModal = PlayerModalType.NONE },
                title = { Text(strings.aspectRatio) },
                text = {
                    Column {
                        AspectRatioMode.entries.forEach { mode ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        playerController.setAspectRatio(mode)
                                        activeModal = PlayerModalType.NONE
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = playerState.aspectRatio == mode,
                                    onClick = {
                                        playerController.setAspectRatio(mode)
                                        activeModal = PlayerModalType.NONE
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(mode.id.uppercase(), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = PlayerModalType.NONE }) { Text(strings.close) }
                }
            )
        }

        PlayerModalType.NONE -> Unit
    }
}

@Composable
private fun PlayerControlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1
        )
    }
}

@Composable
private fun TrackPickerDialog(
    title: String,
    options: List<TrackOption>,
    emptyText: String,
    onSelect: (TrackOption) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (options.isEmpty()) {
                Text(emptyText, style = MaterialTheme.typography.bodyMedium)
            } else {
                Column {
                    options.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(opt) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = opt.isSelected, onClick = { onSelect(opt) })
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    opt.isAuto -> strings.autoQuality
                                    opt.isOff -> strings.subtitlesOff
                                    else -> opt.label
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}
