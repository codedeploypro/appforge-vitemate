package com.example.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.player.EqPreset

@Composable
fun PlayerSettingsMenu(
    expanded: Boolean,
    isAudio: Boolean,
    sleepTimerRemainingSec: Int = 0,
    aspectRatioLabel: String = "Fit",
    canUsePip: Boolean = false,
    onDismiss: () -> Unit,
    onSleepTimer: () -> Unit = {},
    onPipClick: () -> Unit = {},
    onCycleAspectRatio: () -> Unit = {},
    onLockControls: () -> Unit = {},
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(PlayerPalette.NavySurface)
            .testTag("player_settings_menu")
    ) {
        if (isAudio) {
            DropdownMenuItem(
                text = {
                    val suffix = if (sleepTimerRemainingSec > 0) " (${sleepTimerRemainingSec / 60}m)" else ""
                    Text("Sleep Timer$suffix", color = PlayerPalette.TextPrimary)
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = if (sleepTimerRemainingSec > 0) PlayerPalette.BrightAzure else PlayerPalette.TextSecondary
                    )
                },
                onClick = {
                    onDismiss()
                    onSleepTimer()
                },
                modifier = Modifier.testTag("player_sleep_button")
            )
        } else {
            if (canUsePip) {
                DropdownMenuItem(
                    text = { Text("Picture-in-Picture", color = PlayerPalette.TextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = null,
                            tint = PlayerPalette.BrightAzure
                        )
                    },
                    onClick = {
                        onDismiss()
                        onPipClick()
                    },
                    modifier = Modifier.testTag("player_pip_button")
                )
            }
            DropdownMenuItem(
                text = { Text("Aspect Ratio ($aspectRatioLabel)", color = PlayerPalette.TextPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AspectRatio,
                        contentDescription = null,
                        tint = PlayerPalette.TextSecondary
                    )
                },
                onClick = {
                    onDismiss()
                    onCycleAspectRatio()
                },
                modifier = Modifier.testTag("player_aspect_button")
            )
            DropdownMenuItem(
                text = { Text("Lock Controls", color = PlayerPalette.TextPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = PlayerPalette.TextSecondary
                    )
                },
                onClick = {
                    onDismiss()
                    onLockControls()
                },
                modifier = Modifier.testTag("player_lock_button")
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_open_with), color = PlayerPalette.TextPrimary) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = PlayerPalette.TextSecondary
                )
            },
            onClick = {
                onDismiss()
                onOpenWith()
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_share), color = PlayerPalette.TextPrimary) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = PlayerPalette.TextSecondary
                )
            },
            onClick = {
                onDismiss()
                onShare()
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_delete), color = Color(0xFFF87171)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Color(0xFFF87171)
                )
            },
            onClick = {
                onDismiss()
                onDelete()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaybackSpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = PlayerPalette.BrightAzure)
                Text(
                    text = "Playback Speed",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PlayerPalette.TextPrimary
                )
            }
            Text(
                text = "Adjust playback speed from 0.5x to 2.0x.",
                style = MaterialTheme.typography.bodySmall,
                color = PlayerPalette.TextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speedOptions.forEach { spd ->
                    val selected = kotlin.math.abs(currentSpeed - spd) < 0.02f
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectSpeed(spd)
                            onDismiss()
                        },
                        label = {
                            Text(
                                text = formatSpeedLabel(spd),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PlayerPalette.NeonPurple.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = PlayerPalette.TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = PlayerPalette.BrightAzure,
                            borderColor = Color.White.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerSheet(
    currentPreset: EqPreset,
    onSelectPreset: (EqPreset) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = PlayerPalette.BrightAzure)
                Text(
                    text = "5-Band Audio Equalizer",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PlayerPalette.TextPrimary
                )
            }
            Text(
                text = "Tune sound profile in real time for headphones & speakers.",
                style = MaterialTheme.typography.bodySmall,
                color = PlayerPalette.TextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqPreset.entries.forEach { preset ->
                    val selected = currentPreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = {
                            Text(
                                text = preset.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PlayerPalette.NeonPurple.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = PlayerPalette.TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = PlayerPalette.BrightAzure,
                            borderColor = Color.White.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    remainingSec: Int,
    onSelectMinutes: (Int) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = PlayerPalette.BrightAzure)
                Text(
                    text = "Sleep Timer",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PlayerPalette.TextPrimary
                )
            }
            if (remainingSec > 0) {
                Text(
                    text = "Playback will pause in ${remainingSec / 60}m ${remainingSec % 60}s",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PlayerPalette.BrightAzure
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min").forEach { (mins, label) ->
                    val selected = (mins == 0 && remainingSec == 0) ||
                        (mins > 0 && remainingSec in ((mins - 1) * 60 + 1)..(mins * 60))
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectMinutes(mins)
                            onDismiss()
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PlayerPalette.NeonPurple.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = PlayerPalette.TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = PlayerPalette.BrightAzure,
                            borderColor = Color.White.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    title: String,
    artist: String,
    lyricsLines: List<LyricLine>,
    lyricsSource: String,
    currentPosMs: Long,
    onPickLyricsFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeLineIndex = lyricsLines.indexOfLast { line ->
        line.timestampMs != null && line.timestampMs <= currentPosMs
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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = PlayerPalette.BrightAzure)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PlayerPalette.TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = if (lyricsSource.isNotBlank()) "$artist • $lyricsSource" else artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = PlayerPalette.TextSecondary,
                        maxLines = 1
                    )
                }
            }

            if (lyricsLines.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 340.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(lyricsLines) { idx, line ->
                            val isActive = idx == activeLineIndex
                            Text(
                                text = line.text,
                                style = if (isActive) {
                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                color = if (isActive) PlayerPalette.BrightAzure else PlayerPalette.TextSecondary
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No embedded lyrics found in this audio file",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = PlayerPalette.TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Place a matching .lrc file alongside the audio or load a .lrc / .txt lyrics file from your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlayerPalette.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onPickLyricsFile()
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PlayerPalette.BrightAzure.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = PlayerPalette.BrightAzure),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lyrics_pick_file_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = "  Load Lyrics File (.lrc / .txt)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
fun DeleteMediaDialog(
    title: String,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PlayerPalette.NavySurface,
        titleContentColor = PlayerPalette.TextPrimary,
        textContentColor = PlayerPalette.TextSecondary,
        title = { Text("Delete File") },
        text = { Text("Delete \"$title\" permanently?") },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = PlayerPalette.TextSecondary)
            }
        }
    )
}

fun formatSpeedLabel(speed: Float): String {
    val rounded = ((speed * 100f).toInt())
    return when {
        rounded % 100 == 0 -> "${rounded / 100}.0x"
        rounded % 10 == 0 -> "${rounded / 100}.${(rounded % 100) / 10}x"
        else -> "${speed}x"
    }
}
