package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.BookmarkEntity
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DetectedMedia
import com.example.data.model.DownloadStatus
import com.example.data.model.LibraryFilter
import com.example.data.model.LibrarySort
import com.example.data.model.MediaType
import com.example.data.model.UserPreferences
import com.example.data.network.AdBlockEngine
import com.example.data.network.MediaSniffer
import com.example.data.network.UrlResolutionResult
import com.example.data.network.WebViewStreamExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

import com.example.data.model.BrowserTabState
import com.example.player.AudioControllerState
import com.example.player.EqPreset

data class BrowserUiState(
    val isHomeVisible: Boolean = true,
    val currentUrl: String = "",
    val pageTitle: String = "",
    val loadProgress: Int = 0,
    val isLoading: Boolean = false,
    val sessionBlockedAds: Int = 0,
    val isIncognito: Boolean = false
)

class MediaVaultViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val downloadRepo = container.downloadRepository
    private val prefsRepo = container.preferencesRepository
    private val bookmarkDao = container.database.bookmarkDao()
    val audioController = container.audioPlaybackController
    val audioState: StateFlow<AudioControllerState> = audioController.state

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val queueDownloads: StateFlow<List<DownloadItemEntity>> = downloadRepo.queueDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedDownloads: StateFlow<List<DownloadItemEntity>> = downloadRepo.completedDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaultDownloads: StateFlow<List<DownloadItemEntity>> = downloadRepo.vaultDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDownloads: StateFlow<List<DownloadItemEntity>> = downloadRepo.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = bookmarkDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _librarySort = MutableStateFlow(LibrarySort.NEWEST)
    val librarySort: StateFlow<LibrarySort> = _librarySort.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isGridLayout = MutableStateFlow(true)
    val isGridLayout: StateFlow<Boolean> = _isGridLayout.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _videoShuffleEnabled = MutableStateFlow(false)
    val videoShuffleEnabled: StateFlow<Boolean> = _videoShuffleEnabled.asStateFlow()

    private val _playbackHistory = MutableStateFlow<List<Long>>(emptyList())
    val playbackHistory: StateFlow<List<Long>> = _playbackHistory.asStateFlow()

    val filteredLibrary: StateFlow<List<DownloadItemEntity>> = combine(
        completedDownloads,
        vaultDownloads,
        _libraryFilter,
        _librarySort,
        _searchQuery
    ) { items, vaulted, filter, sort, query ->
        val sourceList = if (filter == LibraryFilter.VAULT) vaulted else items
        val filtered = sourceList.filter { item ->
            val matchesType = when (filter) {
                LibraryFilter.ALL, LibraryFilter.VAULT -> true
                LibraryFilter.VIDEO -> item.parsedMediaType == MediaType.VIDEO
                LibraryFilter.AUDIO -> item.parsedMediaType == MediaType.AUDIO
            }
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.formatExtension.contains(query, ignoreCase = true)
            matchesType && matchesQuery
        }
        when (sort) {
            LibrarySort.NEWEST -> filtered.sortedByDescending { it.createdAt }
            LibrarySort.NAME -> filtered.sortedBy { it.title.lowercase() }
            LibrarySort.SIZE -> filtered.sortedByDescending { it.totalBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val nextTabId = AtomicInteger(2)
    private val _tabs = MutableStateFlow(
        listOf(BrowserTabState(id = 1L, title = "Home", url = "", isHomeVisible = true, isIncognito = false))
    )
    val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(1L)
    val activeTabId: StateFlow<Long> = _activeTabId.asStateFlow()

    private val _browserState = MutableStateFlow(BrowserUiState())
    val browserState: StateFlow<BrowserUiState> = _browserState.asStateFlow()

    private val _detectedMedia = MutableStateFlow<List<DetectedMedia>>(emptyList())
    val detectedMedia: StateFlow<List<DetectedMedia>> = _detectedMedia.asStateFlow()

    private val _storageUsedBytes = MutableStateFlow(0L)
    val storageUsedBytes: StateFlow<Long> = _storageUsedBytes.asStateFlow()

    private val _isProbingUrl = MutableStateFlow(false)
    val isProbingUrl: StateFlow<Boolean> = _isProbingUrl.asStateFlow()

    private val _isVerifyingBrowserMedia = MutableStateFlow(false)
    val isVerifyingBrowserMedia: StateFlow<Boolean> = _isVerifyingBrowserMedia.asStateFlow()

    private val activeBrowserProbes = AtomicInteger(0)
    private val candidateProbeStatus = ConcurrentHashMap<String, Boolean>()
    private var lastResolvedPageUrl: String = ""

    private val _resolvedPageMedia = MutableStateFlow<List<DetectedMedia>>(emptyList())
    val resolvedPageMedia: StateFlow<List<DetectedMedia>> = _resolvedPageMedia.asStateFlow()

    private val _probeError = MutableStateFlow<String?>(null)
    val probeError: StateFlow<String?> = _probeError.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    // Triggers for WebView imperative actions from Compose
    private val _pendingLoadUrl = MutableStateFlow<String?>(null)
    val pendingLoadUrl: StateFlow<String?> = _pendingLoadUrl.asStateFlow()

    init {
        seedDefaultBookmarksIfEmpty()
        refreshStorageUsed()
    }

    private fun seedDefaultBookmarksIfEmpty() {
        viewModelScope.launch(Dispatchers.IO) {
            val currentSeedVersion = prefsRepo.getSocialSitesVersion()
            if (bookmarkDao.count() == 0 || currentSeedVersion < 3) {
                val existingHosts = bookmarkDao.observeAll().first().map { it.url.lowercase() }
                val defaults = listOf(
                    BookmarkEntity(title = "TikTok", url = "https://www.tiktok.com", category = "Social"),
                    BookmarkEntity(title = "YouTube", url = "https://m.youtube.com", category = "Video"),
                    BookmarkEntity(title = "Facebook", url = "https://m.facebook.com", category = "Social"),
                    BookmarkEntity(title = "Instagram", url = "https://www.instagram.com", category = "Social"),
                    BookmarkEntity(title = "Likee", url = "https://likee.video", category = "Social"),
                    BookmarkEntity(title = "SnackVideo", url = "https://www.snackvideo.com", category = "Social"),
                    BookmarkEntity(title = "Dailymotion", url = "https://www.dailymotion.com", category = "Video"),
                    BookmarkEntity(title = "Pinterest", url = "https://www.pinterest.com", category = "Social"),
                    BookmarkEntity(title = "Twitter", url = "https://x.com", category = "Social"),
                    BookmarkEntity(title = "Telegram", url = "https://t.me", category = "Social"),
                    BookmarkEntity(title = "WhatsApp", url = "https://web.whatsapp.com", category = "Social"),
                    BookmarkEntity(title = "Vimeo", url = "https://vimeo.com", category = "Video"),
                    BookmarkEntity(title = "SoundCloud", url = "https://soundcloud.com", category = "Audio"),
                    BookmarkEntity(title = "Mixkit", url = "https://mixkit.co/free-stock-video/", category = "Video"),
                    BookmarkEntity(title = "Jamendo", url = "https://www.jamendo.com", category = "Audio"),
                    BookmarkEntity(title = "Archive Video", url = "https://archive.org/details/movies", category = "Video"),
                    BookmarkEntity(title = "Archive Music", url = "https://archive.org/details/audio", category = "Audio"),
                    BookmarkEntity(title = "Google", url = "https://www.google.com", category = "Search")
                )
                defaults.forEach { site ->
                    val hostKey = site.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").removePrefix("m.").substringBefore('/')
                    if (existingHosts.none { it.contains(hostKey) }) {
                        bookmarkDao.insert(site)
                    }
                }
                prefsRepo.setSocialSitesVersion(3)
            }
        }
    }

    fun formatAddressInput(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
    }

    private fun syncActiveTab(
        url: String? = null,
        title: String? = null,
        isHomeVisible: Boolean? = null
    ) {
        val id = _activeTabId.value
        _tabs.update { list ->
            list.map { tab ->
                if (tab.id != id) tab
                else tab.copy(
                    url = url ?: tab.url,
                    title = title?.ifBlank { tab.title } ?: tab.title,
                    isHomeVisible = isHomeVisible ?: tab.isHomeVisible
                )
            }
        }
    }

    fun createNewTab(incognito: Boolean = false) {
        val id = nextTabId.getAndIncrement().toLong()
        val newTab = BrowserTabState(
            id = id,
            title = if (incognito) "Private Tab" else "New Tab",
            url = "",
            isHomeVisible = true,
            isIncognito = incognito
        )
        _tabs.update { it + newTab }
        _activeTabId.value = id
        _detectedMedia.value = emptyList()
        candidateProbeStatus.clear()
        lastResolvedPageUrl = ""
        _browserState.update {
            BrowserUiState(
                isHomeVisible = true,
                currentUrl = "",
                pageTitle = newTab.title,
                isIncognito = incognito,
                sessionBlockedAds = it.sessionBlockedAds
            )
        }
    }

    fun switchToTab(tabId: Long) {
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tabId
        _detectedMedia.value = emptyList()
        candidateProbeStatus.clear()
        lastResolvedPageUrl = ""
        _browserState.update {
            BrowserUiState(
                isHomeVisible = target.isHomeVisible,
                currentUrl = target.url,
                pageTitle = target.title,
                isIncognito = target.isIncognito,
                sessionBlockedAds = it.sessionBlockedAds
            )
        }
        if (!target.isHomeVisible && target.url.startsWith("http")) {
            _pendingLoadUrl.value = target.url
            resolveBrowserPageStreamsIfNeeded(target.url)
        }
    }

    fun closeTab(tabId: Long) {
        val current = _tabs.value
        if (current.size <= 1) {
            showBrowserHome()
            return
        }
        val remaining = current.filterNot { it.id == tabId }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            switchToTab(remaining.last().id)
        }
    }

    fun openUrlInBrowser(rawInput: String) {
        val resolved = formatAddressInput(rawInput)
        if (resolved.isBlank()) return
        resetDetectedForUrl(resolved)
        syncActiveTab(url = resolved, isHomeVisible = false)
        _browserState.update {
            it.copy(
                isHomeVisible = false,
                currentUrl = resolved,
                isLoading = true,
                loadProgress = 10
            )
        }
        _pendingLoadUrl.value = resolved
        resolveBrowserPageStreamsIfNeeded(resolved)
    }

    fun consumePendingLoadUrl() {
        _pendingLoadUrl.value = null
    }

    fun showBrowserHome() {
        syncActiveTab(isHomeVisible = true)
        _browserState.update { it.copy(isHomeVisible = true, isLoading = false, loadProgress = 0) }
    }

    fun onPageStarted(url: String) {
        val cleanNew = url.substringBefore('#')
        val cleanOld = _browserState.value.currentUrl.substringBefore('#')
        if (cleanNew != cleanOld) {
            resetDetectedForUrl(url)
        }
        syncActiveTab(url = url, isHomeVisible = false)
        _browserState.update {
            it.copy(isHomeVisible = false, currentUrl = url, isLoading = true)
        }
        resolveBrowserPageStreamsIfNeeded(url)
    }

    fun onPageFinished(url: String, title: String) {
        syncActiveTab(url = url, title = title, isHomeVisible = false)
        _browserState.update {
            it.copy(currentUrl = url, pageTitle = title, isLoading = false, loadProgress = 100)
        }
        resolveBrowserPageStreamsIfNeeded(url)
    }

    fun onVisitedHistoryChanged(url: String, title: String) {
        val prev = _browserState.value.currentUrl.substringBefore('#')
        val next = url.substringBefore('#')
        if (next.isNotBlank() && next != prev) {
            resetDetectedForUrl(url)
            resolveBrowserPageStreamsIfNeeded(url)
        }
        syncActiveTab(url = url.ifBlank { null }, title = title.ifBlank { null })
        _browserState.update {
            it.copy(
                currentUrl = url.ifBlank { it.currentUrl },
                pageTitle = title.ifBlank { it.pageTitle }
            )
        }
    }

    private fun isSamePageOrVideo(urlA: String, urlB: String): Boolean {
        val cleanA = urlA.substringBefore('#')
        val cleanB = urlB.substringBefore('#')
        if (cleanA == cleanB) return true
        val vidA = MediaSniffer.extractYouTubeVideoId(cleanA)
        val vidB = MediaSniffer.extractYouTubeVideoId(cleanB)
        return vidA != null && vidA == vidB
    }

    private fun beginBrowserProbe() {
        if (activeBrowserProbes.incrementAndGet() > 0) {
            _isVerifyingBrowserMedia.value = true
        }
    }

    private fun endBrowserProbe() {
        if (activeBrowserProbes.decrementAndGet() <= 0) {
            activeBrowserProbes.set(0)
            _isVerifyingBrowserMedia.value = false
        }
    }

    private fun resetDetectedForUrl(url: String) {
        val currentVid = MediaSniffer.extractYouTubeVideoId(_browserState.value.currentUrl)
        val nextVid = MediaSniffer.extractYouTubeVideoId(url)
        if (currentVid != null && currentVid == nextVid) {
            return
        }
        _detectedMedia.value = emptyList()
        candidateProbeStatus.clear()
        lastResolvedPageUrl = ""
    }

    fun refreshBrowserDetectedStreams() {
        val currentUrl = _browserState.value.currentUrl
        if (currentUrl.startsWith("http://") || currentUrl.startsWith("https://")) {
            val activeUrls = _detectedMedia.value.map { it.url }.toSet()
            candidateProbeStatus.keys.removeAll { it !in activeUrls }
            lastResolvedPageUrl = ""
            resolveBrowserPageStreamsIfNeeded(currentUrl, force = true)
        }
    }

    private fun resolveBrowserPageStreamsIfNeeded(url: String, force: Boolean = false) {
        val cleanUrl = url.substringBefore('#')
        val isYouTubeWatch = MediaSniffer.extractYouTubeVideoId(cleanUrl) != null
        if (!force && !isYouTubeWatch) return
        if (!force && cleanUrl == lastResolvedPageUrl) return
        lastResolvedPageUrl = cleanUrl

        viewModelScope.launch {
            beginBrowserProbe()
            try {
                when (val res = MediaSniffer.resolveUrlForDownload(container.okHttpClient, cleanUrl)) {
                    is UrlResolutionResult.DirectMedia -> {
                        if (isSamePageOrVideo(_browserState.value.currentUrl, cleanUrl)) {
                            addDetectedMedia(res.media)
                        }
                    }
                    is UrlResolutionResult.ExtractedFromPage -> {
                        if (isSamePageOrVideo(_browserState.value.currentUrl, cleanUrl)) {
                            res.items.forEach { addDetectedMedia(it) }
                        }
                    }
                    is UrlResolutionResult.Error -> Unit
                }
            } finally {
                endBrowserProbe()
            }
        }
    }

    fun onLoadProgress(progress: Int) {
        _browserState.update {
            it.copy(loadProgress = progress, isLoading = progress < 100)
        }
    }

    fun onAdBlocked() {
        _browserState.update { it.copy(sessionBlockedAds = it.sessionBlockedAds + 1) }
        viewModelScope.launch {
            prefsRepo.incrementBlockedAds(1L)
        }
    }

    private fun activePageUrl(): String {
        val fromState = _browserState.value.currentUrl
        if (fromState.isNotBlank()) return fromState
        val activeId = _activeTabId.value
        return _tabs.value.firstOrNull { it.id == activeId }?.url.orEmpty()
    }

    fun onResourceUrlSeen(url: String) {
        val pageUrl = activePageUrl()
        val pageTitle = _browserState.value.pageTitle
        val sanitized = MediaSniffer.tryBuildPlayableCandidateUrl(url)
        if (MediaSniffer.isUnplayableChunkOrControlUrl(url) && sanitized == null) return
        val candidateUrl = sanitized ?: url
        val detected = MediaSniffer.detectFromUrl(candidateUrl, pageUrl, pageTitle) ?: return
        verifyAndAddBrowserCandidate(detected)
    }

    fun onBridgeMediaFound(url: String, tag: String, quality: String) {
        onDomMediaFound(listOf(Triple(url, tag, quality)))
    }

    fun onBridgePlayerJsonFound(jsonStr: String, pageUrl: String) {
        val activePage = activePageUrl().ifBlank { pageUrl }
        val pageTitle = _browserState.value.pageTitle
        viewModelScope.launch(Dispatchers.IO) {
            val streams = MediaSniffer.parsePlayerJsonStreams(jsonStr, activePage, pageTitle)
            streams.forEach { candidate ->
                verifyAndAddBrowserCandidate(candidate)
            }
        }
    }

    fun onDomMediaFound(entries: List<Triple<String, String, String>>) {
        val pageUrl = activePageUrl()
        val pageTitle = _browserState.value.pageTitle
        entries.forEach { (rawUrl, tag, quality) ->
            if (AdBlockEngine.isAdUrl(rawUrl)) return@forEach
            val sanitizedVideoPlayback = MediaSniffer.tryBuildPlayableCandidateUrl(rawUrl)
            if (MediaSniffer.isUnplayableChunkOrControlUrl(rawUrl) && sanitizedVideoPlayback == null) {
                return@forEach
            }
            val url = sanitizedVideoPlayback ?: rawUrl
            val fromSniffer = MediaSniffer.detectFromUrl(url, pageUrl, pageTitle, quality)
            if (fromSniffer != null) {
                verifyAndAddBrowserCandidate(fromSniffer)
            } else if ((url.startsWith("http://") || url.startsWith("https://")) &&
                (tag.equals("VIDEO", ignoreCase = true) || tag.equals("AUDIO", ignoreCase = true))
            ) {
                val type = if (tag.equals("AUDIO", ignoreCase = true)) MediaType.AUDIO else MediaType.VIDEO
                val ext = if (type == MediaType.AUDIO) "mp3" else "mp4"
                verifyAndAddBrowserCandidate(
                    DetectedMedia(
                        url = MediaSniffer.normalizeStreamUrl(url),
                        title = pageTitle.replace(" - YouTube", "").trim()
                            .ifBlank { if (type == MediaType.AUDIO) "Detected Audio" else "Detected Video" },
                        mimeType = if (type == MediaType.AUDIO) "audio/mpeg" else "video/mp4",
                        mediaType = type,
                        extension = ext,
                        pageUrl = pageUrl,
                        qualityLabel = quality
                    )
                )
            }
        }
    }

    private fun verifyAndAddBrowserCandidate(candidate: DetectedMedia) {
        if (candidateProbeStatus.putIfAbsent(candidate.url, true) != null) return
        val capturedPage = _browserState.value.currentUrl.substringBefore('#')
        viewModelScope.launch(Dispatchers.IO) {
            beginBrowserProbe()
            try {
                val verified = MediaSniffer.verifyStreamCandidate(container.okHttpClient, candidate)
                if (verified != null && isSamePageOrVideo(_browserState.value.currentUrl, capturedPage)) {
                    addDetectedMedia(verified)
                }
            } finally {
                endBrowserProbe()
            }
        }
    }

    private fun addDetectedMedia(item: DetectedMedia) {
        _detectedMedia.update { current ->
            val existingIdx = current.indexOfFirst { it.url == item.url }
            val updatedList = if (existingIdx >= 0) {
                val existing = current[existingIdx]
                val upgraded = existing.copy(
                    qualityLabel = existing.qualityLabel.ifBlank { item.qualityLabel },
                    contentLengthBytes = if (item.contentLengthBytes > 0L) item.contentLengthBytes else existing.contentLengthBytes,
                    mimeType = item.mimeType.ifBlank { existing.mimeType },
                    muxAudioUrl = existing.muxAudioUrl.ifBlank { item.muxAudioUrl },
                    pageUrl = existing.pageUrl.ifBlank { item.pageUrl },
                    title = if (existing.title in listOf("Detected Video", "Detected Audio", "Video Clip", "Audio Track") && item.title.isNotBlank()) {
                        item.title
                    } else {
                        existing.title
                    }
                )
                if (upgraded == existing) current
                else current.toMutableList().apply { set(existingIdx, upgraded) }
            } else {
                listOf(item) + current
            }
            updatedList.sortedWith(
                compareBy<DetectedMedia> { if (it.mediaType == MediaType.VIDEO) 0 else 1 }
                    .thenBy { if (MediaSniffer.shouldSendReferer(it.url)) 1 else 0 }
                    .thenByDescending {
                        if (it.mediaType == MediaType.VIDEO) {
                            Regex("(\\d{3,4})p").find(it.qualityLabel)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        } else {
                            0
                        }
                    }
                    .thenBy {
                        when (it.extension.lowercase()) {
                            "mp4", "m4a", "mp3", "aac" -> 0
                            "mkv", "mov", "flac", "wav" -> 1
                            "m3u8", "mpd" -> 2
                            "webm", "ogg" -> 3
                            else -> 4
                        }
                    }
            ).take(25)
        }
    }

    fun clearResolvedPageMedia() {
        _resolvedPageMedia.value = emptyList()
        _probeError.value = null
    }

    fun downloadDirectUrl(
        rawUrl: String,
        customTitle: String? = null,
        preferredType: MediaType? = null,
        onStarted: () -> Unit = {}
    ) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            val msg = "Please enter a valid http:// or https:// media link"
            _probeError.value = msg
            _events.tryEmit(msg)
            return
        }
        viewModelScope.launch {
            _isProbingUrl.value = true
            _probeError.value = null
            _resolvedPageMedia.value = emptyList()

            var resolution = MediaSniffer.resolveUrlForDownload(container.okHttpClient, url, preferredType)
            if (resolution is UrlResolutionResult.Error) {
                val webViewItems = WebViewStreamExtractor.extract(
                    context = container.appContext,
                    okHttpClient = container.okHttpClient,
                    rawUrl = url
                )
                if (webViewItems.isNotEmpty()) {
                    resolution = UrlResolutionResult.ExtractedFromPage(
                        pageTitle = webViewItems.first().title,
                        items = webViewItems
                    )
                }
            }
            _isProbingUrl.value = false

            when (resolution) {
                is UrlResolutionResult.DirectMedia -> {
                    val result = downloadRepo.enqueueDownload(resolution.media, customTitle)
                    result.onSuccess {
                        _events.tryEmit("Started downloading ${customTitle?.takeIf { it.isNotBlank() } ?: resolution.media.title}")
                        refreshStorageUsed()
                        onStarted()
                    }.onFailure { err ->
                        val msg = err.message ?: "Unable to start download"
                        _probeError.value = msg
                        _events.tryEmit(msg)
                    }
                }
                is UrlResolutionResult.ExtractedFromPage -> {
                    val withFallback = MediaSniffer.withAudioExtractionFallback(resolution.items)
                    val prioritized = if (preferredType != null) {
                        withFallback.sortedBy { if (it.mediaType == preferredType) 0 else 1 }
                    } else {
                        withFallback
                    }
                    _resolvedPageMedia.value = prioritized
                    _events.tryEmit("Found ${prioritized.size} media format options — choose a format to download")
                }
                is UrlResolutionResult.Error -> {
                    _probeError.value = resolution.message
                    _events.tryEmit(resolution.message)
                }
            }
        }
    }

    fun downloadDetected(media: DetectedMedia, customTitle: String? = null) {
        viewModelScope.launch {
            val result = downloadRepo.enqueueDownload(media, customTitle)
            result.onSuccess {
                _events.tryEmit("Downloading ${customTitle?.takeIf { it.isNotBlank() } ?: media.title}")
                refreshStorageUsed()
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Unable to start download")
            }
        }
    }

    fun downloadAllDetected(items: List<DetectedMedia>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            var started = 0
            items.forEach { media ->
                val result = downloadRepo.enqueueDownload(media)
                if (result.isSuccess) started++
            }
            if (started > 0) {
                _events.tryEmit("Queued $started media downloads")
                refreshStorageUsed()
            } else {
                _events.tryEmit("Unable to queue downloads")
            }
        }
    }

    fun pauseDownload(id: Long) = downloadRepo.pauseDownload(id)
    fun resumeDownload(id: Long) = downloadRepo.resumeDownload(id)

    fun pauseAllDownloads() {
        queueDownloads.value
            .filter { it.parsedStatus == DownloadStatus.DOWNLOADING || it.parsedStatus == DownloadStatus.QUEUED }
            .forEach { downloadRepo.pauseDownload(it.id) }
    }

    fun resumeAllDownloads() {
        queueDownloads.value
            .filter { it.parsedStatus == DownloadStatus.PAUSED || it.parsedStatus == DownloadStatus.FAILED }
            .forEach { downloadRepo.resumeDownload(it.id) }
    }

    fun cancelDownload(id: Long) {
        downloadRepo.cancelDownload(id)
        refreshStorageUsed()
    }

    fun deleteDownload(item: DownloadItemEntity) {
        viewModelScope.launch {
            downloadRepo.deleteDownload(item)
            refreshStorageUsed()
            _events.tryEmit("Deleted ${item.title}")
        }
    }

    fun renameDownload(id: Long, newTitle: String) {
        viewModelScope.launch {
            downloadRepo.renameDownload(id, newTitle)
            _events.tryEmit("Renamed successfully")
        }
    }

    fun importMediaUri(uri: Uri, typeHint: MediaType? = null) {
        viewModelScope.launch {
            val res = downloadRepo.importFromUri(uri, typeHint)
            res.onSuccess {
                refreshStorageUsed()
                _events.tryEmit("Imported media to your library")
            }.onFailure {
                _events.tryEmit("Failed to import selected file")
            }
        }
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun setLibrarySort(sort: LibrarySort) {
        _librarySort.value = sort
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleGridLayout() {
        _isGridLayout.update { !it }
    }

    fun addBookmark(title: String, url: String) {
        val resolved = formatAddressInput(url)
        if (resolved.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDao.insert(
                BookmarkEntity(
                    title = title.ifBlank { Uri.parse(resolved).host ?: "Bookmark" },
                    url = resolved
                )
            )
            _events.tryEmit("Bookmark saved")
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDao.deleteById(id)
        }
    }

    fun setVaultStatus(item: DownloadItemEntity, vaulted: Boolean) {
        viewModelScope.launch {
            downloadRepo.setVaultStatus(item, vaulted)
            _events.tryEmit(
                if (vaulted) "Moved \"${item.title}\" to Private Vault"
                else "Restored \"${item.title}\" from Private Vault"
            )
        }
    }

    fun extractAudioFromVideo(item: DownloadItemEntity) {
        viewModelScope.launch {
            val res = downloadRepo.extractAudioFromLocalVideo(item)
            res.onSuccess {
                refreshStorageUsed()
                _events.tryEmit("Extracted M4A audio track to Library")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Unable to extract audio from this video")
            }
        }
    }

    fun setVaultPin(rawPin: String) {
        viewModelScope.launch {
            prefsRepo.setVaultPin(rawPin)
            _isVaultUnlocked.value = rawPin.isNotBlank()
            _events.tryEmit(if (rawPin.isBlank()) "Private Vault PIN cleared" else "Private Vault PIN saved")
        }
    }

    fun unlockVault(rawPin: String): Boolean {
        val ok = prefsRepo.verifyVaultPin(rawPin, preferences.value.vaultPinHash)
        if (ok) {
            _isVaultUnlocked.value = true
        }
        return ok
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
        if (_libraryFilter.value == LibraryFilter.VAULT) {
            _libraryFilter.value = LibraryFilter.ALL
        }
    }

    fun setAppLanguage(code: String) {
        viewModelScope.launch { prefsRepo.setAppLanguage(code) }
    }

    fun playAudioInBackground(item: DownloadItemEntity) {
        audioController.playAudio(item, downloadRepo.getPlayableUri(item))
    }

    fun toggleVideoShuffle() {
        _videoShuffleEnabled.update { !it }
    }

    fun pushPlaybackHistory(itemId: Long) {
        _playbackHistory.update { current ->
            if (current.lastOrNull() == itemId) current else (current + itemId).takeLast(30)
        }
    }

    fun toggleFastMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setFastMode(enabled) }
    }

    fun toggleAdBlock(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAdBlock(enabled) }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDarkTheme(enabled) }
    }

    fun toggleWifiOnly(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setWifiOnly(enabled) }
    }

    fun toggleSaveToGallery(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSaveToGallery(enabled) }
    }

    fun resetBlockedAdsCount() {
        viewModelScope.launch { prefsRepo.resetBlockedAdsCount() }
    }

    fun refreshStorageUsed() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { downloadRepo.calculateStorageUsedBytes() }
            _storageUsedBytes.value = bytes
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) { downloadRepo.clearThumbnailAndTempCache() }
            refreshStorageUsed()
            _events.tryEmit("Cleared ${com.example.util.FormatUtils.formatBytes(cleared)} cache")
        }
    }

    fun observeItem(id: Long) = downloadRepo.observeItem(id)
    fun getPlayableUri(item: DownloadItemEntity): Uri = downloadRepo.getPlayableUri(item)
    fun createShareIntent(item: DownloadItemEntity) = downloadRepo.createShareIntent(item)
    fun createOpenWithIntent(item: DownloadItemEntity) = downloadRepo.createOpenWithIntent(item)

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MediaVaultViewModel(container) as T
                }
            }
    }
}
