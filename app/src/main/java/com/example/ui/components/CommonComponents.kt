package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DetectedMedia
import com.example.data.model.MediaType
import com.example.data.network.MediaSniffer
import com.example.ui.theme.CoralOrange
import com.example.ui.theme.CrimsonPink
import com.example.ui.theme.ElectricSky
import com.example.ui.theme.MediaVaultGradients
import com.example.util.FormatUtils

@Composable
fun GradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(CircleShape)
                    .background(MediaVaultGradients.HorizontalAccent)
            )
        }
    }
}

@Composable
fun FormatBadge(
    extension: String,
    mediaType: MediaType,
    modifier: Modifier = Modifier
) {
    val badgeColor = if (mediaType == MediaType.AUDIO) ElectricSky else CrimsonPink
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = badgeColor.copy(alpha = 0.18f),
        border = androidx.compose.foundation.BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
    ) {
        Text(
            text = extension.uppercase().ifBlank { if (mediaType == MediaType.AUDIO) "MP3" else "MP4" },
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = badgeColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun PulsingDownloadFab(
    detectedCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasMedia = detectedCount > 0
    val infiniteTransition = rememberInfiniteTransition(label = "fab_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (hasMedia) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    BadgedBox(
        modifier = modifier.testTag("browser_download_fab"),
        badge = {
            if (hasMedia) {
                Badge(
                    containerColor = Color.White,
                    contentColor = CrimsonPink
                ) {
                    Text(
                        text = detectedCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    ) {
        Box(
            modifier = Modifier
                .scale(scale)
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    brush = if (hasMedia) {
                        MediaVaultGradients.PrimaryAccent
                    } else {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    }
                )
                .border(
                    width = 2.dp,
                    color = if (hasMedia) Color.White.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Download detected media",
                tint = if (hasMedia) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PasteMediaUrlSheet(
    initialUrl: String = "",
    initialMediaType: MediaType = MediaType.VIDEO,
    isProbing: Boolean = false,
    resolvedItems: List<DetectedMedia> = emptyList(),
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onStartDownload: (url: String, title: String, mediaType: MediaType) -> Unit,
    onDownloadResolvedItem: ((DetectedMedia, String) -> Unit)? = null,
    onOpenInBrowser: ((String) -> Unit)? = null
) {
    val clipboard = LocalClipboardManager.current
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var titleInput by remember { mutableStateOf("") }
    var selectedType by remember(initialUrl, initialMediaType) {
        val extFromUrl = initialUrl.substringAfterLast('.', "").substringBefore('?').substringBefore('#').lowercase()
        mutableStateOf(
            if (extFromUrl in MediaSniffer.AUDIO_EXTENSIONS ||
                MediaSniffer.AUDIO_EXTENSIONS.any { initialUrl.contains(".$it", ignoreCase = true) }
            ) MediaType.AUDIO else initialMediaType
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Direct Audio & Video Download",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_paste_sheet_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Text(
                text = "Supports all video & audio formats: MP4, MKV, WebM, MOV, AVI, FLV, 3GP, TS, M3U8, MPD, MP3, M4A, AAC, WAV, FLAC, OGG, OPUS, WMA, AMR & more.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("direct_url_input"),
                label = { Text("Media URL (https://...)") },
                placeholder = { Text("https://example.com/video.mp4") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            clipboard.getText()?.text?.let { pasted ->
                                urlInput = pasted.trim()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Paste from clipboard",
                            tint = CrimsonPink
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CrimsonPink,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("direct_title_input"),
                label = { Text("File Name (Optional)") },
                placeholder = { Text("Auto-detected from stream") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedType == MediaType.VIDEO,
                    onClick = { selectedType = MediaType.VIDEO },
                    label = { Text("Video") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonPink.copy(alpha = 0.2f),
                        selectedLabelColor = CrimsonPink,
                        selectedLeadingIconColor = CrimsonPink
                    ),
                    modifier = Modifier.testTag("type_video_chip")
                )

                FilterChip(
                    selected = selectedType == MediaType.AUDIO,
                    onClick = { selectedType = MediaType.AUDIO },
                    label = { Text("Music / Audio") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricSky.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricSky,
                        selectedLeadingIconColor = ElectricSky
                    ),
                    modifier = Modifier.testTag("type_audio_chip")
                )
            }

            val formatHints = if (selectedType == MediaType.VIDEO) {
                listOf("MP4", "MKV", "WEBM", "MOV", "AVI", "FLV", "3GP", "TS", "M3U8", "MPD")
            } else {
                listOf("MP3", "M4A", "AAC", "WAV", "FLAC", "OGG", "OPUS", "WMA", "AMR")
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                formatHints.forEach { fmt ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedType == MediaType.VIDEO) {
                            CrimsonPink.copy(alpha = 0.12f)
                        } else {
                            ElectricSky.copy(alpha = 0.12f)
                        }
                    ) {
                        Text(
                            text = fmt,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selectedType == MediaType.VIDEO) CrimsonPink else ElectricSky,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CrimsonPink.copy(alpha = 0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonPink.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (onOpenInBrowser != null && urlInput.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onOpenInBrowser(urlInput.trim()) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open in Browser to Auto-Detect")
                            }
                        }
                    }
                }
            }

            if (resolvedItems.isNotEmpty()) {
                MediaFormatSelectorPanel(
                    items = resolvedItems,
                    initialCategory = selectedType,
                    titleOverride = titleInput.trim(),
                    onDownloadFormat = { chosen ->
                        onDownloadResolvedItem?.invoke(chosen, titleInput.trim())
                    }
                )
            }

            Button(
                onClick = { onStartDownload(urlInput.trim(), titleInput.trim(), selectedType) },
                enabled = urlInput.isNotBlank() && !isProbing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_direct_download_button"),
                contentPadding = PaddingValues(0.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(
                            brush = if (urlInput.isNotBlank()) MediaVaultGradients.HorizontalAccent
                            else Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.outline,
                                    MaterialTheme.colorScheme.outline
                                )
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White)
                            Text(
                                text = "Resolve & Download",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaTypeIconBadge(
    mediaType: MediaType,
    modifier: Modifier = Modifier
) {
    val bg = if (mediaType == MediaType.AUDIO) {
        ElectricSky.copy(alpha = 0.16f)
    } else {
        CrimsonPink.copy(alpha = 0.16f)
    }
    val tint = if (mediaType == MediaType.AUDIO) ElectricSky else CoralOrange
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (mediaType == MediaType.AUDIO) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun MediaFormatSelectorPanel(
    items: List<DetectedMedia>,
    initialCategory: MediaType? = null,
    titleOverride: String = "",
    onDownloadFormat: (DetectedMedia) -> Unit,
    modifier: Modifier = Modifier
) {
    val videoFormats = remember(items) { items.filter { it.mediaType == MediaType.VIDEO } }
    val audioFormats = remember(items) { items.filter { it.mediaType == MediaType.AUDIO } }

    var activeTab by remember(items, initialCategory) {
        mutableStateOf(
            when {
                initialCategory == MediaType.AUDIO && audioFormats.isNotEmpty() -> MediaType.AUDIO
                initialCategory == MediaType.VIDEO && videoFormats.isNotEmpty() -> MediaType.VIDEO
                videoFormats.isNotEmpty() -> MediaType.VIDEO
                else -> MediaType.AUDIO
            }
        )
    }

    val visibleFormats = if (activeTab == MediaType.VIDEO) videoFormats else audioFormats
    var selectedItem by remember(activeTab, visibleFormats) {
        mutableStateOf(visibleFormats.firstOrNull())
    }

    LaunchedEffect(visibleFormats) {
        if (selectedItem == null || visibleFormats.none {
                it.url == selectedItem?.url && it.mediaType == selectedItem?.mediaType && it.extension == selectedItem?.extension
            }
        ) {
            selectedItem = visibleFormats.firstOrNull()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Title Summary Card
        val previewTitle = titleOverride.ifBlank { items.firstOrNull()?.title.orEmpty() }
        if (previewTitle.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MediaTypeIconBadge(mediaType = activeTab)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = previewTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeTab == MediaType.AUDIO) {
                                "Select an Audio format to download"
                            } else {
                                "Select a Video format & resolution to download"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Video vs Audio Category Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isVideoTab = activeTab == MediaType.VIDEO
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isVideoTab) CrimsonPink.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (isVideoTab) 1.5.dp else 1.dp,
                    color = if (isVideoTab) CrimsonPink else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = videoFormats.isNotEmpty()) { activeTab = MediaType.VIDEO }
                    .testTag("format_tab_video")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = if (isVideoTab) CrimsonPink else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Video (${videoFormats.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isVideoTab) CrimsonPink else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            val isAudioTab = activeTab == MediaType.AUDIO
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isAudioTab) ElectricSky.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (isAudioTab) 1.5.dp else 1.dp,
                    color = if (isAudioTab) ElectricSky else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = audioFormats.isNotEmpty()) { activeTab = MediaType.AUDIO }
                    .testTag("format_tab_audio")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = if (isAudioTab) ElectricSky else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Audio (${audioFormats.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isAudioTab) ElectricSky else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // Selectable Format Cards
        if (visibleFormats.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (activeTab == MediaType.AUDIO) {
                        "No separate audio formats detected on this link."
                    } else {
                        "No video formats detected on this link."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            val accentColor = if (activeTab == MediaType.AUDIO) ElectricSky else CrimsonPink
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleFormats.forEach { media ->
                    val isSelected = selectedItem?.url == media.url &&
                        selectedItem?.mediaType == media.mediaType &&
                        selectedItem?.extension == media.extension
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedItem = media }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            FormatBadge(
                                extension = media.extension,
                                mediaType = media.mediaType
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                val formatDesc = buildString {
                                    append(media.extension.uppercase())
                                    if (media.qualityLabel.isNotBlank()) {
                                        append(" • ")
                                        append(media.qualityLabel)
                                    } else {
                                        append(if (media.mediaType == MediaType.AUDIO) " • Audio" else " • Video")
                                    }
                                }
                                Text(
                                    text = formatDesc,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subDesc = buildString {
                                    append(
                                        when {
                                            media.muxAudioUrl.isNotBlank() -> "Auto-Merged Video + Audio (HD/2K/4K)"
                                            media.extractAudioFromVideo -> "AAC audio extracted cleanly from stream"
                                            media.mediaType == MediaType.AUDIO && media.extension.equals("m4a", true) -> "Compatible AAC Audio (Recommended)"
                                            media.mediaType == MediaType.AUDIO && media.extension.equals("weba", true) -> "Opus WebM Audio"
                                            media.mediaType == MediaType.AUDIO -> "Direct Audio Stream"
                                            media.extension.equals("m3u8", true) -> "Adaptive HLS Video"
                                            else -> "Direct Video Stream"
                                        }
                                    )
                                    if (media.contentLengthBytes > 0L) {
                                        append(" • ")
                                        append(FormatUtils.formatBytes(media.contentLengthBytes))
                                    }
                                }
                                Text(
                                    text = subDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (media.contentLengthBytes > 0L) {
                                Text(
                                    text = FormatUtils.formatBytes(media.contentLengthBytes),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            }

            selectedItem?.let { activeChoice ->
                val ctaBrush = if (activeChoice.mediaType == MediaType.AUDIO) {
                    Brush.horizontalGradient(listOf(ElectricSky, Color(0xFF2563EB)))
                } else {
                    MediaVaultGradients.HorizontalAccent
                }
                val sizeLabel = if (activeChoice.contentLengthBytes > 0L) {
                    " • ${FormatUtils.formatBytes(activeChoice.contentLengthBytes)}"
                } else {
                    ""
                }
                val actionLabel = if (activeChoice.mediaType == MediaType.AUDIO) {
                    "Download Audio (${activeChoice.extension.uppercase()}$sizeLabel)"
                } else {
                    "Download Video (${activeChoice.extension.uppercase()}$sizeLabel)"
                }
                Button(
                    onClick = { onDownloadFormat(activeChoice) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("download_selected_format_button"),
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .background(ctaBrush, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White)
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
