package com.example.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

enum class VideoQualityOption(val label: String, val maxHeight: Int) {
    AUTO("Auto", Int.MAX_VALUE),
    Q360P("360P", 360),
    Q480P("480P", 480),
    Q720P("720P", 720),
    Q1080P("1080P", 1080),
    Q1440P("1440P", 1440),
    Q2160P("4K (2160P)", 2160);

    companion object {
        val standardOptions = listOf(AUTO, Q360P, Q480P, Q720P, Q1080P)
    }
}

object VideoTrackHelper {
    @androidx.annotation.OptIn(UnstableApi::class)
    fun extractAvailableVideoHeights(tracks: Tracks): List<Int> {
        val heights = linkedSetOf<Int>()
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_VIDEO) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    if (format.height > 0 && group.isTrackSupported(i)) {
                        heights += format.height
                    }
                }
            }
        }
        return heights.sorted()
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun applyQualityConstraint(
        trackSelector: DefaultTrackSelector,
        option: VideoQualityOption
    ) {
        val builder = trackSelector.buildUponParameters()
        if (option == VideoQualityOption.AUTO) {
            builder.clearVideoSizeConstraints()
            builder.setForceHighestSupportedBitrate(false)
        } else {
            builder.setMaxVideoSize(Int.MAX_VALUE, option.maxHeight)
            builder.setForceHighestSupportedBitrate(true)
        }
        trackSelector.setParameters(builder.build())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoQualitySelector(
    selectedQuality: VideoQualityOption,
    activeVideoHeight: Int,
    availableTrackHeights: List<Int>,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onDismiss: () -> Unit
) {
    val options = buildList {
        addAll(VideoQualityOption.standardOptions)
        if (availableTrackHeights.any { it >= 1440 }) add(VideoQualityOption.Q1440P)
        if (availableTrackHeights.any { it >= 2160 }) add(VideoQualityOption.Q2160P)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PlayerPalette.NavySurface,
        contentColor = PlayerPalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Hd,
                    contentDescription = null,
                    tint = PlayerPalette.BrightAzure
                )
                Column {
                    Text(
                        text = "Video Quality",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = PlayerPalette.TextPrimary
                    )
                    val activeText = when {
                        activeVideoHeight > 0 && availableTrackHeights.size > 1 ->
                            "Playing ${activeVideoHeight}p • Adaptive multi-track stream"
                        activeVideoHeight > 0 ->
                            "Source resolution: ${activeVideoHeight}p"
                        else -> "Adjust stream resolution preference"
                    }
                    Text(
                        text = activeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = PlayerPalette.TextSecondary
                    )
                }
            }

            options.forEach { option ->
                val isSelected = option == selectedQuality
                val hasExactTrack = option == VideoQualityOption.AUTO ||
                    availableTrackHeights.any { it in (option.maxHeight - 40)..(option.maxHeight + 40) }
                val note = when {
                    option == VideoQualityOption.AUTO ->
                        if (activeVideoHeight > 0) "Recommended (${activeVideoHeight}p)" else "Recommended"
                    availableTrackHeights.size <= 1 && activeVideoHeight > 0 ->
                        if (option.maxHeight >= activeVideoHeight) "Matches source (${activeVideoHeight}p)" else "Max cap ${option.label}"
                    hasExactTrack -> "Available in stream"
                    else -> "Cap up to ${option.label}"
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) {
                        PlayerPalette.NeonPurple.copy(alpha = 0.20f)
                    } else {
                        Color.White.copy(alpha = 0.04f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) PlayerPalette.BrightAzure.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectQuality(option)
                            onDismiss()
                        }
                        .testTag("quality_option_${option.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isSelected) Color.White else PlayerPalette.TextPrimary
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) PlayerPalette.BrightAzure else PlayerPalette.TextMuted
                            )
                        }
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) PlayerPalette.BrightAzure else PlayerPalette.TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
