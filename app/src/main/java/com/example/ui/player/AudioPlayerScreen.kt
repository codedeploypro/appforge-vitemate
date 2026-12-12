package com.example.ui.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DownloadItemEntity
import com.example.data.model.MediaType
import com.example.player.AudioControllerState
import com.example.player.EqPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

@Composable
fun AudioPlayerScreen(
    item: DownloadItemEntity?,
    playableUri: Uri?,
    audioState: AudioControllerState,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onSelectSleepMinutes: (Int) -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val volumeController = rememberSystemVolumeController()

    var showMenu by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    var trackMetadata by remember(item?.id) {
        val fallbackTitle = item?.title ?: "Loading…"
        val ext = item?.formatExtension?.uppercase().orEmpty().ifBlank { "M4A" }
        val (t, sub) = MediaMetadataParser.parseTitleAndSubtitle(
            rawTitle = fallbackTitle,
            metadataArtist = null,
            extension = ext,
            mediaType = MediaType.AUDIO,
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

    val lyricsPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val text = stream.bufferedReader(StandardCharsets.UTF_8).readText()
                            MediaMetadataParser.parseLrcOrPlainLyrics(text)
                        }
                    }.getOrNull().orEmpty()
                }
                if (parsed.isNotEmpty()) {
                    trackMetadata = trackMetadata.copy(
                        lyricsLines = parsed,
                        lyricsSource = "Loaded Lyrics File"
                    )
                    showLyricsSheet = true
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PlayerAmbientBackdrop(
            showBottomRibbons = true,
            showCenterGlow = true
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            val boxMaxHeight = maxHeight
            val isLandscapeOrCompactHeight = maxWidth > boxMaxHeight || boxMaxHeight < 560.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar: ONLY Back Button (Left) + Song Three-Dot Menu (Right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerTopCircleButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button")
                    )

                    Box {
                        PlayerTopCircleButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "Song menu",
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("player_menu_button")
                        )
                        PlayerSettingsMenu(
                            expanded = showMenu,
                            isAudio = true,
                            sleepTimerRemainingSec = audioState.sleepTimerRemainingSec,
                            onDismiss = { showMenu = false },
                            onSleepTimer = { showSleepSheet = true },
                            onOpenWith = onOpenWith,
                            onShare = onShare,
                            onDelete = { showDeleteDialog = true }
                        )
                    }
                }

                if (isLandscapeOrCompactHeight) {
                    // Responsive 2-column layout for Landscape / Foldables
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            AudioArtwork(
                                isPlaying = audioState.isPlaying,
                                albumArt = trackMetadata.albumArt,
                                ringSize = (boxMaxHeight * 0.42f).coerceIn(110.dp, 165.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AudioTrackInfoBlock(
                                title = trackMetadata.displayTitle,
                                artist = trackMetadata.artist,
                                formatAndBitrate = trackMetadata.formatAndBitrateText,
                                sleepTimerRemainingSec = audioState.sleepTimerRemainingSec
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AudioVisualizer(
                                isPlaying = audioState.isPlaying,
                                height = 34.dp,
                                barCount = 28
                            )
                            AudioProgressBar(
                                currentPosMs = audioState.currentPosMs,
                                durationMs = audioState.durationMs,
                                onSeekTo = onSeekTo
                            )
                            AudioControlPanel(
                                isPlaying = audioState.isPlaying,
                                isShuffleEnabled = audioState.isShuffleEnabled,
                                isRepeatOne = audioState.isRepeatOne,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                volumeFraction = volumeController.volumeFraction,
                                playbackSpeed = audioState.playbackSpeed,
                                hasLyrics = trackMetadata.lyricsLines.isNotEmpty(),
                                isEqActive = audioState.eqPreset != EqPreset.NORMAL,
                                onToggleShuffle = onToggleShuffle,
                                onPrevious = onPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onNext = onNext,
                                onToggleRepeat = onToggleRepeat,
                                onVolumeChange = volumeController.setVolumeFraction,
                                onOpenLyrics = { showLyricsSheet = true },
                                onOpenEq = { showEqSheet = true },
                                onOpenSpeed = { showSpeedSheet = true },
                                compact = true
                            )
                        }
                    }
                } else {
                    // Portrait Layout matching the Audio Player Design Mockup
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 540.dp)
                            .align(Alignment.CenterHorizontally),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))

                        AudioArtwork(
                            isPlaying = audioState.isPlaying,
                            albumArt = trackMetadata.albumArt,
                            ringSize = 184.dp
                        )

                        AudioTrackInfoBlock(
                            title = trackMetadata.displayTitle,
                            artist = trackMetadata.artist,
                            formatAndBitrate = trackMetadata.formatAndBitrateText,
                            sleepTimerRemainingSec = audioState.sleepTimerRemainingSec
                        )

                        AudioVisualizer(
                            isPlaying = audioState.isPlaying,
                            height = 42.dp,
                            barCount = 34,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AudioProgressBar(
                                currentPosMs = audioState.currentPosMs,
                                durationMs = audioState.durationMs,
                                onSeekTo = onSeekTo
                            )

                            AudioControlPanel(
                                isPlaying = audioState.isPlaying,
                                isShuffleEnabled = audioState.isShuffleEnabled,
                                isRepeatOne = audioState.isRepeatOne,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                volumeFraction = volumeController.volumeFraction,
                                playbackSpeed = audioState.playbackSpeed,
                                hasLyrics = trackMetadata.lyricsLines.isNotEmpty(),
                                isEqActive = audioState.eqPreset != EqPreset.NORMAL,
                                onToggleShuffle = onToggleShuffle,
                                onPrevious = onPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onNext = onNext,
                                onToggleRepeat = onToggleRepeat,
                                onVolumeChange = volumeController.setVolumeFraction,
                                onOpenLyrics = { showLyricsSheet = true },
                                onOpenEq = { showEqSheet = true },
                                onOpenSpeed = { showSpeedSheet = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEqSheet) {
        EqualizerSheet(
            currentPreset = audioState.eqPreset,
            onSelectPreset = onSelectEqPreset,
            onDismiss = { showEqSheet = false }
        )
    }

    if (showSleepSheet) {
        SleepTimerSheet(
            remainingSec = audioState.sleepTimerRemainingSec,
            onSelectMinutes = onSelectSleepMinutes,
            onDismiss = { showSleepSheet = false }
        )
    }

    if (showSpeedSheet) {
        PlaybackSpeedSheet(
            currentSpeed = audioState.playbackSpeed,
            onSelectSpeed = onSelectSpeed,
            onDismiss = { showSpeedSheet = false }
        )
    }

    if (showLyricsSheet) {
        LyricsSheet(
            title = trackMetadata.displayTitle,
            artist = trackMetadata.artist,
            lyricsLines = trackMetadata.lyricsLines,
            lyricsSource = trackMetadata.lyricsSource,
            currentPosMs = audioState.currentPosMs,
            onPickLyricsFile = {
                lyricsPickerLauncher.launch(arrayOf("text/*", "application/octet-stream"))
            },
            onDismiss = { showLyricsSheet = false }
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

@Composable
private fun AudioTrackInfoBlock(
    title: String,
    artist: String,
    formatAndBitrate: String,
    sleepTimerRemainingSec: Int
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp
            ),
            color = PlayerPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = artist,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
            color = PlayerPalette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = PlayerPalette.GlassPillFill,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = PlayerPalette.VividViolet,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = formatAndBitrate,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = PlayerPalette.TextPrimary
                    )
                }
            }

            if (sleepTimerRemainingSec > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PlayerPalette.NeonPurple.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, PlayerPalette.BrightAzure.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = PlayerPalette.BrightAzure,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${sleepTimerRemainingSec / 60}m",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = PlayerPalette.BrightAzure
                        )
                    }
                }
            }
        }
    }
}
