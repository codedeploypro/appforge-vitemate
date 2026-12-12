package com.example.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Hd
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
fun VideoControlPanel(
    isPlaying: Boolean,
    showShuffleButton: Boolean,
    isShuffleEnabled: Boolean,
    isRepeatOne: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    volumeFraction: Float,
    isSubtitleActive: Boolean,
    selectedQuality: VideoQualityOption,
    playbackSpeed: Float,
    isFullscreen: Boolean,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    GlassControlContainer(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = if (compact) 22.dp else 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 12.dp else 14.dp,
                    vertical = if (compact) 10.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            // Row 1: Shuffle (playlist mode), Previous, Play/Pause, Next, Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showShuffleButton) {
                    PlayerTransportButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle playlist",
                        active = isShuffleEnabled,
                        onClick = onToggleShuffle,
                        buttonSize = if (compact) 40.dp else 44.dp,
                        modifier = Modifier.testTag("player_shuffle_button")
                    )
                }

                PlayerTransportButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous video",
                    enabled = hasPrevious,
                    onClick = onPrevious,
                    buttonSize = if (compact) 40.dp else 46.dp,
                    modifier = Modifier.testTag("player_prev_button")
                )

                PlayerPrimaryPlayButton(
                    isPlaying = isPlaying,
                    onClick = onTogglePlayPause,
                    size = if (compact) 52.dp else 64.dp,
                    modifier = Modifier.testTag("player_play_pause_button")
                )

                PlayerTransportButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next video",
                    enabled = hasNext,
                    onClick = onNext,
                    buttonSize = if (compact) 40.dp else 46.dp,
                    modifier = Modifier.testTag("player_next_button")
                )

                PlayerTransportButton(
                    icon = if (isRepeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat video",
                    active = isRepeatOne,
                    onClick = onToggleRepeat,
                    buttonSize = if (compact) 40.dp else 44.dp,
                    modifier = Modifier.testTag("player_repeat_button")
                )
            }

            // Row 2: Volume Slider | Subtitle / CC | Quality | Speed | Fullscreen inside nested glass pill
            GlassSecondaryPill(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = if (compact) 4.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CompactVolumeControl(
                        volumeFraction = volumeFraction,
                        onVolumeChange = onVolumeChange,
                        modifier = Modifier.weight(if (compact) 1.5f else 1.25f)
                    )
                    GlassVerticalDivider()
                    SecondaryPanelAction(
                        icon = Icons.Rounded.ClosedCaption,
                        label = "Subtitle",
                        active = isSubtitleActive,
                        compactLabel = !compact,
                        onClick = onOpenSubtitles,
                        modifier = Modifier.testTag("video_subtitle_button")
                    )
                    GlassVerticalDivider()
                    SecondaryPanelAction(
                        icon = Icons.Rounded.Hd,
                        label = if (selectedQuality == VideoQualityOption.AUTO) "Quality" else selectedQuality.label,
                        active = selectedQuality != VideoQualityOption.AUTO,
                        compactLabel = !compact,
                        onClick = onOpenQuality,
                        modifier = Modifier.testTag("video_quality_button")
                    )
                    GlassVerticalDivider()
                    SecondaryPanelAction(
                        icon = Icons.Rounded.Speed,
                        label = formatSpeedLabel(playbackSpeed),
                        active = kotlin.math.abs(playbackSpeed - 1f) > 0.01f,
                        compactLabel = !compact,
                        onClick = onOpenSpeed,
                        modifier = Modifier.testTag("player_speed_button")
                    )
                    GlassVerticalDivider()
                    SecondaryPanelAction(
                        icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        label = "",
                        active = isFullscreen,
                        compactLabel = false,
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("video_fullscreen_button")
                    )
                }
            }
        }
    }
}
