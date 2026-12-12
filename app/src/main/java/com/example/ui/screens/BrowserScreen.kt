package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.BookmarkEntity
import com.example.data.model.BrowserTabState
import com.example.data.model.DetectedMedia
import com.example.data.model.MediaType
import com.example.data.network.AdBlockEngine
import com.example.data.network.MediaSniffer
import com.example.ui.components.AnimatedHeroDownloaderCard
import com.example.ui.components.ClipboardDetectBanner
import com.example.ui.components.FormatBadge
import com.example.ui.components.HomeAmbientBackground
import com.example.ui.components.HomeBrandTopBar
import com.example.ui.components.HomeGlassSearchRow
import com.example.ui.components.MediaFormatSelectorPanel
import com.example.ui.components.MediaTypeIconBadge
import com.example.ui.components.PasteMediaUrlSheet
import com.example.ui.components.PopularSitesSection
import com.example.ui.components.PulsingDownloadFab
import com.example.ui.components.QuickAccessSection
import com.example.ui.components.RecentDownloadsSection
import com.example.ui.theme.CoralOrange
import com.example.ui.theme.CrimsonPink
import com.example.ui.theme.ElectricSky
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MediaVaultGradients
import com.example.ui.viewmodel.MediaVaultViewModel
import com.example.util.FormatUtils
import com.example.util.LocalUiStrings
import kotlinx.coroutines.delay
import org.json.JSONArray
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.DownloadItemEntity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowserScreen(
    viewModel: MediaVaultViewModel,
    onNavigateToQueue: () -> Unit,
    onNavigateToLibrary: () -> Unit = {},
    onPlayItem: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val detectedMedia by viewModel.detectedMedia.collectAsStateWithLifecycle()
    val queueDownloads by viewModel.queueDownloads.collectAsStateWithLifecycle()
    val completedDownloads by viewModel.completedDownloads.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val pendingUrl by viewModel.pendingLoadUrl.collectAsStateWithLifecycle()
    val isProbing by viewModel.isProbingUrl.collectAsStateWithLifecycle()
    val isVerifyingBrowserMedia by viewModel.isVerifyingBrowserMedia.collectAsStateWithLifecycle()
    val resolvedPageMedia by viewModel.resolvedPageMedia.collectAsStateWithLifecycle()
    val probeError by viewModel.probeError.collectAsStateWithLifecycle()
    val uiStrings = LocalUiStrings.current

    val activeQueueCount = remember(queueDownloads) {
        queueDownloads.count {
            it.parsedStatus == com.example.data.model.DownloadStatus.DOWNLOADING ||
                it.parsedStatus == com.example.data.model.DownloadStatus.QUEUED
        }
    }

    var addressInput by remember(browserState.currentUrl, activeTabId) {
        mutableStateOf(if (browserState.isHomeVisible) "" else browserState.currentUrl)
    }
    var showDetectedSheet by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var pasteInitialUrl by remember { mutableStateOf("") }
    var pasteInitialMediaType by remember { mutableStateOf(MediaType.VIDEO) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewKey by remember { mutableIntStateOf(0) }
    var isLifecycleResumed by remember { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumed = true
                    runCatching { webViewRef?.onResume() }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleResumed = false
                    runCatching { webViewRef?.onPause() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var detectedClipboardUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClipboardUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(browserState.isHomeVisible) {
        if (browserState.isHomeVisible) {
            val clipText = clipboard.getText()?.text?.trim().orEmpty()
            val match = Regex("https?://\\S+").find(clipText)?.value
            detectedClipboardUrl = if (!match.isNullOrBlank() && match != dismissedClipboardUrl) {
                match
            } else {
                null
            }
        }
    }

    BackHandler(enabled = !browserState.isHomeVisible) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            viewModel.showBrowserHome()
        }
    }

    LaunchedEffect(pendingUrl, webViewRef, webViewKey) {
        val wv = webViewRef ?: return@LaunchedEffect
        val urlToLoad = pendingUrl
        if (!urlToLoad.isNullOrBlank()) {
            wv.loadUrl(urlToLoad)
            viewModel.consumePendingLoadUrl()
        } else if (!browserState.isHomeVisible &&
            browserState.currentUrl.startsWith("http") &&
            wv.url.isNullOrBlank()
        ) {
            wv.loadUrl(browserState.currentUrl)
        }
    }

    LaunchedEffect(browserState.isHomeVisible, browserState.currentUrl, isLifecycleResumed) {
        if (isLifecycleResumed && !browserState.isHomeVisible && browserState.currentUrl.isNotBlank()) {
            while (true) {
                delay(2500L)
                webViewRef?.let { wv ->
                    runCatching {
                        wv.evaluateJavascript(MediaSniffer.INJECT_MEDIA_HOOK_JS, null)
                        scanWebViewDom(wv, viewModel::onDomMediaFound)
                    }
                }
            }
        }
    }

    DisposableEffect(webViewKey) {
        onDispose {
            val old = webViewRef
            webViewRef = null
            if (old != null) {
                runCatching {
                    old.stopLoading()
                    old.removeJavascriptInterface("MediaVaultBridge")
                    (old.parent as? ViewGroup)?.removeView(old)
                    old.webViewClient = WebViewClient()
                    old.destroy()
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (browserState.isHomeVisible) {
            HomeAmbientBackground()
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (browserState.isHomeVisible) {
                HomeBrandTopBar(
                    adBlockEnabled = preferences.adBlockEnabled,
                    blockedAdsCount = browserState.sessionBlockedAds,
                    tabCount = tabs.size,
                    activeQueueCount = activeQueueCount,
                    onOpenTabs = { showTabsSheet = true },
                    onToggleAdBlock = { viewModel.toggleAdBlock(!preferences.adBlockEnabled) },
                    onOpenDownloads = onNavigateToQueue
                )
                HomeGlassSearchRow(
                    query = addressInput,
                    onQueryChange = { addressInput = it },
                    onSubmitUrlOrSearch = {
                        focusManager.clearFocus()
                        viewModel.openUrlInBrowser(addressInput)
                    },
                    onPasteButtonClick = {
                        val clip = clipboard.getText()?.text?.trim().orEmpty()
                        val urlMatch = Regex("https?://\\S+").find(clip)?.value.orEmpty()
                        viewModel.clearResolvedPageMedia()
                        pasteInitialUrl = urlMatch
                        pasteInitialMediaType = MediaType.VIDEO
                        showPasteSheet = true
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            } else {
                // Active Browser Omnibox & Controls Toolbar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("browser_url_field"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.browser_url_hint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = when {
                                        browserState.isIncognito -> Icons.Rounded.VisibilityOff
                                        browserState.isHomeVisible -> Icons.Rounded.Search
                                        else -> Icons.Rounded.Language
                                    },
                                    contentDescription = if (browserState.isIncognito) "Private Mode" else null,
                                    tint = if (browserState.isIncognito) Color(0xFFA855F7) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (addressInput.isNotEmpty()) {
                                    IconButton(onClick = { addressInput = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear URL",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            clipboard.getText()?.text?.trim()?.let { clip ->
                                                addressInput = clip
                                                viewModel.openUrlInBrowser(clip)
                                                focusManager.clearFocus()
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = "Paste URL",
                                            tint = CrimsonPink,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    viewModel.openUrlInBrowser(addressInput)
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )

                        // Ad-Block Shield Toggle Pill
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { viewModel.toggleAdBlock(!preferences.adBlockEnabled) }
                                .testTag("ad_block_toggle"),
                            color = if (preferences.adBlockEnabled) {
                                EmeraldSuccess.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (preferences.adBlockEnabled) EmeraldSuccess.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = if (preferences.adBlockEnabled) {
                                        stringResource(R.string.ad_block_active)
                                    } else {
                                        stringResource(R.string.ad_block_paused)
                                    },
                                    tint = if (preferences.adBlockEnabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (preferences.adBlockEnabled) {
                                        browserState.sessionBlockedAds.toString()
                                    } else {
                                        "OFF"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (preferences.adBlockEnabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Multi-Tab Switcher Button
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showTabsSheet = true }
                                .testTag("browser_tabs_button"),
                            color = if (browserState.isIncognito) {
                                Color(0xFFA855F7).copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (browserState.isIncognito) Color(0xFFA855F7).copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tabs.size.toString(),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (browserState.isIncognito) Color(0xFFD8B4FE) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // VidMate-style Top-Right Download Tray Icon with live count badge
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onNavigateToQueue)
                                .testTag("header_downloads_button"),
                            color = CrimsonPink.copy(alpha = 0.16f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                CrimsonPink.copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Open Downloads",
                                    tint = CrimsonPink,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (activeQueueCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(CoralOrange),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = activeQueueCount.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active Web Navigation Toolbar
                    AnimatedVisibility(visible = !browserState.isHomeVisible) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (webViewRef?.canGoBack() == true) webViewRef?.goBack()
                                    else viewModel.showBrowserHome()
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                            IconButton(
                                onClick = { webViewRef?.goForward() },
                                enabled = webViewRef?.canGoForward() == true
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
                            }
                            IconButton(onClick = { viewModel.showBrowserHome() }) {
                                Icon(Icons.Rounded.Home, contentDescription = "Browser Home")
                            }
                            IconButton(onClick = { webViewRef?.reload() }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
                            }
                            IconButton(
                                onClick = {
                                    viewModel.addBookmark(
                                        title = browserState.pageTitle.ifBlank { browserState.currentUrl },
                                        url = browserState.currentUrl
                                    )
                                }
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Bookmark page")
                            }
                            IconButton(onClick = {
                                viewModel.clearResolvedPageMedia()
                                showPasteSheet = true
                            }) {
                                Icon(Icons.Rounded.Link, contentDescription = "Paste direct URL", tint = CrimsonPink)
                            }
                        }
                    }

                    if (!browserState.isHomeVisible && browserState.isLoading) {
                        LinearProgressIndicator(
                            progress = { (browserState.loadProgress / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = CrimsonPink,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    }
                }
            }
            }

            // Content Area: Home Dashboard OR Live WebView
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                // Keep WebView properly sized to prevent 0dp surface glitches; toggle View visibility cleanly
                key(webViewKey) {
                    MediaSniffingWebView(
                        adBlockEnabled = preferences.adBlockEnabled,
                        isVisible = !browserState.isHomeVisible,
                        onWebViewCreated = { webViewRef = it },
                        onRenderProcessCrashed = {
                            webViewRef = null
                            webViewKey++
                        },
                        onPageStarted = viewModel::onPageStarted,
                        onPageFinished = viewModel::onPageFinished,
                        onVisitedHistoryChanged = viewModel::onVisitedHistoryChanged,
                        onProgressChanged = viewModel::onLoadProgress,
                        onResourceSeen = viewModel::onResourceUrlSeen,
                        onBridgeMediaFound = viewModel::onBridgeMediaFound,
                        onBridgePlayerJsonFound = viewModel::onBridgePlayerJsonFound,
                        onDomMediaFound = viewModel::onDomMediaFound,
                        onAdBlocked = viewModel::onAdBlocked,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (browserState.isHomeVisible) {
                    BrowserHomeDashboard(
                        bookmarks = bookmarks,
                        recentDownloads = completedDownloads.take(3),
                        clipboardUrl = detectedClipboardUrl,
                        onAnalyzeClipboardUrl = { url ->
                            viewModel.clearResolvedPageMedia()
                            pasteInitialUrl = url
                            pasteInitialMediaType = MediaType.VIDEO
                            showPasteSheet = true
                            viewModel.downloadDirectUrl(url) {
                                viewModel.clearResolvedPageMedia()
                                showPasteSheet = false
                                onNavigateToQueue()
                            }
                        },
                        onDismissClipboard = {
                            dismissedClipboardUrl = detectedClipboardUrl
                            detectedClipboardUrl = null
                        },
                        onOpenBookmark = { viewModel.openUrlInBrowser(it.url) },
                        onDeleteBookmark = { viewModel.deleteBookmark(it.id) },
                        onAddBookmarkClick = { showAddBookmarkDialog = true },
                        onPasteLinkClick = { preferredType ->
                            viewModel.clearResolvedPageMedia()
                            pasteInitialUrl = ""
                            pasteInitialMediaType = preferredType
                            showPasteSheet = true
                        },
                        onPlayItem = onPlayItem,
                        onNavigateToLibrary = onNavigateToLibrary,
                        onShareItem = { item ->
                            viewModel.createShareIntent(item)?.let { runCatching { context.startActivity(it) } }
                        },
                        onOpenWithItem = { item ->
                            viewModel.createOpenWithIntent(item)?.let { runCatching { context.startActivity(it) } }
                        },
                        onDeleteItem = { item -> viewModel.deleteDownload(item) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Signature Floating Pink-Orange Download FAB when browsing
        if (!browserState.isHomeVisible) {
            PulsingDownloadFab(
                detectedCount = detectedMedia.size,
                onClick = {
                    scanWebViewDom(webViewRef, viewModel::onDomMediaFound)
                    viewModel.refreshBrowserDetectedStreams()
                    showDetectedSheet = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 18.dp)
            )
        }
    }

    if (showDetectedSheet) {
        DetectedMediaSheet(
            detectedMedia = detectedMedia,
            isVerifying = isVerifyingBrowserMedia,
            onDismiss = { showDetectedSheet = false },
            onDownload = { media ->
                viewModel.downloadDetected(media)
                showDetectedSheet = false
                onNavigateToQueue()
            },
            onDownloadAll = {
                viewModel.downloadAllDetected(detectedMedia)
                showDetectedSheet = false
                onNavigateToQueue()
            },
            onPasteDirectClick = {
                showDetectedSheet = false
                viewModel.clearResolvedPageMedia()
                showPasteSheet = true
            }
        )
    }

    if (showPasteSheet) {
        PasteMediaUrlSheet(
            initialUrl = pasteInitialUrl,
            initialMediaType = pasteInitialMediaType,
            isProbing = isProbing,
            resolvedItems = resolvedPageMedia,
            errorMessage = probeError,
            onDismiss = {
                viewModel.clearResolvedPageMedia()
                pasteInitialUrl = ""
                showPasteSheet = false
            },
            onStartDownload = { url, title, type ->
                viewModel.downloadDirectUrl(
                    rawUrl = url,
                    customTitle = title,
                    preferredType = type
                ) {
                    viewModel.clearResolvedPageMedia()
                    pasteInitialUrl = ""
                    showPasteSheet = false
                    onNavigateToQueue()
                }
            },
            onDownloadResolvedItem = { media, title ->
                viewModel.downloadDetected(media, title)
                viewModel.clearResolvedPageMedia()
                pasteInitialUrl = ""
                showPasteSheet = false
                onNavigateToQueue()
            },
            onOpenInBrowser = { url ->
                viewModel.clearResolvedPageMedia()
                pasteInitialUrl = ""
                showPasteSheet = false
                viewModel.openUrlInBrowser(url)
            }
        )
    }

    if (showTabsSheet) {
        BrowserTabsSheet(
            tabs = tabs,
            activeTabId = activeTabId,
            onSelectTab = {
                viewModel.switchToTab(it)
                showTabsSheet = false
            },
            onCloseTab = { viewModel.closeTab(it) },
            onNewTab = { incognito ->
                viewModel.createNewTab(incognito = incognito)
                showTabsSheet = false
            },
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showAddBookmarkDialog) {
        AddBookmarkDialog(
            onDismiss = { showAddBookmarkDialog = false },
            onSave = { title, url ->
                viewModel.addBookmark(title, url)
                showAddBookmarkDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserTabsSheet(
    tabs: List<BrowserTabState>,
    activeTabId: Long,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Open Browser Tabs (${tabs.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close tabs sheet")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onNewTab(false) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPink)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Tab")
                }
                OutlinedButton(
                    onClick = { onNewTab(true) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = Color(0xFFA855F7), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Private Tab")
                }
            }

            tabs.forEach { tab ->
                val isSelected = tab.id == activeTabId
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) CrimsonPink.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isSelected) CrimsonPink else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectTab(tab.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (tab.isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Tab,
                            contentDescription = null,
                            tint = if (tab.isIncognito) Color(0xFFA855F7) else CrimsonPink
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { "Home" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (tab.isHomeVisible || tab.url.isBlank()) {
                                    if (tab.isIncognito) "Private Mode • Home" else "MediaVault Home"
                                } else tab.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onCloseTab(tab.id) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close tab")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserHomeDashboard(
    bookmarks: List<BookmarkEntity>,
    recentDownloads: List<DownloadItemEntity>,
    clipboardUrl: String?,
    onAnalyzeClipboardUrl: (String) -> Unit,
    onDismissClipboard: () -> Unit,
    onOpenBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (BookmarkEntity) -> Unit,
    onAddBookmarkClick: () -> Unit,
    onPasteLinkClick: (MediaType) -> Unit,
    onPlayItem: (Long) -> Unit,
    onNavigateToLibrary: () -> Unit,
    onShareItem: (DownloadItemEntity) -> Unit,
    onOpenWithItem: (DownloadItemEntity) -> Unit,
    onDeleteItem: (DownloadItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiStrings = LocalUiStrings.current
    var bookmarkToRemove by remember { mutableStateOf<BookmarkEntity?>(null) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (!clipboardUrl.isNullOrBlank()) {
            item {
                ClipboardDetectBanner(
                    clipboardUrl = clipboardUrl,
                    title = uiStrings.clipboardFoundTitle,
                    analyzeLabel = uiStrings.clipboardAnalyzeBtn,
                    onAnalyzeClick = { onAnalyzeClipboardUrl(clipboardUrl) },
                    onDismiss = onDismissClipboard,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        item {
            AnimatedHeroDownloaderCard(
                title = uiStrings.heroTitle,
                subtitle = uiStrings.heroSubtitle,
                ctaLabel = uiStrings.pasteLinkDownload,
                onPasteLinkClick = { onPasteLinkClick(MediaType.VIDEO) },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item {
            PopularSitesSection(
                bookmarks = bookmarks,
                onOpenBookmark = onOpenBookmark,
                onLongPressBookmark = { bookmarkToRemove = it },
                onAddBookmarkClick = onAddBookmarkClick
            )
        }

        item {
            QuickAccessSection(
                onMusicDownloadClick = { onPasteLinkClick(MediaType.AUDIO) },
                onVideoDownloadClick = { onPasteLinkClick(MediaType.VIDEO) },
                onMoreClick = onNavigateToLibrary
            )
        }

        item {
            RecentDownloadsSection(
                recentItems = recentDownloads,
                onPlayItem = onPlayItem,
                onSeeAllClick = onNavigateToLibrary,
                onPasteLinkClick = { onPasteLinkClick(MediaType.VIDEO) },
                onShareItem = onShareItem,
                onOpenWithItem = onOpenWithItem,
                onDeleteItem = onDeleteItem
            )
        }
    }

    bookmarkToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { bookmarkToRemove = null },
            title = { Text("Remove Site") },
            text = { Text("Remove \"${target.title}\" from Popular Sites?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteBookmark(target)
                    bookmarkToRemove = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { bookmarkToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private class MediaVaultJsBridge(
    private val onMediaFoundCallback: (url: String, tag: String, quality: String) -> Unit,
    private val onPlayerJsonFoundCallback: (jsonStr: String, pageUrl: String) -> Unit,
    private val onPageUrlChangedCallback: (url: String, title: String) -> Unit
) {
    @JavascriptInterface
    fun onMediaFound(url: String, tag: String, quality: String) {
        onMediaFoundCallback(url, tag, quality)
    }

    @JavascriptInterface
    fun onPlayerJsonFound(jsonStr: String, pageUrl: String) {
        onPlayerJsonFoundCallback(jsonStr, pageUrl)
    }

    @JavascriptInterface
    fun onPageUrlChanged(url: String, title: String) {
        onPageUrlChangedCallback(url, title)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MediaSniffingWebView(
    adBlockEnabled: Boolean,
    isVisible: Boolean,
    onWebViewCreated: (WebView) -> Unit,
    onRenderProcessCrashed: () -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String, String) -> Unit,
    onVisitedHistoryChanged: (String, String) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onResourceSeen: (String) -> Unit,
    onBridgeMediaFound: (String, String, String) -> Unit,
    onBridgePlayerJsonFound: (String, String) -> Unit,
    onDomMediaFound: (List<Triple<String, String, String>>) -> Unit,
    onAdBlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestAdBlock = rememberUpdatedStateValue(adBlockEnabled)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.WHITE)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                }
                addJavascriptInterface(
                    MediaVaultJsBridge(
                        onMediaFoundCallback = { url, tag, quality ->
                            post { onBridgeMediaFound(url, tag, quality) }
                        },
                        onPlayerJsonFoundCallback = { jsonStr, pageUrl ->
                            post { onBridgePlayerJsonFound(jsonStr, pageUrl) }
                        },
                        onPageUrlChangedCallback = { url, title ->
                            post { onVisitedHistoryChanged(url, title) }
                        }
                    ),
                    "MediaVaultBridge"
                )
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        runCatching {
                            view?.stopLoading()
                            (view?.parent as? ViewGroup)?.removeView(view)
                            view?.destroy()
                        }
                        post { onRenderProcessCrashed() }
                        return true
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val reqUri = request?.url ?: return false
                        val scheme = reqUri.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https") {
                            return false
                        }
                        if (scheme == "intent") {
                            val raw = reqUri.toString()
                            val fallback = Regex("S\\.browser_fallback_url=([^;]+)")
                                .find(raw)?.groupValues?.getOrNull(1)
                                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                            if (!fallback.isNullOrBlank() && (fallback.startsWith("http://") || fallback.startsWith("https://"))) {
                                view?.loadUrl(fallback)
                            }
                        }
                        return true
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        if (!url.isNullOrBlank()) onPageStarted(url)
                        view?.evaluateJavascript(MediaSniffer.INJECT_MEDIA_HOOK_JS, null)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!url.isNullOrBlank()) {
                            onPageFinished(url, view?.title.orEmpty())
                        }
                        view?.evaluateJavascript(MediaSniffer.INJECT_MEDIA_HOOK_JS, null)
                        scanWebViewDom(view, onDomMediaFound)
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        if (!url.isNullOrBlank()) {
                            onVisitedHistoryChanged(url, view?.title.orEmpty())
                            view?.evaluateJavascript(MediaSniffer.INJECT_MEDIA_HOOK_JS, null)
                            scanWebViewDom(view, onDomMediaFound)
                        }
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString()
                        if (latestAdBlock.value && AdBlockEngine.isAdUrl(reqUrl)) {
                            post { onAdBlocked() }
                            return AdBlockEngine.emptyBlockedResponse()
                        }
                        if (!reqUrl.isNullOrBlank()) {
                            post { onResourceSeen(reqUrl) }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }
                }
                visibility = if (isVisible) View.VISIBLE else View.INVISIBLE
                onWebViewCreated(this)
            }
        },
        update = { webView ->
            val targetVis = if (isVisible) View.VISIBLE else View.INVISIBLE
            if (webView.visibility != targetVis) {
                webView.visibility = targetVis
            }
        }
    )
}

@Composable
private fun <T> rememberUpdatedStateValue(value: T): androidx.compose.runtime.State<T> {
    return androidx.compose.runtime.rememberUpdatedState(value)
}

private fun scanWebViewDom(
    webView: WebView?,
    onDomMediaFound: (List<Triple<String, String, String>>) -> Unit
) {
    webView?.evaluateJavascript(MediaSniffer.DOM_SCANNER_JS) { raw ->
        if (raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
        runCatching {
            val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                org.json.JSONTokener(raw).nextValue().toString()
            } else {
                raw
            }
            val arr = JSONArray(unquoted)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val entry = arr.optString(i)
                    val parts = entry.split("||")
                    if (parts.isNotEmpty() && parts[0].startsWith("http")) {
                        add(
                            Triple(
                                parts[0],
                                parts.getOrNull(1).orEmpty().ifBlank { "VIDEO" },
                                parts.getOrNull(2).orEmpty()
                            )
                        )
                    }
                }
            }
            if (parsed.isNotEmpty()) {
                onDomMediaFound(parsed)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetectedMediaSheet(
    detectedMedia: List<DetectedMedia>,
    isVerifying: Boolean = false,
    onDismiss: () -> Unit,
    onDownload: (DetectedMedia) -> Unit,
    onDownloadAll: () -> Unit,
    onPasteDirectClick: () -> Unit
) {
    val enrichedMedia = remember(detectedMedia) {
        MediaSniffer.withAudioExtractionFallback(detectedMedia)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stringResource(R.string.detected_media_title)} (${enrichedMedia.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (detectedMedia.size > 1) {
                        TextButton(onClick = onDownloadAll) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("All", color = CrimsonPink)
                        }
                    }
                    TextButton(onClick = onPasteDirectClick) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste Link")
                    }
                }
            }

            if (isVerifying) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape),
                        color = CrimsonPink,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                    Text(
                        text = "Verifying real audio/video streams and exact file sizes...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (enrichedMedia.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = CrimsonPink,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = stringResource(R.string.no_media_detected),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = onPasteDirectClick) {
                            Text(stringResource(R.string.paste_direct_url))
                        }
                    }
                }
            } else {
                MediaFormatSelectorPanel(
                    items = enrichedMedia,
                    onDownloadFormat = onDownload
                )
            }
        }
    }
}

@Composable
private fun AddBookmarkDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_bookmark)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Site Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://archive.org") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, url) },
                enabled = url.isNotBlank()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
