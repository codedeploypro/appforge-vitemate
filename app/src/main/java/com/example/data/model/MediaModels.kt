package com.example.data.model

enum class MediaType {
    VIDEO,
    AUDIO
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

data class DetectedMedia(
    val url: String,
    val title: String,
    val mimeType: String,
    val mediaType: MediaType,
    val extension: String,
    val contentLengthBytes: Long = -1L,
    val pageUrl: String = "",
    val qualityLabel: String = "",
    val extractAudioFromVideo: Boolean = false,
    val muxAudioUrl: String = ""
)

data class UserPreferences(
    val fastModeEnabled: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    val wifiOnlyEnabled: Boolean = false,
    val saveToGalleryEnabled: Boolean = true,
    val blockedAdsCount: Long = 0L,
    val appLanguage: String = "en",
    val vaultPinHash: String = ""
)

data class BrowserTabState(
    val id: Long,
    val title: String = "New Tab",
    val url: String = "",
    val isHomeVisible: Boolean = true,
    val isIncognito: Boolean = false
)

enum class LibraryFilter {
    ALL,
    VIDEO,
    AUDIO,
    VAULT
}

enum class LibrarySort {
    NEWEST,
    NAME,
    SIZE
}
