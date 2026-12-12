package com.example.data.network

import com.example.data.model.DetectedMedia
import com.example.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

sealed interface UrlResolutionResult {
    data class DirectMedia(val media: DetectedMedia) : UrlResolutionResult
    data class ExtractedFromPage(val pageTitle: String, val items: List<DetectedMedia>) : UrlResolutionResult
    data class Error(val message: String) : UrlResolutionResult
}

object MediaSniffer {

    private const val DESKTOP_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    private const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "flv", "3gp", "3g2", "m4v",
        "ts", "m2ts", "mts", "wmv", "mpeg", "mpg", "ogv", "f4v", "vob", "divx", "asf", "rm", "rmvb"
    )

    val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "ogg", "oga", "wav", "flac", "opus", "wma",
        "weba", "amr", "aiff", "aif", "alac", "m4b", "m4r", "ac3", "spx", "caf", "mp2"
    )

    val STREAM_EXTENSIONS = setOf("m3u8", "mpd")

    private const val MIN_VALID_MEDIA_BYTES = 4_096L

    private val VIDEO_ONLY_YOUTUBE_ITAGS = setOf(
        "133", "134", "135", "136", "137", "160",
        "242", "243", "244", "247", "248", "271", "278",
        "298", "299", "302", "303", "308", "313", "315",
        "330", "331", "332", "333", "334", "335", "336", "337",
        "394", "395", "396", "397", "398", "399", "400", "401"
    )

    fun extractYouTubeVideoId(url: String): String? {
        val pattern = Regex(
            "(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})",
            RegexOption.IGNORE_CASE
        )
        return pattern.find(url)?.groupValues?.getOrNull(1)
    }

    fun hasUmpOrControlParams(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains("ump=1") || lower.contains("sabr=1")) return true
        if (lower.contains("source=yt_otf") || lower.contains("otf=1")) return true
        if (lower.contains("storyboard") || lower.contains("ptracking") || lower.contains("/api/stats/")) return true
        return false
    }

    fun isUnplayableChunkOrControlUrl(url: String): Boolean {
        if (hasUmpOrControlParams(url)) return true
        val lower = url.lowercase()
        if (lower.contains("videoplayback")) {
            val itag = Regex("[?&]itag=(\\d+)").find(lower)?.groupValues?.getOrNull(1)
            if (itag != null && itag in VIDEO_ONLY_YOUTUBE_ITAGS) {
                return true
            }
        }
        return false
    }

    /**
     * Converts a WebView videoplayback request into a normalized progressive candidate ONLY when
     * it represents a muxed or audio-only itag (never silent video-only DASH). Any stripped
     * candidate MUST still pass [verifyStreamCandidate] before being shown or downloaded.
     */
    fun tryBuildPlayableCandidateUrl(rawUrl: String): String? {
        if (!rawUrl.contains("videoplayback", ignoreCase = true)) return null
        val lower = rawUrl.lowercase()
        if (lower.contains("source=yt_otf") || lower.contains("otf=1") ||
            lower.contains("storyboard") || lower.contains("ptracking")
        ) {
            return null
        }
        val itag = Regex("[?&]itag=(\\d+)").find(lower)?.groupValues?.getOrNull(1)
        if (itag != null && itag in VIDEO_ONLY_YOUTUBE_ITAGS) return null

        val progressiveMuxedItags = setOf("18", "22", "37", "43", "59", "78")
        val clientParam = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
            .find(lower)?.groupValues?.getOrNull(1)?.uppercase()
        if (clientParam in setOf("WEB", "MWEB", "WEB_EMBEDDED_PLAYER", "WEB_CREATOR", "WEB_MUSIC") &&
            hasUmpOrControlParams(rawUrl) &&
            itag !in progressiveMuxedItags
        ) {
            return null
        }

        val mime = Regex("[?&]mime=([^&]+)").find(lower)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            .orEmpty()
        val isAllowedAudioOrMuxed = mime.startsWith("audio/") ||
            itag in progressiveMuxedItags ||
            itag in setOf("139", "140", "141", "249", "250", "251")
        if (!isAllowedAudioOrMuxed) return null

        return normalizeStreamUrl(
            rawUrl
                .replace(Regex("([?&])(ump|sabr)=[^&]*"), "$1")
                .replace("?&", "?")
                .replace("&&", "&")
                .trimEnd('&', '?')
        )
    }

    fun userAgentForUrl(url: String): String {
        val clientParam = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
            .find(url)?.groupValues?.getOrNull(1)?.uppercase()
        return when (clientParam) {
            "IOS" -> "com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            "ANDROID" -> "com.google.android.youtube/20.11.41 (Linux; U; Android 14) gzip"
            "TVHTML5" -> "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
            else -> DESKTOP_MOBILE_UA
        }
    }

    fun shouldSendReferer(url: String): Boolean {
        val clientParam = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
            .find(url)?.groupValues?.getOrNull(1)?.uppercase()
        return clientParam !in setOf("IOS", "ANDROID", "ANDROID_VR")
    }

    fun effectiveRefererForUrl(url: String, pageUrl: String = ""): String {
        if (pageUrl.startsWith("http://", ignoreCase = true) || pageUrl.startsWith("https://", ignoreCase = true)) {
            return pageUrl
        }
        val lower = url.lowercase()
        return when {
            lower.contains("tiktok") || lower.contains("muscdn") || lower.contains("ibytedtos") -> "https://www.tiktok.com/"
            lower.contains("likee") || lower.contains("like.video") || lower.contains("likevideo") || lower.contains("likeecdnp") -> "https://likee.video/"
            lower.contains("fbcdn") || lower.contains("facebook") -> "https://m.facebook.com/"
            lower.contains("cdninstagram") || lower.contains("instagram") -> "https://www.instagram.com/"
            lower.contains("snackvideo") || lower.contains("kwai") -> "https://www.snackvideo.com/"
            lower.contains("dailymotion") || lower.contains("dmcdn") -> "https://www.dailymotion.com/"
            else -> ""
        }
    }

    fun cookiesForUrl(url: String, pageUrl: String = ""): String? {
        if (!shouldSendReferer(url)) {
            return null
        }
        return runCatching {
            val cm = android.webkit.CookieManager.getInstance() ?: return@runCatching null
            val targetCookie = cm.getCookie(url).orEmpty()
            val pageCookie = if (pageUrl.isNotBlank()) cm.getCookie(pageUrl).orEmpty() else ""
            val ytCookie = if (url.contains("youtube.com", ignoreCase = true) ||
                url.contains("googlevideo.com", ignoreCase = true)
            ) {
                cm.getCookie("https://www.youtube.com").orEmpty()
            } else {
                ""
            }
            listOf(targetCookie, pageCookie, ytCookie)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString("; ")
                .ifBlank { null }
        }.getOrNull()
    }

    private val EXTENSION_URL_FALLBACK_REGEX = Regex(
        "\\.(mp4|mkv|webm|mov|avi|flv|3gp|3g2|m4v|ts|m2ts|mts|wmv|mpeg|mpg|ogv|f4v|vob|divx|asf|rm|rmvb|mp3|m4a|aac|ogg|oga|wav|flac|opus|wma|weba|amr|aiff|aif|alac|m4b|m4r|ac3|spx|caf|mp2|m3u8|mpd)(?:[?#&]|$)",
        RegexOption.IGNORE_CASE
    )

    fun detectFromUrl(
        url: String,
        pageUrl: String = "",
        pageTitle: String = "",
        qualityLabel: String = ""
    ): DetectedMedia? {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        if (AdBlockEngine.isAdUrl(url)) return null
        if (isUnplayableChunkOrControlUrl(url)) return null

        val normalizedUrl = normalizeStreamUrl(url)
        val uri = runCatching { URI(normalizedUrl) }.getOrNull()
        val path = (uri?.path ?: normalizedUrl.substringBefore('?')).lowercase()
        val pathExt = path.substringAfterLast('.', "").substringBefore('?').substringBefore('&')
        val matchedFallbackExt = EXTENSION_URL_FALLBACK_REGEX.find(normalizedUrl)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
        val ext = when {
            pathExt in VIDEO_EXTENSIONS || pathExt in AUDIO_EXTENSIONS || pathExt in STREAM_EXTENSIONS -> pathExt
            matchedFallbackExt.isNotBlank() -> matchedFallbackExt
            else -> pathExt
        }

        val rawQuery = uri?.rawQuery.orEmpty()
        val queryMime = Regex("(?:mime|mime_type|type|format)=([^&]+)", RegexOption.IGNORE_CASE)
            .find(rawQuery)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            ?.replace('_', '/')
            ?.lowercase()
            .orEmpty()

        val mediaInfo: Pair<MediaType, String>? = when {
            ext in VIDEO_EXTENSIONS -> MediaType.VIDEO to mimeForExtension(ext, MediaType.VIDEO)
            ext in AUDIO_EXTENSIONS -> MediaType.AUDIO to mimeForExtension(ext, MediaType.AUDIO)
            ext in STREAM_EXTENSIONS -> MediaType.VIDEO to if (ext == "m3u8") "application/x-mpegURL" else "application/dash+xml"
            queryMime.startsWith("video/") -> MediaType.VIDEO to queryMime.substringBefore(';')
            queryMime.startsWith("audio/") -> MediaType.AUDIO to queryMime.substringBefore(';')
            normalizedUrl.contains(".mp4", ignoreCase = true) -> MediaType.VIDEO to "video/mp4"
            normalizedUrl.contains(".webm", ignoreCase = true) -> MediaType.VIDEO to "video/webm"
            normalizedUrl.contains(".mkv", ignoreCase = true) -> MediaType.VIDEO to "video/x-matroska"
            normalizedUrl.contains(".m3u8", ignoreCase = true) -> MediaType.VIDEO to "application/x-mpegURL"
            normalizedUrl.contains(".mpd", ignoreCase = true) -> MediaType.VIDEO to "application/dash+xml"
            normalizedUrl.contains(".mp3", ignoreCase = true) -> MediaType.AUDIO to "audio/mpeg"
            normalizedUrl.contains(".m4a", ignoreCase = true) -> MediaType.AUDIO to "audio/mp4"
            normalizedUrl.contains(".wav", ignoreCase = true) -> MediaType.AUDIO to "audio/wav"
            normalizedUrl.contains(".ogg", ignoreCase = true) -> MediaType.AUDIO to "audio/ogg"
            normalizedUrl.contains(".aac", ignoreCase = true) -> MediaType.AUDIO to "audio/aac"
            normalizedUrl.contains(".flac", ignoreCase = true) -> MediaType.AUDIO to "audio/flac"
            normalizedUrl.contains(".opus", ignoreCase = true) -> MediaType.AUDIO to "audio/opus"
            (normalizedUrl.contains("tiktokcdn", ignoreCase = true) || normalizedUrl.contains("tiktok.com/video", ignoreCase = true)) &&
                normalizedUrl.contains("/video/", ignoreCase = true) -> MediaType.VIDEO to "video/mp4"
            normalizedUrl.contains("likeecdnp", ignoreCase = true) || normalizedUrl.contains("video.like.video", ignoreCase = true) ->
                MediaType.VIDEO to "video/mp4"
            else -> null
        }

        val (type, mime) = mediaInfo ?: return null
        val resolvedExt = when {
            ext in VIDEO_EXTENSIONS || ext in AUDIO_EXTENSIONS || ext in STREAM_EXTENSIONS -> ext
            else -> resolveExtension(null, mime, null, type)
        }

        val lastSegment = path.trimEnd('/').substringAfterLast('/', "")
        val cleanPageTitle = pageTitle
            .replace(" - YouTube", "")
            .trim()
            .takeIf { it.isNotBlank() }

        val rawName = lastSegment
            .let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            .substringBefore('?')
            .takeIf {
                it.isNotBlank() && it.length > 2 &&
                    !it.equals("videoplayback", ignoreCase = true) &&
                    !it.equals("media", ignoreCase = true) &&
                    !it.equals("stream", ignoreCase = true)
            }
            ?: cleanPageTitle
            ?: if (type == MediaType.AUDIO) "Audio Track" else "Video Clip"

        val derivedQuality = qualityLabel.ifBlank {
            val itag = Regex("[?&]itag=(\\d+)").find(normalizedUrl)?.groupValues?.getOrNull(1)
            when (itag) {
                "18" -> "360p MP4 (Video+Audio)"
                "22" -> "720p HD (Video+Audio)"
                "37" -> "1080p HD (Video+Audio)"
                "43" -> "360p WebM (Video+Audio)"
                "59", "78" -> "480p MP4 (Video+Audio)"
                "140", "141" -> "M4A Audio"
                "251", "250", "249" -> "Audio"
                else -> ""
            }
        }

        val clen = Regex("[?&]clen=(\\d+)").find(normalizedUrl)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L

        return DetectedMedia(
            url = normalizedUrl,
            title = rawName.substringBeforeLast('.').ifBlank { rawName },
            mimeType = mime,
            mediaType = type,
            extension = resolvedExt,
            pageUrl = pageUrl,
            contentLengthBytes = clen,
            qualityLabel = derivedQuality
        )
    }

    fun normalizeStreamUrl(url: String): String {
        if (!url.contains("videoplayback", ignoreCase = true)) return url
        // Strip partial chunk range params so full progressive stream is requested when available
        return url
            .replace(Regex("([?&])(range|rn|rbuf|bytestart|byteend)=[^&]*"), "$1")
            .replace("?&", "?")
            .replace("&&", "&")
            .trimEnd('&', '?')
    }

    private fun mimeForExtension(ext: String, type: MediaType): String {
        return when (ext.lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "flv", "f4v" -> "video/x-flv"
            "3gp" -> "video/3gpp"
            "3g2" -> "video/3gpp2"
            "ts", "m2ts", "mts" -> "video/mp2t"
            "wmv", "asf" -> "video/x-ms-wmv"
            "mpeg", "mpg", "vob" -> "video/mpeg"
            "ogv" -> "video/ogg"
            "m3u8" -> "application/x-mpegURL"
            "mpd" -> "application/dash+xml"
            "mp3", "mp2" -> "audio/mpeg"
            "m4a", "m4b", "m4r", "alac" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg", "oga", "spx" -> "audio/ogg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "opus" -> "audio/opus"
            "wma" -> "audio/x-ms-wma"
            "weba" -> "audio/webm"
            "amr" -> "audio/amr"
            "aiff", "aif" -> "audio/aiff"
            "ac3" -> "audio/ac3"
            "caf" -> "audio/x-caf"
            else -> if (type == MediaType.AUDIO) "audio/$ext" else "video/$ext"
        }
    }

    suspend fun resolveUrlForDownload(
        client: OkHttpClient,
        rawUrl: String,
        preferredType: MediaType? = null
    ): UrlResolutionResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return@withContext UrlResolutionResult.Error("Please enter a valid http:// or https:// URL")
        }
        if (isUnplayableChunkOrControlUrl(url)) {
            return@withContext UrlResolutionResult.Error("This stream uses encrypted UMP/chunked playback and cannot be downloaded directly.")
        }

        // Fast-path for YouTube watch/shorts/youtu.be URLs via multi-client InnerTube + watch page fallback
        extractYouTubeVideoId(url)?.let { videoId ->
            val ytStreams = resolveYouTubeStreams(client, videoId, url)
            val verifiedYt = verifyAndFilterCandidates(client, ytStreams)
            if (verifiedYt.isNotEmpty()) {
                val ordered = if (preferredType == MediaType.AUDIO) {
                    verifiedYt.sortedWith(
                        compareBy<DetectedMedia> { if (it.mediaType == MediaType.AUDIO) 0 else 1 }
                            .thenBy {
                                when (it.extension.lowercase()) {
                                    "m4a", "mp3", "aac" -> 0
                                    "m3u8" -> 1
                                    "weba", "opus" -> 2
                                    else -> 3
                                }
                            }
                    )
                } else {
                    verifiedYt
                }
                return@withContext UrlResolutionResult.ExtractedFromPage(
                    pageTitle = ordered.first().title,
                    items = ordered
                )
            }
        }

        val hostRef = runCatching {
            val u = URI(url)
            "${u.scheme}://${u.host}/"
        }.getOrDefault("")
        val effectiveRef = effectiveRefererForUrl(url, "").ifBlank { hostRef }
        val cookies = cookiesForUrl(url, effectiveRef)

        val requestVariants = listOf(
            Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", userAgentForUrl(url))
                .header("Accept", "*/*")
                .apply {
                    if (shouldSendReferer(url) && effectiveRef.isNotBlank()) header("Referer", effectiveRef)
                    if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                }
                .build(),
            Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", DESKTOP_CHROME_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .apply {
                    if (effectiveRef.isNotBlank()) header("Referer", effectiveRef)
                }
                .build(),
            Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", DESKTOP_MOBILE_UA)
                .header("Accept", "*/*")
                .build()
        )

        var lastHttpResult: UrlResolutionResult? = null
        for (req in requestVariants) {
            val result = runCatching {
                client.newCall(req).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        return@use UrlResolutionResult.Error("Server returned HTTP ${response.code}: ${response.message}")
                    }

                    val finalUrl = response.request.url.toString()
                    val contentType = response.header("Content-Type")?.lowercase()?.substringBefore(';')?.trim().orEmpty()
                    val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    val disposition = response.header("Content-Disposition").orEmpty()
                    val dispositionName = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?")
                        .find(disposition)?.groupValues?.getOrNull(1)
                        ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }

                    val fastGuess = detectFromUrl(finalUrl)
                    val isGenericBinaryMime = contentType == "application/octet-stream" ||
                        contentType == "application/force-download" ||
                        contentType == "binary/octet-stream" ||
                        contentType == "application/x-download"

                    val isDirectMedia = contentType.startsWith("video/") ||
                        contentType.startsWith("audio/") ||
                        contentType.contains("mpegurl") ||
                        contentType.contains("dash+xml") ||
                        (isGenericBinaryMime && (fastGuess != null || dispositionName != null || preferredType != null))

                    if (isDirectMedia) {
                        val isPlaylist = contentType.contains("mpegurl") || contentType.contains("dash+xml") ||
                            fastGuess?.extension in STREAM_EXTENSIONS
                        if (!isPlaylist && contentLength in 0L until MIN_VALID_MEDIA_BYTES) {
                            return@use UrlResolutionResult.Error(
                                "Stream returned an invalid/tiny payload (${contentLength} B). No playable audio or video found."
                            )
                        }
                        val mediaType = when {
                            contentType.startsWith("audio/") -> MediaType.AUDIO
                            contentType.startsWith("video/") -> MediaType.VIDEO
                            fastGuess != null -> fastGuess.mediaType
                            preferredType != null -> preferredType
                            else -> MediaType.VIDEO
                        }
                        val ext = resolveExtension(dispositionName, contentType, fastGuess?.extension, mediaType)
                        val title = dispositionName?.substringBeforeLast('.')
                            ?: fastGuess?.title
                            ?: runCatching { URI(finalUrl).path?.trimEnd('/')?.substringAfterLast('/') }.getOrNull()
                                ?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                            ?: if (mediaType == MediaType.AUDIO) "Audio_${System.currentTimeMillis() % 10000}" else "Video_${System.currentTimeMillis() % 10000}"

                        val resolvedMime = when {
                            contentType.isNotBlank() && !isGenericBinaryMime -> contentType
                            else -> mimeForExtension(ext, mediaType)
                        }
                        val direct = DetectedMedia(
                            url = finalUrl,
                            title = title,
                            mimeType = resolvedMime,
                            mediaType = mediaType,
                            extension = ext,
                            contentLengthBytes = contentLength
                        )
                        if (preferredType == MediaType.AUDIO && mediaType == MediaType.VIDEO && ext !in STREAM_EXTENSIONS) {
                            return@use UrlResolutionResult.ExtractedFromPage(
                                pageTitle = title,
                                items = withAudioExtractionFallback(listOf(direct))
                            )
                        }
                        return@use UrlResolutionResult.DirectMedia(direct)
                    }

                    // Case 2: Webpage (text/html) -> Extract real embedded video/audio streams!
                    val body = response.body
                    if (contentType.contains("html") || contentType.contains("xml") || contentType.isBlank()) {
                        val html = body?.source()?.let { source ->
                            source.request(1536 * 1024L)
                            source.buffer.clone().readUtf8()
                        }.orEmpty()

                        if (contentType.contains("xml") && html.contains("<MPD", ignoreCase = true)) {
                            val title = fastGuess?.title ?: "DASH Stream"
                            return@use UrlResolutionResult.DirectMedia(
                                DetectedMedia(
                                    url = finalUrl,
                                    title = title,
                                    mimeType = "application/dash+xml",
                                    mediaType = MediaType.VIDEO,
                                    extension = "mpd",
                                    contentLengthBytes = contentLength
                                )
                            )
                        }

                        val pageTitle = extractHtmlTitle(html)
                        val extracted = extractMediaFromHtml(
                            html = html,
                            baseUrl = finalUrl,
                            pageTitle = pageTitle
                        )

                        val verified = verifyAndFilterCandidates(client, extracted.take(16))
                        if (verified.isEmpty()) {
                            return@use UrlResolutionResult.Error(
                                "No playable, unencrypted audio/video stream found on this link. Try opening it in the Home browser and playing the video."
                            )
                        }
                        return@use UrlResolutionResult.ExtractedFromPage(
                            pageTitle = pageTitle,
                            items = verified
                        )
                    }

                    UrlResolutionResult.Error("Unsupported content type ($contentType)")
                }
            }.getOrElse { err ->
                UrlResolutionResult.Error(err.localizedMessage ?: "Failed to inspect URL")
            }

            if (result !is UrlResolutionResult.Error) {
                return@withContext result
            }
            lastHttpResult = result
            val isForbiddenOrBlocked = result.message.contains("403") ||
                result.message.contains("401") ||
                result.message.contains("405") ||
                result.message.contains("406")
            if (!isForbiddenOrBlocked) {
                break
            }
        }

        lastHttpResult ?: UrlResolutionResult.Error("Failed to inspect URL")
    }

    private fun resolveYouTubeStreams(
        client: OkHttpClient,
        videoId: String,
        pageUrl: String
    ): List<DetectedMedia> {
        val oEmbedTitle = fetchYouTubeOEmbedTitle(client, videoId)
        val (visitorData, apiKey) = fetchYouTubeVisitorAndKey(client, videoId)
        val ytCookies = cookiesForUrl("https://www.youtube.com/watch?v=$videoId", "https://m.youtube.com")

        data class InnerTubeClientSpec(
            val name: String,
            val version: String,
            val clientHeaderId: String,
            val userAgent: String,
            val extraClientJson: String,
            val sendWebHeaders: Boolean = false,
            val useThirdPartyEmbed: Boolean = false
        )

        val clients = listOf(
            InnerTubeClientSpec(
                name = "ANDROID_VR",
                version = "1.62.27",
                clientHeaderId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extraClientJson = """"deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L""""
            ),
            InnerTubeClientSpec(
                name = "IOS",
                version = "20.11.6",
                clientHeaderId = "5",
                userAgent = "com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                extraClientJson = """"deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2""""
            ),
            InnerTubeClientSpec(
                name = "ANDROID",
                version = "20.11.41",
                clientHeaderId = "3",
                userAgent = "com.google.android.youtube/20.11.41 (Linux; U; Android 14) gzip",
                extraClientJson = """"androidSdkVersion":34,"osName":"Android","osVersion":"14""""
            ),
            InnerTubeClientSpec(
                name = "WEB_EMBEDDED_PLAYER",
                version = "1.20250310.01.00",
                clientHeaderId = "56",
                userAgent = DESKTOP_MOBILE_UA,
                extraClientJson = "",
                sendWebHeaders = true,
                useThirdPartyEmbed = true
            ),
            InnerTubeClientSpec(
                name = "TVHTML5",
                version = "7.20250312.16.00",
                clientHeaderId = "7",
                userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                extraClientJson = "",
                sendWebHeaders = true
            ),
            InnerTubeClientSpec(
                name = "MWEB",
                version = "2.20250312.01.00",
                clientHeaderId = "2",
                userAgent = DESKTOP_MOBILE_UA,
                extraClientJson = "",
                sendWebHeaders = true
            )
        )

        val collected = LinkedHashMap<String, DetectedMedia>()
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val webEndpoint = if (!apiKey.isNullOrBlank()) {
            "https://www.youtube.com/youtubei/v1/player?key=$apiKey&prettyPrint=false"
        } else {
            "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        }
        val nativeEndpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"

        var successfulClients = 0
        for (spec in clients) {
            val clientFields = buildList {
                add(""""clientName":"${spec.name}"""")
                add(""""clientVersion":"${spec.version}"""")
                add(""""hl":"en"""")
                add(""""gl":"US"""")
                if (!visitorData.isNullOrBlank()) {
                    add(""""visitorData":"$visitorData"""")
                }
                if (spec.extraClientJson.isNotBlank()) {
                    add(spec.extraClientJson)
                }
            }.joinToString(",")

            val thirdPartyBlock = if (spec.useThirdPartyEmbed) {
                ""","thirdParty":{"embedUrl":"https://www.youtube.com/"}"""
            } else {
                ""
            }

            val payload = """{"context":{"client":{$clientFields}$thirdPartyBlock},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}"""

            val req = Request.Builder()
                .url(if (spec.sendWebHeaders) webEndpoint else nativeEndpoint)
                .post(payload.toRequestBody(jsonMediaType))
                .header("User-Agent", spec.userAgent)
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", spec.clientHeaderId)
                .header("X-YouTube-Client-Version", spec.version)
                .apply {
                    if (!visitorData.isNullOrBlank()) header("X-Goog-Visitor-Id", visitorData)
                    if (spec.sendWebHeaders) {
                        header("Origin", "https://www.youtube.com")
                        header("Referer", "https://www.youtube.com/")
                        if (!ytCookies.isNullOrBlank()) header("Cookie", ytCookies)
                    }
                }
                .build()

            val parsed = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val bodyText = resp.body?.string().orEmpty()
                    if (bodyText.isBlank()) return@use emptyList()
                    parsePlayerJsonStreams(bodyText, pageUrl, oEmbedTitle)
                }
            }.getOrDefault(emptyList())

            if (parsed.isNotEmpty()) {
                successfulClients++
            }
            parsed.forEach { item ->
                if (!collected.containsKey(item.url)) {
                    collected[item.url] = item
                }
                // If IOS/MWEB returns an HLS master playlist, also surface any separate audio rendition
                if (item.extension.equals("m3u8", ignoreCase = true)) {
                    extractHlsAudioTracks(client, item).forEach { audioItem ->
                        if (!collected.containsKey(audioItem.url)) {
                            collected[audioItem.url] = audioItem
                        }
                    }
                }
            }
            val hasHls = collected.values.any { it.extension.equals("m3u8", ignoreCase = true) }
            val hasVideo = collected.values.any { it.mediaType == MediaType.VIDEO }
            val hasAudio = collected.values.any { it.mediaType == MediaType.AUDIO }
            if (successfulClients >= 2 && hasHls && hasVideo && hasAudio) {
                break
            }
        }
        return collected.values.toList()
    }

    private fun fetchYouTubeOEmbedTitle(client: OkHttpClient, videoId: String): String {
        val req = Request.Builder()
            .url("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json")
            .header("User-Agent", DESKTOP_MOBILE_UA)
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val root = Json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                root["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            }
        }.getOrDefault("")
    }

    private fun fetchYouTubeVisitorAndKey(client: OkHttpClient, videoId: String): Pair<String?, String?> {
        val req = Request.Builder()
            .url("https://www.youtube.com/embed/$videoId")
            .header("User-Agent", DESKTOP_MOBILE_UA)
            .header("Referer", "https://www.youtube.com/")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null to null
                val html = resp.body?.source()?.let { src ->
                    src.request(256 * 1024L)
                    src.buffer.clone().readUtf8()
                }.orEmpty()
                val vd = Regex("\"visitorData\":\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                val key = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                vd to key
            }
        }.getOrDefault(null to null)
    }

    private fun extractHlsAudioTracks(client: OkHttpClient, hlsItem: DetectedMedia): List<DetectedMedia> {
        val req = Request.Builder()
            .url(hlsItem.url)
            .header("User-Agent", userAgentForUrl(hlsItem.url))
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val text = resp.body?.string().orEmpty()
                val baseUri = runCatching { URI(hlsItem.url) }.getOrNull()
                val out = mutableListOf<DetectedMedia>()
                text.lines().forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.startsWith("#EXT-X-MEDIA:") && line.contains("TYPE=AUDIO", ignoreCase = true)) {
                        val audioUri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                        val name = Regex("NAME=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1).orEmpty()
                        if (!audioUri.isNullOrBlank()) {
                            val resolved = baseUri?.resolve(audioUri)?.toString() ?: audioUri
                            out.add(
                                DetectedMedia(
                                    url = resolved,
                                    title = hlsItem.title,
                                    mimeType = "application/x-mpegURL",
                                    mediaType = MediaType.AUDIO,
                                    extension = "m3u8",
                                    pageUrl = hlsItem.pageUrl,
                                    qualityLabel = if (name.isNotBlank()) "Audio ($name)" else "HLS Audio"
                                )
                            )
                        }
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    suspend fun verifyAndFilterCandidates(
        client: OkHttpClient,
        candidates: List<DetectedMedia>
    ): List<DetectedMedia> = withContext(Dispatchers.IO) {
        val uniqueCandidates = candidates.distinctBy { Triple(it.url, it.mediaType, it.extension) }
        val semaphore = Semaphore(8)
        val audioUrlCache = ConcurrentHashMap<String, Boolean>()

        coroutineScope {
            uniqueCandidates.mapIndexed { idx, candidate ->
                async {
                    val blocked = if (candidate.muxAudioUrl.isNotBlank()) {
                        hasUmpOrControlParams(candidate.url) || hasUmpOrControlParams(candidate.muxAudioUrl)
                    } else {
                        isUnplayableChunkOrControlUrl(candidate.url)
                    }
                    if (blocked) return@async idx to null

                    semaphore.withPermit {
                        val verifiedMain = verifyStreamCandidate(client, candidate) ?: return@withPermit idx to null
                        if (verifiedMain.muxAudioUrl.isNotBlank()) {
                            val audioOk = audioUrlCache.getOrPut(verifiedMain.muxAudioUrl) {
                                val audioProbe = DetectedMedia(
                                    url = verifiedMain.muxAudioUrl,
                                    title = verifiedMain.title,
                                    mimeType = "audio/mp4",
                                    mediaType = MediaType.AUDIO,
                                    extension = "m4a",
                                    pageUrl = verifiedMain.pageUrl
                                )
                                verifyStreamCandidate(client, audioProbe) != null
                            }
                            if (!audioOk) return@withPermit idx to null
                        }
                        idx to verifiedMain
                    }
                }
            }.awaitAll()
                .sortedBy { it.first }
                .mapNotNull { it.second }
        }
    }

    fun verifyStreamCandidate(client: OkHttpClient, media: DetectedMedia): DetectedMedia? {
        if (media.muxAudioUrl.isNotBlank()) {
            if (hasUmpOrControlParams(media.url) || hasUmpOrControlParams(media.muxAudioUrl)) return null
        } else if (isUnplayableChunkOrControlUrl(media.url)) {
            return null
        }

        val ua = userAgentForUrl(media.url)
        val effectiveReferer = effectiveRefererForUrl(media.url, media.pageUrl)
        val sendReferer = shouldSendReferer(media.url)
        val cookies = if (sendReferer) cookiesForUrl(media.url, effectiveReferer) else null

        fun evaluateGetResponse(resp: okhttp3.Response, isQueryRangeProbe: Boolean = false): DetectedMedia? {
            if (!resp.isSuccessful && resp.code != 206) return null
            val mime = resp.header("Content-Type")?.lowercase()?.substringBefore(';')?.trim().orEmpty()
            val isDashOrPlaylistMime = mime.contains("mpegurl") || mime.contains("dash+xml")
            if (!isDashOrPlaylistMime && (mime.contains("html") || mime.contains("xml") || mime.contains("json") ||
                    mime.contains("text/plain") || mime.contains("yt-ump") || mime.startsWith("image/"))
            ) {
                return null
            }

            val isPlaylist = media.extension.lowercase() in STREAM_EXTENSIONS || isDashOrPlaylistMime
            val rangeTotal = resp.header("Content-Range")
                ?.let { Regex("/(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
            val headerLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            val resolvedSize = when {
                rangeTotal != null && rangeTotal > 0L -> rangeTotal
                !isQueryRangeProbe && resp.code == 200 && headerLength > 0L -> headerLength
                else -> media.contentLengthBytes
            }

            // Read up to 512 bytes to detect fake HTML/JSON/tiny stubs
            val headBytes = resp.body?.source()?.let { src ->
                src.request(512L)
                val available = minOf(src.buffer.size, 512L).toInt()
                src.buffer.clone().readByteArray(available.toLong())
            } ?: ByteArray(0)

            if (headBytes.isEmpty()) return null
            val headText = String(headBytes, Charsets.UTF_8).trimStart().lowercase()
            val isValidDashXml = (media.extension.equals("mpd", ignoreCase = true) || mime.contains("dash+xml")) &&
                (headText.contains("<mpd") || headText.startsWith("<?xml"))
            if (headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                (headText.startsWith("<?xml") && !isValidDashXml) ||
                headText.startsWith("{")
            ) {
                return null
            }

            if (!isPlaylist && !isQueryRangeProbe && resolvedSize in 0L until MIN_VALID_MEDIA_BYTES) {
                return null
            }
            if (!isPlaylist && !isQueryRangeProbe && resp.code == 200 && headBytes.size < 512 && resolvedSize <= 0L) {
                return null
            }

            val finalSize = if (media.muxAudioUrl.isNotBlank() && media.contentLengthBytes > resolvedSize) {
                media.contentLengthBytes
            } else {
                resolvedSize
            }

            return media.copy(
                mimeType = mime.ifBlank { media.mimeType },
                contentLengthBytes = finalSize
            )
        }

        val rangeReq = Request.Builder()
            .url(media.url)
            .get()
            .header("User-Agent", ua)
            .header("Range", "bytes=0-4095")
            .header("Accept", "*/*")
            .apply {
                if (sendReferer && effectiveReferer.isNotBlank()) header("Referer", effectiveReferer)
                if (!cookies.isNullOrBlank()) header("Cookie", cookies)
            }
            .build()

        val verified = runCatching {
            client.newCall(rangeReq).execute().use { evaluateGetResponse(it, isQueryRangeProbe = false) }
        }.getOrNull()

        if (verified != null) return verified

        // For googlevideo videoplayback URLs, probe with &range=0-4095 query param if header Range failed
        if (media.url.contains("videoplayback", ignoreCase = true)) {
            val base = media.url
                .replace(Regex("([?&])range=[^&]*"), "$1")
                .replace("?&", "?")
                .replace("&&", "&")
                .trimEnd('&', '?')
            val sep = if ('?' in base) '&' else '?'
            val queryRangeUrl = "$base${sep}range=0-4095"
            val queryProbeReq = Request.Builder()
                .url(queryRangeUrl)
                .get()
                .header("User-Agent", ua)
                .header("Accept", "*/*")
                .apply {
                    if (sendReferer && effectiveReferer.isNotBlank()) header("Referer", effectiveReferer)
                    if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                }
                .build()
            val queryVerified = runCatching {
                client.newCall(queryProbeReq).execute().use { evaluateGetResponse(it, isQueryRangeProbe = true) }
            }.getOrNull()
            if (queryVerified != null) return queryVerified
        }

        // Fallback HEAD if server rejects Range GET (416 / 405 / 403)
        val headReq = Request.Builder()
            .url(media.url)
            .head()
            .header("User-Agent", ua)
            .header("Accept", "*/*")
            .apply {
                if (sendReferer && effectiveReferer.isNotBlank()) header("Referer", effectiveReferer)
                if (!cookies.isNullOrBlank()) header("Cookie", cookies)
            }
            .build()

        val headVerified = runCatching {
            client.newCall(headReq).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return@use null
                val mime = resp.header("Content-Type")?.lowercase()?.substringBefore(';')?.trim().orEmpty()
                val isDashOrPlaylistMime = mime.contains("mpegurl") || mime.contains("dash+xml")
                if (!isDashOrPlaylistMime && (mime.contains("html") || mime.contains("xml") || mime.contains("json") ||
                        mime.contains("text/plain") || mime.contains("yt-ump") || mime.startsWith("image/"))
                ) {
                    return@use null
                }
                val isPlaylist = media.extension.lowercase() in STREAM_EXTENSIONS || isDashOrPlaylistMime
                val size = resp.header("Content-Length")?.toLongOrNull() ?: media.contentLengthBytes
                if (!isPlaylist && size in 0L until MIN_VALID_MEDIA_BYTES) return@use null
                media.copy(
                    mimeType = mime.ifBlank { media.mimeType },
                    contentLengthBytes = size
                )
            }
        }.getOrNull()

        if (headVerified != null) return headVerified

        // Fallback 3: plain GET without Cookie/Referer/Range (for servers rejecting Range/HEAD or strict Referer)
        val plainGetReq = Request.Builder()
            .url(media.url)
            .get()
            .header("User-Agent", ua)
            .header("Accept", "*/*")
            .build()

        return runCatching {
            client.newCall(plainGetReq).execute().use { evaluateGetResponse(it, isQueryRangeProbe = false) }
        }.getOrNull()
    }

    fun extractHtmlTitle(html: String): String {
        val ogTitle = Regex("<meta[^>]+(?:property|name)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
        val titleTag = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
        return (ogTitle ?: titleTag ?: "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(" - YouTube", "")
            .trim()
    }

    fun extractMediaFromHtml(
        html: String,
        baseUrl: String,
        pageTitle: String
    ): List<DetectedMedia> {
        val candidates = LinkedHashMap<String, DetectedMedia>()
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()

        fun addCandidate(rawCandidateUrl: String, typeHint: MediaType? = null, quality: String = "") {
            val unescaped = rawCandidateUrl
                .replace("\\u0026", "&")
                .replace("\\u003d", "=")
                .replace("\\/", "/")
                .replace("&amp;", "&")
                .trim()
            if (unescaped.isBlank() || unescaped.startsWith("blob:") || unescaped.startsWith("data:")) return
            val resolved = runCatching {
                if (unescaped.startsWith("http://") || unescaped.startsWith("https://")) unescaped
                else baseUri?.resolve(unescaped)?.toString().orEmpty()
            }.getOrDefault("")
            if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) return
            if (AdBlockEngine.isAdUrl(resolved)) return

            val detected = detectFromUrl(resolved, pageUrl = baseUrl, pageTitle = pageTitle, qualityLabel = quality)
                ?: if (typeHint != null) {
                    DetectedMedia(
                        url = resolved,
                        title = pageTitle.ifBlank { if (typeHint == MediaType.AUDIO) "Audio Track" else "Video Clip" },
                        mimeType = if (typeHint == MediaType.AUDIO) "audio/mp4" else "video/mp4",
                        mediaType = typeHint,
                        extension = if (typeHint == MediaType.AUDIO) "m4a" else "mp4",
                        pageUrl = baseUrl,
                        qualityLabel = quality
                    )
                } else null

            if (detected != null && !candidates.containsKey(detected.url)) {
                candidates[detected.url] = detected
            }
        }

        // 1. OpenGraph & Twitter meta video/audio tags
        val ogVideoRegex = Regex(
            "<meta[^>]+(?:property|name)=[\"'](?:og:video(?::url|:secure_url)?|twitter:player:stream)[\"'][^>]+content=[\"']([^\"']+)[\"']",
            RegexOption.IGNORE_CASE
        )
        ogVideoRegex.findAll(html).forEach { match ->
            addCandidate(match.groupValues[1], MediaType.VIDEO)
        }

        val ogAudioRegex = Regex(
            "<meta[^>]+(?:property|name)=[\"'](?:og:audio(?::url|:secure_url)?)[\"'][^>]+content=[\"']([^\"']+)[\"']",
            RegexOption.IGNORE_CASE
        )
        ogAudioRegex.findAll(html).forEach { match ->
            addCandidate(match.groupValues[1], MediaType.AUDIO)
        }

        // 2. HTML5 <video>, <audio>, <source> src & data-src attributes
        val mediaTagAttrRegex = Regex(
            "<(?:video|audio|source)[^>]+(?:src|data-src)=[\"']([^\"']+)[\"']",
            RegexOption.IGNORE_CASE
        )
        mediaTagAttrRegex.findAll(html).forEach { match ->
            val tagSnippet = match.value.lowercase()
            val hint = if (tagSnippet.startsWith("<audio")) MediaType.AUDIO else null
            addCandidate(match.groupValues[1], hint)
        }

        // 3. JSON-LD & Social Media (TikTok, Likee, Facebook, Instagram, SnackVideo, Dailymotion) JSON URLs
        val jsonMediaKeysRegex = Regex(
            "\"(?:contentUrl|mp4Url|videoUrl|audioUrl|streamUrl|playAddr|downloadAddr|playUrl|play_url|video_url|video_src|videoSrc|hd_url|sd_url|browser_native_hd_url|browser_native_sd_url|playable_url_quality_hd|playable_url)\"\\s*:\\s*\"([^\"]+)\"",
            RegexOption.IGNORE_CASE
        )
        jsonMediaKeysRegex.findAll(html).forEach { match ->
            val key = match.value.lowercase()
            val hint = if (key.contains("audio")) MediaType.AUDIO else MediaType.VIDEO
            val qHint = when {
                key.contains("hd") || key.contains("downloadaddr") -> "HD"
                key.contains("sd") -> "SD"
                else -> ""
            }
            addCandidate(match.groupValues[1], hint, qHint)
        }

        // 3b. TikTok UrlList arrays inside __UNIVERSAL_DATA_FOR_REHYDRATION__ / SIGI_STATE
        val tikTokUrlListRegex = Regex("\"UrlList\"\\s*:\\s*\\[\\s*\"(https?[^\"]+)\"", RegexOption.IGNORE_CASE)
        tikTokUrlListRegex.findAll(html).forEach { match ->
            addCandidate(match.groupValues[1], MediaType.VIDEO, "HD")
        }

        // 4. Direct <a href="..."> links to audio/video files
        val hrefMediaRegex = Regex(
            "href=[\"']([^\"']+\\.(?:mp4|mkv|webm|mov|avi|flv|3gp|3g2|m4v|ts|m2ts|wmv|mpeg|mpg|ogv|f4v|mp3|m4a|aac|ogg|oga|wav|flac|opus|wma|weba|amr|aiff|m4b|m4r|ac3|m3u8|mpd)(?:\\?[^\"']*)?)[\"']",
            RegexOption.IGNORE_CASE
        )
        hrefMediaRegex.findAll(html).forEach { match ->
            addCandidate(match.groupValues[1])
        }

        // 5. Embedded unencrypted progressive player JSON formats (brace-balanced extraction)
        extractBalancedJsonAfter(html, "ytInitialPlayerResponse")?.let { jsonStr ->
            parsePlayerJsonStreams(jsonStr, baseUrl, pageTitle).forEach { media ->
                if (!candidates.containsKey(media.url)) {
                    candidates[media.url] = media
                }
            }
        }

        // 6. General direct media URLs embedded in scripts/markup
        val generalMediaUrlRegex = Regex(
            "https?:\\\\?/\\\\?/[^\"'\\s<>]+?\\.(?:mp4|mkv|webm|mov|avi|flv|3gp|m4v|ts|wmv|mpeg|mpg|ogv|mp3|m4a|wav|aac|ogg|oga|flac|opus|wma|weba|amr|aiff|m3u8|mpd)(?:\\?[^\"'\\s<>]*)?",
            RegexOption.IGNORE_CASE
        )
        generalMediaUrlRegex.findAll(html).forEach { match ->
            addCandidate(match.value)
        }

        return candidates.values.toList()
    }

    fun parsePlayerJsonStreams(
        jsonStr: String,
        pageUrl: String,
        fallbackTitle: String
    ): List<DetectedMedia> {
        val out = LinkedHashMap<String, DetectedMedia>()
        runCatching {
            val root = Json.parseToJsonElement(jsonStr).jsonObject
            val videoTitle = root["videoDetails"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
                .ifBlank { fallbackTitle }
            val streamingData = root["streamingData"]?.jsonObject ?: return@runCatching

            // Muxed formats (contain BOTH video + audio tracks)
            streamingData["formats"]?.jsonArray?.forEach { elem ->
                val fmt = elem.jsonObject
                val streamUrl = fmt["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (streamUrl.startsWith("http") && !isUnplayableChunkOrControlUrl(streamUrl)) {
                    val quality = fmt["qualityLabel"]?.jsonPrimitive?.contentOrNull
                        ?.ifBlank { null }
                        ?: fmt["quality"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val fmtLen = fmt["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
                    val detected = detectFromUrl(streamUrl, pageUrl = pageUrl, pageTitle = videoTitle, qualityLabel = quality)
                    if (detected != null && !out.containsKey(detected.url)) {
                        out[detected.url] = detected.copy(
                            title = videoTitle.ifBlank { detected.title },
                            contentLengthBytes = if (fmtLen > 0L) fmtLen else detected.contentLengthBytes
                        )
                    }
                }
            }

            // Adaptive audio-only formats (M4A / WebM Opus audio) & adaptive HD/2K/4K video formats
            val adaptiveAudioCandidates = mutableListOf<Pair<Int, DetectedMedia>>()
            // (height, codecPriority [lower=better], DetectedMedia, rawQualityLabel, containerExt)
            data class AdaptiveVideoEntry(
                val height: Int,
                val codecRank: Int,
                val media: DetectedMedia,
                val rawQuality: String,
                val containerExt: String
            )
            val adaptiveVideoCandidates = mutableListOf<AdaptiveVideoEntry>()

            streamingData["adaptiveFormats"]?.jsonArray?.forEach { elem ->
                val fmt = elem.jsonObject
                val streamUrl = fmt["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val mime = fmt["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                if (streamUrl.startsWith("http") && !hasUmpOrControlParams(streamUrl)) {
                    val fmtLen = fmt["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
                    if (mime.startsWith("audio/")) {
                        val bitrateKbps = (fmt["bitrate"]?.jsonPrimitive?.intOrNull ?: 0) / 1000
                        val q = if (bitrateKbps > 0) "${bitrateKbps}kbps" else "Audio"
                        val detected = detectFromUrl(streamUrl, pageUrl = pageUrl, pageTitle = videoTitle, qualityLabel = q)
                        if (detected != null) {
                            val item = detected.copy(
                                mediaType = MediaType.AUDIO,
                                title = videoTitle.ifBlank { detected.title },
                                contentLengthBytes = if (fmtLen > 0L) fmtLen else detected.contentLengthBytes
                            )
                            adaptiveAudioCandidates.add(bitrateKbps to item)
                            if (!out.containsKey(item.url)) {
                                out[item.url] = item
                            }
                        }
                    } else if (mime.startsWith("video/mp4") || mime.startsWith("video/webm")) {
                        val codecRank = when {
                            mime.startsWith("video/mp4") && mime.contains("avc1") -> 0
                            mime.startsWith("video/mp4") && mime.contains("vp09") -> 1
                            mime.startsWith("video/mp4") && mime.contains("av01") -> 2
                            mime.startsWith("video/mp4") -> 3
                            mime.startsWith("video/webm") && (mime.contains("vp9") || mime.contains("vp09")) -> 4
                            else -> 99
                        }
                        if (codecRank < 99) {
                            val height = fmt["height"]?.jsonPrimitive?.intOrNull ?: 0
                            val qLabel = fmt["qualityLabel"]?.jsonPrimitive?.contentOrNull?.ifBlank { null }
                                ?: if (height > 0) "${height}p" else ""
                            if (height in 144..4320 && qLabel.isNotBlank()) {
                                val cleanUrl = normalizeStreamUrl(streamUrl)
                                val containerExt = if (mime.startsWith("video/webm")) "webm" else "mp4"
                                val videoItem = DetectedMedia(
                                    url = cleanUrl,
                                    title = videoTitle.ifBlank { "HD Video" },
                                    mimeType = if (containerExt == "webm") "video/webm" else "video/mp4",
                                    mediaType = MediaType.VIDEO,
                                    extension = containerExt,
                                    contentLengthBytes = fmtLen,
                                    pageUrl = pageUrl,
                                    qualityLabel = qLabel
                                )
                                adaptiveVideoCandidates.add(
                                    AdaptiveVideoEntry(height, codecRank, videoItem, qLabel, containerExt)
                                )
                            }
                        }
                    }
                }
            }

            // Pair adaptive HD / 2K / 4K video streams with matching audio (MP4+M4A or WebM+Opus)
            val bestM4aAudio = adaptiveAudioCandidates
                .filter { it.second.extension.equals("m4a", ignoreCase = true) }
                .maxByOrNull { it.first }
                ?.second
            val bestWebmAudio = adaptiveAudioCandidates
                .filter { it.second.extension.equals("weba", ignoreCase = true) || it.second.extension.equals("webm", ignoreCase = true) }
                .maxByOrNull { it.first }
                ?.second

            val existingProgressiveQualities = out.values
                .filter { it.mediaType == MediaType.VIDEO }
                .map { it.qualityLabel.lowercase() }

            adaptiveVideoCandidates
                .filter { entry ->
                    (entry.containerExt == "mp4" && bestM4aAudio != null) ||
                        (entry.containerExt == "webm" && bestWebmAudio != null)
                }
                .sortedWith(compareByDescending<AdaptiveVideoEntry> { it.height }.thenBy { it.codecRank })
                .distinctBy { it.height to it.containerExt }
                .take(14)
                .forEach { entry ->
                    val audioPartner = if (entry.containerExt == "webm") bestWebmAudio else bestM4aAudio
                    if (audioPartner != null) {
                        val alreadyHasHeightAndContainer = existingProgressiveQualities.any {
                            it.contains("${entry.height}p") && it.contains(entry.containerExt)
                        }
                        if (!alreadyHasHeightAndContainer || entry.height >= 480) {
                            val combinedSize = if (entry.media.contentLengthBytes > 0L && audioPartner.contentLengthBytes > 0L) {
                                entry.media.contentLengthBytes + audioPartner.contentLengthBytes
                            } else {
                                entry.media.contentLengthBytes
                            }
                            val resBadge = when {
                                entry.height >= 4320 -> "8K UHD"
                                entry.height >= 2160 -> "4K Ultra HD"
                                entry.height >= 1440 -> "2K QHD"
                                entry.height >= 1080 -> "Full HD"
                                entry.height >= 720 -> "HD"
                                else -> "SD"
                            }
                            val paired = entry.media.copy(
                                contentLengthBytes = combinedSize,
                                qualityLabel = "${entry.rawQuality} • $resBadge (${entry.containerExt.uppercase()})",
                                muxAudioUrl = audioPartner.url
                            )
                            if (!out.containsKey(paired.url)) {
                                out[paired.url] = paired
                            }
                        }
                    }
                }

            // HLS manifest URL (when returned by iOS/TV clients)
            val hlsUrl = streamingData["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (hlsUrl.startsWith("http") && !out.containsKey(hlsUrl)) {
                out[hlsUrl] = DetectedMedia(
                    url = hlsUrl,
                    title = videoTitle.ifBlank { "Video Stream" },
                    mimeType = "application/x-mpegURL",
                    mediaType = MediaType.VIDEO,
                    extension = "m3u8",
                    pageUrl = pageUrl,
                    qualityLabel = "HLS HD Stream"
                )
            }
        }
        val list = out.values.toList()
        return list.sortedWith(
            compareBy<DetectedMedia> { if (it.mediaType == MediaType.VIDEO) 0 else 1 }
                .thenByDescending {
                    Regex("(\\d{3,4})p").find(it.qualityLabel)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                }
                .thenBy {
                    when {
                        it.extension.lowercase() in setOf("mp4", "m4a", "mp3", "aac") -> 0
                        it.extension.lowercase() == "webm" -> 1
                        it.extension.lowercase() == "m3u8" -> 2
                        else -> 3
                    }
                }
        )
    }

    fun withAudioExtractionFallback(items: List<DetectedMedia>): List<DetectedMedia> {
        if (items.isEmpty()) return items
        val hasM4aOrMp3Audio = items.any {
            it.mediaType == MediaType.AUDIO &&
                it.extension.lowercase() in setOf("m4a", "mp3", "aac")
        }
        if (hasM4aOrMp3Audio) return items

        // If a paired adaptive video already carries a verified direct M4A audio URL, expose it directly
        val pairedM4aItem = items.firstOrNull {
            it.mediaType == MediaType.VIDEO && it.muxAudioUrl.isNotBlank()
        }
        if (pairedM4aItem != null) {
            val directAudio = DetectedMedia(
                url = pairedM4aItem.muxAudioUrl,
                title = pairedM4aItem.title,
                mimeType = "audio/mp4",
                mediaType = MediaType.AUDIO,
                extension = "m4a",
                pageUrl = pairedM4aItem.pageUrl,
                qualityLabel = "M4A Audio (AAC)"
            )
            return items + directAudio
        }

        // Only extract audio from genuine single-file muxed progressive videos (never silent video-only adaptive tracks)
        val bestMuxedVideo = items.firstOrNull {
            it.mediaType == MediaType.VIDEO &&
                it.muxAudioUrl.isBlank() &&
                !it.extension.equals("m3u8", ignoreCase = true) &&
                !it.extension.equals("mpd", ignoreCase = true)
        } ?: return items

        val extractedAudioOption = DetectedMedia(
            url = bestMuxedVideo.url,
            title = bestMuxedVideo.title,
            mimeType = "audio/mp4",
            mediaType = MediaType.AUDIO,
            extension = "m4a",
            contentLengthBytes = if (bestMuxedVideo.contentLengthBytes > 0L) {
                (bestMuxedVideo.contentLengthBytes / 4L).coerceAtLeast(64_000L)
            } else {
                -1L
            },
            pageUrl = bestMuxedVideo.pageUrl,
            qualityLabel = "M4A Audio (AAC Track)",
            extractAudioFromVideo = true
        )
        return items + extractedAudioOption
    }

    private fun extractBalancedJsonAfter(text: String, marker: String): String? {
        val markerIdx = text.indexOf(marker)
        if (markerIdx == -1) return null
        val startIdx = text.indexOf('{', markerIdx + marker.length)
        if (startIdx == -1) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIdx until text.length) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return text.substring(startIdx, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun resolveExtension(
        dispositionName: String?,
        contentType: String,
        fastGuessExt: String?,
        mediaType: MediaType
    ): String {
        return when {
            dispositionName?.contains('.') == true -> dispositionName.substringAfterLast('.').lowercase()
            contentType.contains("mpegurl") -> "m3u8"
            contentType.contains("dash+xml") -> "mpd"
            contentType.contains("mpeg") && mediaType == MediaType.AUDIO -> "mp3"
            contentType.contains("mp4") && mediaType == MediaType.AUDIO -> "m4a"
            contentType.contains("aac") || contentType.contains("adts") -> "aac"
            contentType.contains("opus") -> "opus"
            contentType.contains("ogg") -> if (mediaType == MediaType.AUDIO) "ogg" else "ogv"
            contentType.contains("wav") -> "wav"
            contentType.contains("flac") -> "flac"
            contentType.contains("amr") -> "amr"
            contentType.contains("aiff") -> "aiff"
            contentType.contains("ms-wma") -> "wma"
            contentType.contains("ms-wmv") -> "wmv"
            contentType.contains("msvideo") || contentType.contains("avi") -> "avi"
            contentType.contains("quicktime") -> "mov"
            contentType.contains("flv") -> "flv"
            contentType.contains("3gpp2") -> "3g2"
            contentType.contains("3gpp") -> "3gp"
            contentType.contains("mp2t") -> "ts"
            contentType.contains("webm") -> if (mediaType == MediaType.AUDIO) "weba" else "webm"
            contentType.contains("matroska") || contentType.contains("mkv") -> "mkv"
            contentType.contains("mp4") -> "mp4"
            fastGuessExt != null -> fastGuessExt
            mediaType == MediaType.AUDIO -> "mp3"
            else -> "mp4"
        }
    }

    const val DOM_SCANNER_JS = """
        (function() {
            var results = [];
            function isBadStreamUrl(url) {
                var low = url.toLowerCase();
                return low.indexOf('storyboard') !== -1 || low.indexOf('ptracking') !== -1;
            }
            function pushMedia(url, tag, quality) {
                if (!url || typeof url !== 'string') return;
                if (url.indexOf('http://') !== 0 && url.indexOf('https://') !== 0) return;
                if (isBadStreamUrl(url)) return;
                results.push(url + '||' + (tag || 'VIDEO') + '||' + (quality || ''));
            }
            function inspectPlayerObj(pr) {
                try {
                    if (!pr || !pr.streamingData) return;
                    if (window.MediaVaultBridge && window.MediaVaultBridge.onPlayerJsonFound) {
                        window.MediaVaultBridge.onPlayerJsonFound(JSON.stringify(pr), window.location.href);
                    }
                    var sd = pr.streamingData;
                    (sd.formats || []).forEach(function(f) {
                        if (f.url) pushMedia(f.url, 'VIDEO', f.qualityLabel || '');
                    });
                    (sd.adaptiveFormats || []).forEach(function(f) {
                        if (f.url && f.mimeType && f.mimeType.indexOf('audio/') === 0) {
                            pushMedia(f.url, 'AUDIO', f.audioQuality || '');
                        }
                    });
                    if (sd.hlsManifestUrl) pushMedia(sd.hlsManifestUrl, 'VIDEO', 'HLS Stream');
                } catch (e) {}
            }
            document.querySelectorAll('video, audio').forEach(function(el) {
                pushMedia(el.currentSrc, el.tagName, '');
                pushMedia(el.src, el.tagName, '');
                el.querySelectorAll('source').forEach(function(s) {
                    pushMedia(s.src, el.tagName, s.getAttribute('label') || s.getAttribute('size') || '');
                });
            });
            document.querySelectorAll('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"]').forEach(function(m) {
                pushMedia(m.content, 'VIDEO', '');
            });
            document.querySelectorAll('meta[property="og:audio"], meta[property="og:audio:url"]').forEach(function(m) {
                pushMedia(m.content, 'AUDIO', '');
            });
            var mediaRegex = /\.(mp4|mkv|webm|mov|avi|flv|3gp|3g2|m4v|ts|m2ts|wmv|mpeg|mpg|ogv|f4v|mp3|m4a|aac|ogg|oga|wav|flac|opus|wma|weba|amr|aiff|m4b|m4r|ac3|m3u8|mpd)(\?|#|$)/i;
            var audioRegex = /\.(mp3|m4a|aac|ogg|oga|wav|flac|opus|wma|weba|amr|aiff|m4b|m4r|ac3)(\?|#|$)/i;
            document.querySelectorAll('a[href]').forEach(function(a) {
                if (a.href && mediaRegex.test(a.href)) {
                    pushMedia(a.href, audioRegex.test(a.href) ? 'AUDIO' : 'VIDEO', '');
                }
            });
            try {
                if (window.ytInitialPlayerResponse) inspectPlayerObj(window.ytInitialPlayerResponse);
                var mp = document.getElementById('movie_player');
                if (mp && typeof mp.getPlayerResponse === 'function') inspectPlayerObj(mp.getPlayerResponse());
                if (window.ytplayer && window.ytplayer.config && window.ytplayer.config.args && window.ytplayer.config.args.raw_player_response) {
                    inspectPlayerObj(window.ytplayer.config.args.raw_player_response);
                }
            } catch (e) {}
            return JSON.stringify(results);
        })();
    """

    const val INJECT_MEDIA_HOOK_JS = """
        (function() {
            if (window.__mvHookInstalled) return;
            window.__mvHookInstalled = true;
            var lastHref = window.location.href;
            function checkHref() {
                try {
                    if (window.location.href !== lastHref) {
                        lastHref = window.location.href;
                        if (window.MediaVaultBridge && window.MediaVaultBridge.onPageUrlChanged) {
                            window.MediaVaultBridge.onPageUrlChanged(lastHref, document.title || '');
                        }
                    }
                } catch (e) {}
            }
            window.addEventListener('yt-navigate-finish', checkHref);
            window.addEventListener('popstate', checkHref);
            setInterval(checkHref, 1000);

            function notifyBridge(url, tag, quality) {
                try {
                    if (!url || typeof url !== 'string') return;
                    var low = url.toLowerCase();
                    if (low.indexOf('storyboard') !== -1 || low.indexOf('ptracking') !== -1) return;
                    if (window.MediaVaultBridge && (url.indexOf('http://') === 0 || url.indexOf('https://') === 0)) {
                        window.MediaVaultBridge.onMediaFound(url, tag || 'VIDEO', quality || '');
                    }
                } catch (e) {}
            }
            function notifyPlayerText(text) {
                try {
                    if (!text || text.indexOf('streamingData') === -1) return;
                    if (window.MediaVaultBridge && window.MediaVaultBridge.onPlayerJsonFound) {
                        window.MediaVaultBridge.onPlayerJsonFound(text, window.location.href);
                    }
                } catch (e) {}
            }
            var mediaUrlRegex = /(\.(mp4|mkv|webm|mov|avi|flv|3gp|m4v|ts|wmv|mpeg|mpg|ogv|mp3|m4a|aac|ogg|oga|wav|flac|opus|wma|weba|amr|aiff|m3u8|mpd)(\?|#|$)|videoplayback|mime=video|mime=audio|mime_type=video|mime_type=audio|likeecdnp|tiktokcdn)/i;
            var audioRegex = /(\.(mp3|m4a|aac|ogg|oga|wav|flac|opus|wma|weba|amr|aiff)(\?|#|$)|mime=audio|mime_type=audio)/i;
            var origOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url) {
                this.__mvUrl = url;
                if (typeof url === 'string' && mediaUrlRegex.test(url)) {
                    notifyBridge(url, audioRegex.test(url) ? 'AUDIO' : 'VIDEO', '');
                }
                return origOpen.apply(this, arguments);
            };
            var origSend = XMLHttpRequest.prototype.send;
            XMLHttpRequest.prototype.send = function() {
                this.addEventListener('load', function() {
                    try {
                        var u = this.__mvUrl || '';
                        if (typeof u === 'string' && (u.indexOf('youtubei/v1/player') !== -1 || u.indexOf('get_video_info') !== -1)) {
                            if (this.responseText) notifyPlayerText(this.responseText);
                        }
                    } catch (e) {}
                });
                return origSend.apply(this, arguments);
            };
            if (window.fetch) {
                var origFetch = window.fetch;
                window.fetch = function(input) {
                    var u = '';
                    try {
                        u = (typeof input === 'string') ? input : (input && input.url) || '';
                        if (u && mediaUrlRegex.test(u)) {
                            notifyBridge(u, audioRegex.test(u) ? 'AUDIO' : 'VIDEO', '');
                        }
                    } catch (e) {}
                    return origFetch.apply(this, arguments).then(function(resp) {
                        try {
                            if (u && (u.indexOf('youtubei/v1/player') !== -1 || u.indexOf('streamingData') !== -1)) {
                                resp.clone().text().then(notifyPlayerText).catch(function(){});
                            }
                        } catch (e) {}
                        return resp;
                    });
                };
            }
            ['play', 'loadedmetadata', 'canplay'].forEach(function(evtName) {
                document.addEventListener(evtName, function(e) {
                    var el = e.target;
                    if (el && (el.tagName === 'VIDEO' || el.tagName === 'AUDIO')) {
                        if (el.currentSrc) notifyBridge(el.currentSrc, el.tagName, '');
                        if (el.src) notifyBridge(el.src, el.tagName, '');
                    }
                }, true);
            });
        })();
    """
}
