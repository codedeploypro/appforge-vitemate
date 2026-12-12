package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadItemEntity
import com.example.data.model.LibraryFilter
import com.example.data.model.LibrarySort
import com.example.data.model.MediaType
import com.example.ui.components.FormatBadge
import com.example.ui.theme.CrimsonPink
import com.example.ui.theme.ElectricSky
import com.example.ui.theme.MediaVaultGradients
import com.example.ui.viewmodel.MediaVaultViewModel
import com.example.util.FormatUtils
import java.io.File

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import com.example.ui.components.VaultPinDialog
import com.example.util.LocalUiStrings

@Composable
fun LibraryScreen(
    viewModel: MediaVaultViewModel,
    onPlayItem: (Long) -> Unit,
    onNavigateToBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val items by viewModel.filteredLibrary.collectAsStateWithLifecycle()
    val allCompleted by viewModel.completedDownloads.collectAsStateWithLifecycle()
    val vaultItems by viewModel.vaultDownloads.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val selectedSort by viewModel.librarySort.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isGridLayout by viewModel.isGridLayout.collectAsStateWithLifecycle()
    val uiStrings = LocalUiStrings.current

    var showSearchBar by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showImportMenu by remember { mutableStateOf(false) }
    var showVaultPinDialog by remember { mutableStateOf(false) }
    var pendingVaultItem by remember { mutableStateOf<DownloadItemEntity?>(null) }
    var itemToDelete by remember { mutableStateOf<DownloadItemEntity?>(null) }
    var itemToRename by remember { mutableStateOf<DownloadItemEntity?>(null) }
    var itemForDetails by remember { mutableStateOf<DownloadItemEntity?>(null) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importMediaUri(uri, MediaType.VIDEO)
        }
    }

    val audioDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importMediaUri(uri, null)
        }
    }

    val videoCount = remember(allCompleted) { allCompleted.count { it.parsedMediaType == MediaType.VIDEO } }
    val audioCount = remember(allCompleted) { allCompleted.count { it.parsedMediaType == MediaType.AUDIO } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = uiStrings.downloadManager,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    showSearchBar = !showSearchBar
                    if (!showSearchBar) viewModel.setSearchQuery("")
                }) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search files")
                }

                IconButton(onClick = viewModel::toggleGridLayout) {
                    Icon(
                        imageVector = if (isGridLayout) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        contentDescription = "Toggle grid or list view"
                    )
                }

                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort downloads")
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Newest first") },
                            onClick = {
                                viewModel.setLibrarySort(LibrarySort.NEWEST)
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Name (A–Z)") },
                            onClick = {
                                viewModel.setLibrarySort(LibrarySort.NAME)
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Largest size") },
                            onClick = {
                                viewModel.setLibrarySort(LibrarySort.SIZE)
                                showSortMenu = false
                            }
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showImportMenu = true },
                        modifier = Modifier.testTag("import_media_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.import_media), tint = CrimsonPink)
                    }
                    DropdownMenu(
                        expanded = showImportMenu,
                        onDismissRequest = { showImportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Import Video (Photo Picker)") },
                            leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null) },
                            onClick = {
                                showImportMenu = false
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Import Audio / Media File") },
                            leadingIcon = { Icon(Icons.Rounded.Audiotrack, contentDescription = null) },
                            onClick = {
                                showImportMenu = false
                                audioDocumentLauncher.launch(arrayOf("audio/*", "video/*"))
                            }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = showSearchBar) {
            TextField(
                value = searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                placeholder = { Text(stringResource(R.string.search_files_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
        }

        // Filter Chips: All / Video / Audio / Private Vault
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedFilter == LibraryFilter.ALL,
                onClick = { viewModel.setLibraryFilter(LibraryFilter.ALL) },
                label = { Text("${uiStrings.filterAll} (${allCompleted.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CrimsonPink.copy(alpha = 0.2f),
                    selectedLabelColor = CrimsonPink
                ),
                modifier = Modifier.testTag("filter_all_chip")
            )
            FilterChip(
                selected = selectedFilter == LibraryFilter.VIDEO,
                onClick = { viewModel.setLibraryFilter(LibraryFilter.VIDEO) },
                label = { Text("${uiStrings.filterVideo} ($videoCount)") },
                leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CrimsonPink.copy(alpha = 0.2f),
                    selectedLabelColor = CrimsonPink,
                    selectedLeadingIconColor = CrimsonPink
                ),
                modifier = Modifier.testTag("filter_video_chip")
            )
            FilterChip(
                selected = selectedFilter == LibraryFilter.AUDIO,
                onClick = { viewModel.setLibraryFilter(LibraryFilter.AUDIO) },
                label = { Text("${uiStrings.filterAudio} ($audioCount)") },
                leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ElectricSky.copy(alpha = 0.2f),
                    selectedLabelColor = ElectricSky,
                    selectedLeadingIconColor = ElectricSky
                ),
                modifier = Modifier.testTag("filter_audio_chip")
            )
            FilterChip(
                selected = selectedFilter == LibraryFilter.VAULT,
                onClick = {
                    if (isVaultUnlocked && preferences.vaultPinHash.isNotBlank()) {
                        viewModel.setLibraryFilter(LibraryFilter.VAULT)
                    } else {
                        showVaultPinDialog = true
                    }
                },
                label = {
                    Text(
                        if (isVaultUnlocked && preferences.vaultPinHash.isNotBlank()) {
                            "${uiStrings.filterVault} (${vaultItems.size})"
                        } else {
                            uiStrings.filterVault
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isVaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFA855F7).copy(alpha = 0.22f),
                    selectedLabelColor = Color(0xFFD8B4FE),
                    selectedLeadingIconColor = Color(0xFFD8B4FE)
                ),
                modifier = Modifier.testTag("filter_vault_chip")
            )
            if (selectedFilter == LibraryFilter.VAULT && isVaultUnlocked) {
                TextButton(onClick = { viewModel.lockVault() }) {
                    Text("Lock", color = CrimsonPink)
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = CrimsonPink,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.library_empty_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(R.string.library_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onNavigateToBrowser,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPink)
                        ) {
                            Text("Browse & Download")
                        }
                        OutlinedButton(
                            onClick = { audioDocumentLauncher.launch(arrayOf("audio/*", "video/*")) }
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                }
            }
        } else if (isGridLayout) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    LibraryGridCard(
                        item = item,
                        onPlay = { onPlayItem(item.id) },
                        onShare = {
                            viewModel.createShareIntent(item)?.let { intent ->
                                context.startActivity(intent)
                            }
                        },
                        onDelete = { itemToDelete = item },
                        onRename = { itemToRename = item },
                        onOpenWith = {
                            viewModel.createOpenWithIntent(item)?.let { intent ->
                                context.startActivity(intent)
                            }
                        },
                        onExtractAudio = { viewModel.extractAudioFromVideo(item) },
                        onToggleVault = {
                            if (!item.isVaulted && preferences.vaultPinHash.isBlank()) {
                                pendingVaultItem = item
                                showVaultPinDialog = true
                            } else {
                                viewModel.setVaultStatus(item, !item.isVaulted)
                            }
                        },
                        onDetails = { itemForDetails = item }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    LibraryListRow(
                        item = item,
                        onPlay = { onPlayItem(item.id) },
                        onShare = {
                            viewModel.createShareIntent(item)?.let { intent ->
                                context.startActivity(intent)
                            }
                        },
                        onDelete = { itemToDelete = item },
                        onRename = { itemToRename = item },
                        onOpenWith = {
                            viewModel.createOpenWithIntent(item)?.let { intent ->
                                context.startActivity(intent)
                            }
                        },
                        onExtractAudio = { viewModel.extractAudioFromVideo(item) },
                        onToggleVault = {
                            if (!item.isVaulted && preferences.vaultPinHash.isBlank()) {
                                pendingVaultItem = item
                                showVaultPinDialog = true
                            } else {
                                viewModel.setVaultStatus(item, !item.isVaulted)
                            }
                        },
                        onDetails = { itemForDetails = item }
                    )
                }
            }
        }
    }

    if (showVaultPinDialog) {
        val isSetup = preferences.vaultPinHash.isBlank()
        VaultPinDialog(
            isSetupMode = isSetup,
            onDismiss = {
                showVaultPinDialog = false
                pendingVaultItem = null
            },
            onSubmitPin = { enteredPin ->
                if (isSetup) {
                    viewModel.setVaultPin(enteredPin)
                    pendingVaultItem?.let { target ->
                        viewModel.setVaultStatus(target, true)
                    } ?: run {
                        viewModel.setLibraryFilter(LibraryFilter.VAULT)
                    }
                    pendingVaultItem = null
                    showVaultPinDialog = false
                    true
                } else {
                    val ok = viewModel.unlockVault(enteredPin)
                    if (ok) {
                        viewModel.setLibraryFilter(LibraryFilter.VAULT)
                        showVaultPinDialog = false
                    }
                    ok
                }
            }
        )
    }

    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete Media") },
            text = { Text("Remove \"${target.title}\" from MediaVault and device storage?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDownload(target)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    itemToRename?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { itemToRename = null },
            title = { Text(stringResource(R.string.action_rename)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Title") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameDownload(target.id, newName)
                        itemToRename = null
                    },
                    enabled = newName.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToRename = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    itemForDetails?.let { target ->
        AlertDialog(
            onDismissRequest = { itemForDetails = null },
            title = { Text(target.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("File: ${target.fileName}", style = MaterialTheme.typography.bodySmall)
                    Text("Format: ${target.formatExtension.uppercase()} (${target.mimeType})", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${FormatUtils.formatBytes(target.totalBytes)}", style = MaterialTheme.typography.bodySmall)
                    if (target.durationMs > 0L) {
                        Text("Duration: ${FormatUtils.formatDuration(target.durationMs)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Source: ${target.sourceUrl}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            },
            confirmButton = {
                TextButton(onClick = { itemForDetails = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun LibraryGridCard(
    item: DownloadItemEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onOpenWith: () -> Unit,
    onExtractAudio: () -> Unit,
    onToggleVault: () -> Unit,
    onDetails: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    val thumbFile = remember(item.thumbnailPath) {
        item.thumbnailPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clickable(onClick = onPlay)
            .testTag("library_card_${item.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (thumbFile != null) {
                AsyncImage(
                    model = thumbFile,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (item.parsedMediaType == MediaType.AUDIO) {
                                MediaVaultGradients.AudioArtwork
                            } else {
                                Brush.linearGradient(listOf(Color(0xFF1D2233), Color(0xFF131622)))
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.parsedMediaType == MediaType.AUDIO) {
                            Icons.Rounded.MusicNote
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = null,
                        tint = if (item.parsedMediaType == MediaType.AUDIO) ElectricSky else CrimsonPink,
                        modifier = Modifier.size(46.dp)
                    )
                }
            }

            // Top badges row (Duration + Format)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.62f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (item.parsedMediaType == MediaType.AUDIO) {
                                Icons.Rounded.MusicNote
                            } else {
                                Icons.Rounded.Videocam
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (item.durationMs > 0L) FormatUtils.formatDuration(item.durationMs)
                            else FormatUtils.formatBytes(item.totalBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                FormatBadge(extension = item.formatExtension, mediaType = item.parsedMediaType)
            }

            // Bottom overlay bar (matching Download Manager screenshot: title + Share / Delete / More)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.92f)
                            )
                        )
                    )
                    .padding(top = 18.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.action_share),
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_play)) },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onPlay()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_rename)) },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onRename()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_open_with)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenWith()
                                }
                            )
                            if (item.parsedMediaType == MediaType.VIDEO) {
                                DropdownMenuItem(
                                    text = { Text("Extract Audio (M4A)") },
                                    leadingIcon = { Icon(Icons.Rounded.Audiotrack, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onExtractAudio()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (item.isVaulted) "Restore from Vault" else "Move to Private Vault") },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onToggleVault()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Details") },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onDetails()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryListRow(
    item: DownloadItemEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onOpenWith: () -> Unit,
    onExtractAudio: () -> Unit,
    onToggleVault: () -> Unit,
    onDetails: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    val thumbFile = remember(item.thumbnailPath) {
        item.thumbnailPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (item.parsedMediaType == MediaType.AUDIO) {
                            Icons.Rounded.MusicNote
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = null,
                        tint = if (item.parsedMediaType == MediaType.AUDIO) ElectricSky else CrimsonPink,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FormatBadge(extension = item.formatExtension, mediaType = item.parsedMediaType)
                    Text(
                        text = buildString {
                            append(FormatUtils.formatBytes(item.totalBytes))
                            if (item.durationMs > 0L) {
                                append(" • ")
                                append(FormatUtils.formatDuration(item.durationMs))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        onClick = {
                            showMoreMenu = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open_with)) },
                        onClick = {
                            showMoreMenu = false
                            onOpenWith()
                        }
                    )
                    if (item.parsedMediaType == MediaType.VIDEO) {
                        DropdownMenuItem(
                            text = { Text("Extract Audio (M4A)") },
                            onClick = {
                                showMoreMenu = false
                                onExtractAudio()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (item.isVaulted) "Restore from Vault" else "Move to Private Vault") },
                        onClick = {
                            showMoreMenu = false
                            onToggleVault()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Details") },
                        onClick = {
                            showMoreMenu = false
                            onDetails()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        onClick = {
                            showMoreMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}
