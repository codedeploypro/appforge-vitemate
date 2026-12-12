package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.ui.components.FormatBadge
import com.example.ui.components.GradientProgressBar
import com.example.ui.components.MediaTypeIconBadge
import com.example.ui.components.PasteMediaUrlSheet
import com.example.ui.theme.CoralOrange
import com.example.ui.theme.CrimsonPink
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MediaVaultGradients
import com.example.ui.viewmodel.MediaVaultViewModel
import com.example.util.FormatUtils

@Composable
fun QueueScreen(
    viewModel: MediaVaultViewModel,
    onPlayItem: (Long) -> Unit,
    onNavigateToBrowser: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val queueDownloads by viewModel.queueDownloads.collectAsStateWithLifecycle()
    val completedDownloads by viewModel.completedDownloads.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isProbing by viewModel.isProbingUrl.collectAsStateWithLifecycle()
    val resolvedPageMedia by viewModel.resolvedPageMedia.collectAsStateWithLifecycle()
    val probeError by viewModel.probeError.collectAsStateWithLifecycle()

    var showAddUrlSheet by remember { mutableStateOf(false) }

    val activeSpeedBytesPerSec = remember(queueDownloads) {
        queueDownloads
            .filter { it.parsedStatus == DownloadStatus.DOWNLOADING }
            .sumOf { it.speedBytesPerSec }
    }
    val activeCount = remember(queueDownloads) {
        queueDownloads.count { it.parsedStatus == DownloadStatus.DOWNLOADING || it.parsedStatus == DownloadStatus.QUEUED }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.queue_title),
                style = MaterialTheme.typography.headlineMedium
            )
            Button(
                onClick = {
                    viewModel.clearResolvedPageMedia()
                    showAddUrlSheet = true
                },
                modifier = Modifier
                    .height(42.dp)
                    .testTag("queue_add_url_button"),
                contentPadding = PaddingValues(horizontal = 14.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPink)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.add_url_download))
            }
        }

        // Rocket Speed Banner (Inspired by "3x Faster Download" screenshot)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MediaVaultGradients.HorizontalAccent)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RocketLaunch,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (activeSpeedBytesPerSec > 0L) {
                                FormatUtils.formatSpeed(activeSpeedBytesPerSec)
                            } else if (preferences.fastModeEnabled) {
                                "3x Engine Boost On"
                            } else {
                                "Standard Speed"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = if (activeCount > 0) "$activeCount active transfer(s)" else "Ready for audio & video streams",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }

                Switch(
                    checked = preferences.fastModeEnabled,
                    onCheckedChange = viewModel::toggleFastMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CrimsonPink,
                        checkedTrackColor = Color.White,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.testTag("fast_engine_switch")
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (queueDownloads.isEmpty() && completedDownloads.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = CrimsonPink,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.queue_empty_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(R.string.queue_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (queueDownloads.isNotEmpty()) {
                    item {
                        val hasActive = queueDownloads.any {
                            it.parsedStatus == DownloadStatus.DOWNLOADING || it.parsedStatus == DownloadStatus.QUEUED
                        }
                        val hasPaused = queueDownloads.any {
                            it.parsedStatus == DownloadStatus.PAUSED || it.parsedStatus == DownloadStatus.FAILED
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "In Progress (${queueDownloads.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                if (hasActive) {
                                    TextButton(onClick = viewModel::pauseAllDownloads) {
                                        Text("Pause All")
                                    }
                                }
                                if (hasPaused) {
                                    TextButton(onClick = viewModel::resumeAllDownloads) {
                                        Text("Resume All", color = CrimsonPink)
                                    }
                                }
                            }
                        }
                    }
                    items(queueDownloads, key = { it.id }) { item ->
                        ActiveDownloadCard(
                            item = item,
                            onPause = { viewModel.pauseDownload(item.id) },
                            onResume = { viewModel.resumeDownload(item.id) },
                            onCancel = { viewModel.cancelDownload(item.id) }
                        )
                    }
                }

                if (completedDownloads.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Recently Completed (${completedDownloads.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(completedDownloads.take(10), key = { it.id }) { item ->
                        CompletedQueueRow(
                            item = item,
                            onClick = { onPlayItem(item.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddUrlSheet) {
        PasteMediaUrlSheet(
            isProbing = isProbing,
            resolvedItems = resolvedPageMedia,
            errorMessage = probeError,
            onDismiss = {
                viewModel.clearResolvedPageMedia()
                showAddUrlSheet = false
            },
            onStartDownload = { url, title, type ->
                viewModel.downloadDirectUrl(
                    rawUrl = url,
                    customTitle = title,
                    preferredType = type
                ) {
                    viewModel.clearResolvedPageMedia()
                    showAddUrlSheet = false
                }
            },
            onDownloadResolvedItem = { media, title ->
                viewModel.downloadDetected(media, title)
                viewModel.clearResolvedPageMedia()
                showAddUrlSheet = false
            },
            onOpenInBrowser = { url ->
                viewModel.clearResolvedPageMedia()
                showAddUrlSheet = false
                viewModel.openUrlInBrowser(url)
                onNavigateToBrowser()
            }
        )
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadItemEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val status = item.parsedStatus
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_item_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MediaTypeIconBadge(mediaType = item.parsedMediaType)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FormatBadge(extension = item.formatExtension, mediaType = item.parsedMediaType)
                        val progressSizeText = if (item.totalBytes > 0L) {
                            "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
                        } else {
                            FormatUtils.formatBytes(item.downloadedBytes)
                        }
                        Text(
                            text = progressSizeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Speed or Status Pill
                when (status) {
                    DownloadStatus.DOWNLOADING -> {
                        val eta = FormatUtils.formatEta(
                            totalBytes = item.totalBytes,
                            downloadedBytes = item.downloadedBytes,
                            speedBytesPerSec = item.speedBytesPerSec
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = FormatUtils.formatSpeed(item.speedBytesPerSec),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = CoralOrange
                            )
                            if (eta.isNotBlank()) {
                                Text(
                                    text = eta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        Text(
                            text = "Paused",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DownloadStatus.FAILED -> {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Failed",
                            tint = ErrorRed
                        )
                    }
                    else -> {
                        Text(
                            text = "Queued",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            GradientProgressBar(progress = item.progressFraction)

            if (status == DownloadStatus.FAILED && item.errorMessage.isNotBlank()) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorRed,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause download")
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume download", tint = CrimsonPink)
                        }
                    }
                    DownloadStatus.FAILED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry download", tint = CrimsonPink)
                        }
                    }
                    else -> Unit
                }
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel download",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedQueueRow(
    item: DownloadItemEntity,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MediaTypeIconBadge(mediaType = item.parsedMediaType)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.formatExtension.uppercase()} • ${FormatUtils.formatBytes(item.totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(CrimsonPink.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Completed",
                    tint = CrimsonPink,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
