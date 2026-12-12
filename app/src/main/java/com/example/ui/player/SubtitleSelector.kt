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
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import java.util.Locale

data class SubtitleTrackInfo(
    val id: String,
    val label: String,
    val language: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

object SubtitleTrackHelper {
    @androidx.annotation.OptIn(UnstableApi::class)
    fun extractTextTracks(tracks: Tracks): List<SubtitleTrackInfo> {
        val list = mutableListOf<SubtitleTrackInfo>()
        tracks.groups.forEachIndexed { gIdx, group ->
            if (group.type == C.TRACK_TYPE_TEXT) {
                for (tIdx in 0 until group.length) {
                    val format = group.getTrackFormat(tIdx)
                    val langCode = format.language.orEmpty()
                    val readableLang = if (langCode.isNotBlank() && langCode != C.LANGUAGE_UNDETERMINED) {
                        Locale.forLanguageTag(langCode).displayLanguage.replaceFirstChar { it.uppercase() }
                    } else {
                        "Subtitle ${list.size + 1}"
                    }
                    val label = format.label?.takeIf { it.isNotBlank() } ?: readableLang
                    list += SubtitleTrackInfo(
                        id = "${gIdx}_$tIdx",
                        label = label,
                        language = langCode.uppercase(),
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        isSelected = group.isTrackSelected(tIdx)
                    )
                }
            }
        }
        return list
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun selectSubtitleTrack(
        trackSelector: DefaultTrackSelector,
        tracks: Tracks,
        selectedTrack: SubtitleTrackInfo?
    ) {
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (selectedTrack == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val group = tracks.groups.getOrNull(selectedTrack.groupIndex)
            if (group != null && selectedTrack.trackIndex < group.length) {
                builder.addOverride(
                    TrackSelectionOverride(group.mediaTrackGroup, listOf(selectedTrack.trackIndex))
                )
            }
        }
        trackSelector.setParameters(builder.build())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSelector(
    subtitleTracks: List<SubtitleTrackInfo>,
    isSubtitlesEnabled: Boolean,
    externalSubtitleName: String?,
    onDisableSubtitles: () -> Unit,
    onSelectTrack: (SubtitleTrackInfo) -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit
) {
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
                    imageVector = Icons.Rounded.ClosedCaption,
                    contentDescription = null,
                    tint = PlayerPalette.BrightAzure
                )
                Column {
                    Text(
                        text = "Subtitles / CC",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = PlayerPalette.TextPrimary
                    )
                    Text(
                        text = when {
                            subtitleTracks.isEmpty() -> "No embedded subtitle tracks in this video"
                            else -> "${subtitleTracks.size} subtitle track(s) available"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PlayerPalette.TextSecondary
                    )
                }
            }

            // Off Option
            val isOffSelected = !isSubtitlesEnabled || subtitleTracks.none { it.isSelected }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isOffSelected) PlayerPalette.NeonPurple.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.04f),
                border = BorderStroke(
                    1.dp,
                    if (isOffSelected) PlayerPalette.BrightAzure.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDisableSubtitles()
                        onDismiss()
                    }
                    .testTag("subtitle_option_off")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Off",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isOffSelected) Color.White else PlayerPalette.TextPrimary
                    )
                    Icon(
                        imageVector = if (isOffSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isOffSelected) PlayerPalette.BrightAzure else PlayerPalette.TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Embedded / Loaded Subtitle Tracks
            subtitleTracks.forEach { track ->
                val isSelected = isSubtitlesEnabled && track.isSelected
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) PlayerPalette.NeonPurple.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) PlayerPalette.BrightAzure.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectTrack(track)
                            onDismiss()
                        }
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
                                text = track.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isSelected) Color.White else PlayerPalette.TextPrimary
                            )
                            val subInfo = externalSubtitleName?.takeIf { track.label.contains(it, true) }
                                ?: track.language.ifBlank { "CC Track" }
                            Text(
                                text = subInfo,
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

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onPickExternalSubtitle()
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PlayerPalette.BrightAzure.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = PlayerPalette.BrightAzure),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_pick_file_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "  Load External Subtitle (.srt / .vtt)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}
