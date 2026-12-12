package com.example.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun AudioControlPanel(
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    isRepeatOne: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    volumeFraction: Float,
    playbackSpeed: Float,
    hasLyrics: Boolean,
    isEqActive: Boolean,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenSpeed: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
    ) {
        // Row 1: Shuffle, Previous, Large Play/Pause, Next, Repeat inside rounded glass panel
        GlassControlContainer(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 26.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerTransportButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    active = isShuffleEnabled,
                    onClick = onToggleShuffle,
                    buttonSize = if (compact) 40.dp else 44.dp,
                    modifier = Modifier.testTag("player_shuffle_button")
                )
                PlayerTransportButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    enabled = hasPrevious,
                    onClick = onPrevious,
                    buttonSize = if (compact) 42.dp else 46.dp,
                    modifier = Modifier.testTag("player_prev_button")
                )
                PlayerPrimaryPlayButton(
                    isPlaying = isPlaying,
                    onClick = onTogglePlayPause,
                    size = if (compact) 56.dp else 66.dp,
                    modifier = Modifier.testTag("player_play_pause_button")
                )
                PlayerTransportButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    enabled = hasNext,
                    onClick = onNext,
                    buttonSize = if (compact) 42.dp else 46.dp,
                    modifier = Modifier.testTag("player_next_button")
                )
                PlayerTransportButton(
                    icon = if (isRepeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    active = isRepeatOne,
                    onClick = onToggleRepeat,
                    buttonSize = if (compact) 40.dp else 44.dp,
                    modifier = Modifier.testTag("player_repeat_button")
                )
            }
        }

        // Row 2: Volume Slider, Lyrics, EQ, Speed inside sleek bottom glass pill
        GlassSecondaryPill(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactVolumeControl(
                    volumeFraction = volumeFraction,
                    onVolumeChange = onVolumeChange,
                    modifier = Modifier.weight(1.35f)
                )
                GlassVerticalDivider()
                SecondaryPanelAction(
                    icon = Icons.Rounded.Lyrics,
                    label = "Lyrics",
                    active = hasLyrics,
                    onClick = onOpenLyrics,
                    modifier = Modifier.testTag("audio_lyrics_button")
                )
                GlassVerticalDivider()
                SecondaryPanelAction(
                    icon = Icons.Rounded.Equalizer,
                    label = "EQ",
                    active = isEqActive,
                    onClick = onOpenEq,
                    modifier = Modifier.testTag("player_eq_button")
                )
                GlassVerticalDivider()
                SecondaryPanelAction(
                    icon = Icons.Rounded.Speed,
                    label = formatSpeedLabel(playbackSpeed),
                    active = kotlin.math.abs(playbackSpeed - 1f) > 0.01f,
                    onClick = onOpenSpeed,
                    modifier = Modifier.testTag("player_speed_button")
                )
            }
        }
    }
}
