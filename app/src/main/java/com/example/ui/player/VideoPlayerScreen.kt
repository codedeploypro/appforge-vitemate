package com.example.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.local.DownloadItemEntity
import com.example.data.model.MediaType
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    item: DownloadItemEntity?,
    playableUri: Uri?,
    showShuffleButton: Boolean,
    isShuffleEnabled: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val volumeController = rememberSystemVolumeController()

    val trackSelector = remember { DefaultTrackSelector(context) }
    val videoExoPlayer = remember {
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .build()
    }

    var isControlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isRepeatOne by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    var selectedQuality by remember { mutableStateOf(VideoQualityOption.AUTO) }
    var activeVideoHeight by remember { mutableIntStateOf(0) }
    var availableTrackHeights by remember { mutableStateOf<List<Int>>(emptyList()) }

    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var subtitleTracks by remember { mutableStateOf<List<SubtitleTrackInfo>>(emptyList()) }
    var isSubtitlesEnabled by remember { mutableStateOf(false) }
    var externalSubtitleUri by remember { mutableStateOf<Uri?>(null) }
    var externalSubtitleName by remember { mutableStateOf<String?>(null) }

    var showMenu by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    var hudMessage by remember { mutableStateOf<String?>(null) }
    var hudIconType by remember { mutableStateOf("SEEK") }

    var trackMetadata by remember(item?.id) {
        val fallbackTitle = item?.title ?: "Loading…"
        val ext = item?.formatExtension?.uppercase().orEmpty().ifBlank { "MP4" }
        val (t, sub) = MediaMetadataParser.parseTitleAndSubtitle(
            rawTitle = fallbackTitle,
            metadataArtist = null,
            extension = ext,
            mediaType = MediaType.VIDEO,
            totalBytes = item?.totalBytes ?: 0L
        )
        mutableStateOf(
            MediaTrackMetadata(
                displayTitle = t,
                displaySubtitle = sub,
                artist = sub,
                formatLabel = ext,
                bitrateKbps = 0
            )
        )
    }

    LaunchedEffect(item?.id, playableUri) {
        if (item != null && playableUri != null) {
            trackMetadata = MediaMetadataParser.extractTrackMetadata(context, item, playableUri)
        }
    }

    LaunchedEffect(hudMessage) {
        if (hudMessage != null) {
            delay(1100L)
            hudMessage = null
        }
    }

    // System bars immersive toggle when entering/exiting fullscreen
    DisposableEffect(isFullscreen, activity) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (isFullscreen && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else if (controller != null) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(lifecycleOwner, videoExoPlayer, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    activity?.isInPictureInPictureMode == true
                if (!inPip) {
                    runCatching { videoExoPlayer.pause() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(videoExoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (videoExoPlayer.duration > 0L) {
                    durationMs = videoExoPlayer.duration
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                availableTrackHeights = VideoTrackHelper.extractAvailableVideoHeights(tracks)
                subtitleTracks = SubtitleTrackHelper.extractTextTracks(tracks)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    activeVideoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                hudMessage = "Playback paused — tap play to resume"
            }
        }
        videoExoPlayer.addListener(listener)
        onDispose {
            videoExoPlayer.removeListener(listener)
            runCatching { videoExoPlayer.release() }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(item?.id, playableUri) {
        if (playableUri != null) {
            externalSubtitleUri = null
            externalSubtitleName = null
            isSubtitlesEnabled = false
            SubtitleTrackHelper.selectSubtitleTrack(trackSelector, Tracks.EMPTY, null)
            videoExoPlayer.setMediaItem(MediaItem.fromUri(playableUri))
            videoExoPlayer.setPlaybackSpeed(playbackSpeed)
            videoExoPlayer.repeatMode = if (isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            videoExoPlayer.prepare()
            videoExoPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(videoExoPlayer, item?.id) {
        while (true) {
            currentPosMs = videoExoPlayer.currentPosition.coerceAtLeast(0L)
            if (videoExoPlayer.duration > 0L) {
                durationMs = videoExoPlayer.duration
            }
            delay(300L)
        }
    }

    // Smart Auto-Hide Controls while playing
    val anyModalOpen = showMenu || showQualitySheet || showSubtitleSheet || showSpeedSheet || showDeleteDialog
    LaunchedEffect(isControlsVisible, isPlaying, isLocked, anyModalOpen, interactionTick) {
        if (isControlsVisible && isPlaying && !isLocked && !anyModalOpen) {
            delay(4000L)
            isControlsVisible = false
        }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subUri ->
        if (subUri != null && playableUri != null) {
            val fileName = runCatching {
                context.contentResolver.query(subUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "External Subtitle"
            val mimeType = when {
                fileName.endsWith(".vtt", true) -> MimeTypes.TEXT_VTT
                fileName.endsWith(".ass", true) || fileName.endsWith(".ssa", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val resumePos = videoExoPlayer.currentPosition.coerceAtLeast(0L)
            val wasPlaying = videoExoPlayer.isPlaying
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(mimeType)
                .setLabel(fileName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            val updatedMedia = MediaItem.Builder()
                .setUri(playableUri)
                .setSubtitleConfigurations(listOf(subConfig))
                .build()

            externalSubtitleUri = subUri
            externalSubtitleName = fileName
            isSubtitlesEnabled = true
            trackSelector.setParameters(
                trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            )
            videoExoPlayer.setMediaItem(updatedMedia, resumePos)
            videoExoPlayer.prepare()
            videoExoPlayer.playWhenReady = wasPlaying
            interactionTick++
        }
    }

    fun seekByDelta(deltaMs: Long) {
        val maxDur = durationMs.coerceAtLeast(1L)
        val target = (currentPosMs + deltaMs).coerceIn(0L, maxDur)
        currentPosMs = target
        videoExoPlayer.seekTo(target)
        hudIconType = if (deltaMs >= 0) "FWD" else "RWD"
        hudMessage = if (deltaMs >= 0) "+${deltaMs / 1000}s" else "${deltaMs / 1000}s"
        interactionTick++
    }

    fun toggleFullscreen() {
        val next = !isFullscreen
        isFullscreen = next
        activity?.requestedOrientation = if (next) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        interactionTick++
    }

    BackHandler(enabled = isFullscreen) {
        toggleFullscreen()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerPalette.DeepBlack)
    ) {
        val isLandscape = maxWidth > maxHeight
        // Keep fullscreen state aligned when user physically rotates device
        LaunchedEffect(isLandscape) {
            if (isLandscape != isFullscreen) {
                isFullscreen = isLandscape
            }
        }

        // 1. Deep Navy + Ambient Gradient Backdrop (visible around video in Portrait)
        PlayerAmbientBackdrop(
            showBottomRibbons = !isLandscape,
            showCenterGlow = false
        )

        // 2. Full-Width Video Surface Layer with Gesture Handling
        val topSpace by animateDpAsState(
            targetValue = if (!isLandscape && isControlsVisible && !isLocked) 88.dp else 0.dp,
            label = "portrait_top_space"
        )
        val bottomSpace by animateDpAsState(
            targetValue = if (!isLandscape && isControlsVisible && !isLocked) 280.dp else 0.dp,
            label = "portrait_bottom_space"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topSpace, bottom = bottomSpace)
                .pointerInput(isLocked) {
                    detectTapGestures(
                        onTap = {
                            if (!isLocked) {
                                isControlsVisible = !isControlsVisible
                                interactionTick++
                            }
                        },
                        onDoubleTap = { offset ->
                            if (!isLocked) {
                                if (offset.x < size.width / 2f) {
                                    seekByDelta(-10_000L)
                                } else {
                                    seekByDelta(10_000L)
                                }
                            }
                        }
                    )
                }
                .pointerInput(isLocked) {
                    detectVerticalDragGestures { change, dragAmount ->
                        if (isLocked) return@detectVerticalDragGestures
                        change.consume()
                        val isLeftSide = change.position.x < size.width / 2f
                        val deltaFraction = -dragAmount / (size.height.coerceAtLeast(1) * 0.7f)
                        if (isLeftSide && activity != null) {
                            val lp = activity.window.attributes
                            val curr = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                            val updated = (curr + deltaFraction).coerceIn(0.05f, 1.0f)
                            lp.screenBrightness = updated
                            activity.window.attributes = lp
                            hudIconType = "BRIGHTNESS"
                            hudMessage = "Brightness ${(updated * 100).toInt()}%"
                        } else if (!isLeftSide) {
                            val step = if (dragAmount < 0) 0.04f else -0.04f
                            if (kotlin.math.abs(dragAmount) > 6f) {
                                val nextVol = (volumeController.volumeFraction + step).coerceIn(0f, 1f)
                                volumeController.setVolumeFraction(nextVol)
                                hudIconType = "VOLUME"
                                hudMessage = "Volume ${(nextVol * 100).toInt()}%"
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        this.resizeMode = resizeMode
                        player = videoExoPlayer
                    }
                },
                update = { pv ->
                    if (pv.player !== videoExoPlayer) {
                        pv.player = videoExoPlayer
                    }
                    if (pv.resizeMode != resizeMode) {
                        pv.resizeMode = resizeMode
                    }
                }
            )
        }

        // 3. Gesture HUD Pill (Brightness / Volume / Double-Tap ±10s)
        AnimatedVisibility(
            visible = hudMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PlayerPalette.NavySurface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, PlayerPalette.BrightAzure.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = when (hudIconType) {
                            "BRIGHTNESS" -> Icons.Rounded.BrightnessHigh
                            "VOLUME" -> Icons.AutoMirrored.Rounded.VolumeUp
                            "RWD" -> Icons.Rounded.Replay10
                            else -> Icons.Rounded.Forward10
                        },
                        contentDescription = null,
                        tint = PlayerPalette.BrightAzure
                    )
                    Text(
                        text = hudMessage.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }
        }

        // 4. Lock-Only Floating Unlock Pill
        AnimatedVisibility(
            visible = isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = PlayerPalette.NavySurface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, PlayerPalette.BrightAzure.copy(alpha = 0.55f)),
                modifier = Modifier
                    .clickable {
                        isLocked = false
                        isControlsVisible = true
                        interactionTick++
                    }
                    .testTag("player_unlock_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.player_unlock), tint = PlayerPalette.BrightAzure)
                    Text(stringResource(R.string.player_unlock), color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 5. Smart Fading Video Controls Overlay
        AnimatedVisibility(
            visible = isControlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isLandscape) {
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.84f)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Transparent
                                )
                            )
                        }
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = if (isLandscape) 20.dp else 16.dp, vertical = 10.dp)
            ) {
                // Top Section: Back Button + Mediavult Logo + Three-Dot Menu
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PlayerTopCircleButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            onClick = {
                                if (isFullscreen) {
                                    toggleFullscreen()
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier.testTag("player_back_button")
                        )
                        MediavultBrandLogo()
                    }

                    Box {
                        PlayerTopCircleButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "Video options menu",
                            onClick = {
                                showMenu = true
                                interactionTick++
                            },
                            modifier = Modifier.testTag("player_menu_button")
                        )
                        val aspectLabel = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop"
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                            else -> "Fit"
                        }
                        PlayerSettingsMenu(
                            expanded = showMenu,
                            isAudio = false,
                            aspectRatioLabel = aspectLabel,
                            canUsePip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null,
                            onDismiss = { showMenu = false },
                            onPipClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                                    runCatching {
                                        val params = PictureInPictureParams.Builder()
                                            .setAspectRatio(Rational(16, 9))
                                            .build()
                                        activity.enterPictureInPictureMode(params)
                                    }
                                }
                            },
                            onCycleAspectRatio = {
                                resizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                                interactionTick++
                            },
                            onLockControls = { isLocked = true },
                            onOpenWith = onOpenWith,
                            onShare = onShare,
                            onDelete = { showDeleteDialog = true }
                        )
                    }
                }

                // Bottom Section: Progress Bar + Title + Glassmorphism Control Panel
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = if (isLandscape) 760.dp else 560.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 10.dp)
                ) {
                    VideoProgressBar(
                        title = trackMetadata.displayTitle,
                        subtitle = trackMetadata.displaySubtitle,
                        currentPosMs = currentPosMs,
                        durationMs = durationMs,
                        isFullscreen = isFullscreen,
                        showTitleBlock = !isLandscape,
                        onSeekTo = { target ->
                            currentPosMs = target
                            videoExoPlayer.seekTo(target)
                            interactionTick++
                        },
                        onToggleFullscreen = ::toggleFullscreen
                    )

                    VideoControlPanel(
                        isPlaying = isPlaying,
                        showShuffleButton = showShuffleButton,
                        isShuffleEnabled = isShuffleEnabled,
                        isRepeatOne = isRepeatOne,
                        hasPrevious = hasPrevious,
                        hasNext = hasNext,
                        volumeFraction = volumeController.volumeFraction,
                        isSubtitleActive = isSubtitlesEnabled && subtitleTracks.any { it.isSelected },
                        selectedQuality = selectedQuality,
                        playbackSpeed = playbackSpeed,
                        isFullscreen = isFullscreen,
                        compact = isLandscape,
                        onToggleShuffle = {
                            onToggleShuffle()
                            interactionTick++
                        },
                        onPrevious = {
                            interactionTick++
                            onPrevious()
                        },
                        onTogglePlayPause = {
                            if (videoExoPlayer.isPlaying) {
                                videoExoPlayer.pause()
                            } else {
                                videoExoPlayer.play()
                            }
                            interactionTick++
                        },
                        onNext = {
                            interactionTick++
                            onNext()
                        },
                        onToggleRepeat = {
                            isRepeatOne = !isRepeatOne
                            videoExoPlayer.repeatMode = if (isRepeatOne) {
                                Player.REPEAT_MODE_ONE
                            } else {
                                Player.REPEAT_MODE_OFF
                            }
                            interactionTick++
                        },
                        onVolumeChange = { vol ->
                            volumeController.setVolumeFraction(vol)
                            interactionTick++
                        },
                        onOpenSubtitles = {
                            showSubtitleSheet = true
                            interactionTick++
                        },
                        onOpenQuality = {
                            showQualitySheet = true
                            interactionTick++
                        },
                        onOpenSpeed = {
                            showSpeedSheet = true
                            interactionTick++
                        },
                        onToggleFullscreen = ::toggleFullscreen
                    )
                }
            }
        }
    }

    if (showQualitySheet) {
        VideoQualitySelector(
            selectedQuality = selectedQuality,
            activeVideoHeight = activeVideoHeight,
            availableTrackHeights = availableTrackHeights,
            onSelectQuality = { option ->
                selectedQuality = option
                VideoTrackHelper.applyQualityConstraint(trackSelector, option)
                interactionTick++
            },
            onDismiss = { showQualitySheet = false }
        )
    }

    if (showSubtitleSheet) {
        SubtitleSelector(
            subtitleTracks = subtitleTracks,
            isSubtitlesEnabled = isSubtitlesEnabled,
            externalSubtitleName = externalSubtitleName,
            onDisableSubtitles = {
                isSubtitlesEnabled = false
                SubtitleTrackHelper.selectSubtitleTrack(trackSelector, currentTracks, null)
                interactionTick++
            },
            onSelectTrack = { track ->
                isSubtitlesEnabled = true
                SubtitleTrackHelper.selectSubtitleTrack(trackSelector, currentTracks, track)
                interactionTick++
            },
            onPickExternalSubtitle = {
                subtitlePickerLauncher.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream"))
            },
            onDismiss = { showSubtitleSheet = false }
        )
    }

    if (showSpeedSheet) {
        PlaybackSpeedSheet(
            currentSpeed = playbackSpeed,
            onSelectSpeed = { spd ->
                playbackSpeed = spd
                videoExoPlayer.setPlaybackSpeed(spd)
                interactionTick++
            },
            onDismiss = { showSpeedSheet = false }
        )
    }

    if (showDeleteDialog && item != null) {
        DeleteMediaDialog(
            title = trackMetadata.displayTitle,
            onConfirmDelete = {
                showDeleteDialog = false
                onConfirmDelete()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}
