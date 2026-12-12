package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.MediaType
import com.example.ui.player.AudioPlayerScreen
import com.example.ui.player.PlayerAmbientBackdrop
import com.example.ui.player.PlayerPalette
import com.example.ui.player.PlaylistNavigator
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.viewmodel.MediaVaultViewModel

@Composable
fun PlayerScreen(
    itemId: Long,
    viewModel: MediaVaultViewModel,
    onBack: () -> Unit,
    onSwitchItem: (Long) -> Unit
) {
    val context = LocalContext.current
    val item by viewModel.observeItem(itemId).collectAsStateWithLifecycle(initialValue = null)
    val library by viewModel.completedDownloads.collectAsStateWithLifecycle()
    val vaultLibrary by viewModel.vaultDownloads.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val videoShuffleEnabled by viewModel.videoShuffleEnabled.collectAsStateWithLifecycle()
    val playbackHistory by viewModel.playbackHistory.collectAsStateWithLifecycle()

    val currentItem = item
    val playableUri = remember(currentItem?.id, currentItem?.localPath, currentItem?.mediaStoreUri) {
        currentItem?.let { viewModel.getPlayableUri(it) }
    }

    LaunchedEffect(currentItem?.id) {
        val target = currentItem ?: return@LaunchedEffect
        if (target.parsedMediaType == MediaType.AUDIO) {
            viewModel.playAudioInBackground(target)
        } else {
            if (audioState.isPlaying) {
                viewModel.audioController.togglePlayPause()
            }
        }
    }

    if (currentItem == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PlayerPalette.DeepBlack),
            contentAlignment = Alignment.Center
        ) {
            PlayerAmbientBackdrop(showBottomRibbons = false, showCenterGlow = true)
            CircularProgressIndicator(color = PlayerPalette.BrightAzure)
        }
        return
    }

    val isAudioItem = currentItem.parsedMediaType == MediaType.AUDIO
    val sourcePool = remember(currentItem.isVaulted, library, vaultLibrary) {
        if (currentItem.isVaulted) vaultLibrary else library
    }
    val playlist = remember(sourcePool, currentItem.parsedMediaType) {
        PlaylistNavigator.scopedPlaylist(sourcePool, currentItem.parsedMediaType)
    }

    val shuffleActive = if (isAudioItem) audioState.isShuffleEnabled else videoShuffleEnabled
    val hasPrevious = remember(playlist, currentItem.id, shuffleActive) {
        PlaylistNavigator.canGoPrevious(playlist, currentItem.id, shuffleActive)
    }
    val hasNext = remember(playlist, currentItem.id, shuffleActive) {
        PlaylistNavigator.canGoNext(playlist, currentItem.id, shuffleActive)
    }

    fun navigatePrevious() {
        val prevId = PlaylistNavigator.previousItemId(
            playlist = playlist,
            currentId = currentItem.id,
            shuffle = shuffleActive,
            history = playbackHistory
        )
        if (prevId != null) {
            viewModel.pushPlaybackHistory(currentItem.id)
            onSwitchItem(prevId)
        }
    }

    fun navigateNext() {
        val nextId = PlaylistNavigator.nextItemId(
            playlist = playlist,
            currentId = currentItem.id,
            shuffle = shuffleActive
        )
        if (nextId != null) {
            viewModel.pushPlaybackHistory(currentItem.id)
            onSwitchItem(nextId)
        }
    }

    if (isAudioItem) {
        AudioPlayerScreen(
            item = currentItem,
            playableUri = playableUri,
            audioState = audioState,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            onBack = onBack,
            onPrevious = ::navigatePrevious,
            onNext = ::navigateNext,
            onTogglePlayPause = { viewModel.audioController.togglePlayPause() },
            onSeekTo = { targetMs -> viewModel.audioController.seekTo(targetMs) },
            onToggleShuffle = {
                viewModel.audioController.setShuffleEnabled(!audioState.isShuffleEnabled)
            },
            onToggleRepeat = {
                viewModel.audioController.setRepeatOne(!audioState.isRepeatOne)
            },
            onSelectSpeed = { spd ->
                viewModel.audioController.setPlaybackSpeed(spd)
            },
            onSelectEqPreset = { preset ->
                viewModel.audioController.applyEqualizerPreset(preset)
            },
            onSelectSleepMinutes = { mins ->
                viewModel.audioController.setSleepTimerMinutes(mins)
            },
            onOpenWith = {
                viewModel.createOpenWithIntent(currentItem)?.let { context.startActivity(it) }
            },
            onShare = {
                viewModel.createShareIntent(currentItem)?.let { context.startActivity(it) }
            },
            onConfirmDelete = {
                if (audioState.currentItem?.id == currentItem.id) {
                    viewModel.audioController.stopAndClear()
                }
                viewModel.deleteDownload(currentItem)
                onBack()
            }
        )
    } else {
        VideoPlayerScreen(
            item = currentItem,
            playableUri = playableUri,
            showShuffleButton = playlist.size > 1,
            isShuffleEnabled = videoShuffleEnabled,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            onBack = onBack,
            onPrevious = ::navigatePrevious,
            onNext = ::navigateNext,
            onToggleShuffle = { viewModel.toggleVideoShuffle() },
            onOpenWith = {
                viewModel.createOpenWithIntent(currentItem)?.let { context.startActivity(it) }
            },
            onShare = {
                viewModel.createShareIntent(currentItem)?.let { context.startActivity(it) }
            },
            onConfirmDelete = {
                viewModel.deleteDownload(currentItem)
                onBack()
            }
        )
    }
}
