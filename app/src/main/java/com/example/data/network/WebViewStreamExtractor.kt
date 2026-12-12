package com.example.data.network

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.DetectedMedia
import com.example.data.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

object WebViewStreamExtractor {

    private const val IOS_SAFARI_UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Mobile/15E148 Safari/604.1"

    private const val ANDROID_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun extract(
        context: Context,
        okHttpClient: OkHttpClient,
        rawUrl: String,
        timeoutMs: Long = 12_000L
    ): List<DetectedMedia> {
        val videoId = MediaSniffer.extractYouTubeVideoId(rawUrl)
        val targetUrl = if (videoId != null) {
            "https://m.youtube.com/watch?v=$videoId"
        } else {
            rawUrl
        }

        val collected = ConcurrentHashMap<String, DetectedMedia>()
        val probed = ConcurrentHashMap<String, Boolean>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        return try {
            withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine { cont ->
                        var finished = false
                        var pageTitle = ""
                        var webView: WebView? = null

                        fun destroyWebViewSafe(target: WebView?) {
                            runCatching {
                                target?.stopLoading()
                                target?.removeJavascriptInterface("MediaVaultBridge")
                                target?.webViewClient = WebViewClient()
                                target?.destroy()
                            }
                        }

                        fun completeIfReady() {
                            if (!finished && cont.isActive) {
                                finished = true
                                val old = webView
                                webView = null
                                destroyWebViewSafe(old)
                                cont.resume(collected.values.toList())
                            }
                        }

                        fun submitCandidate(candidate: DetectedMedia) {
                            if (MediaSniffer.isUnplayableChunkOrControlUrl(candidate.url)) return
                            if (probed.putIfAbsent(candidate.url, true) != null) return
                            scope.launch {
                                val verified = MediaSniffer.verifyStreamCandidate(okHttpClient, candidate)
                                if (verified != null) {
                                    collected[verified.url] = verified
                                }
                            }
                        }

                        fun handleCandidateUrl(url: String, tag: String = "VIDEO", quality: String = "") {
                            val sanitized = MediaSniffer.tryBuildPlayableCandidateUrl(url)
                            if (MediaSniffer.isUnplayableChunkOrControlUrl(url) && sanitized == null) return
                            val normalized = sanitized ?: url
                            val detected = MediaSniffer.detectFromUrl(
                                url = normalized,
                                pageUrl = targetUrl,
                                pageTitle = pageTitle,
                                qualityLabel = quality
                            ) ?: if ((url.startsWith("http://") || url.startsWith("https://")) &&
                                !MediaSniffer.isUnplayableChunkOrControlUrl(url) &&
                                !url.contains("youtube.com") &&
                                (tag.equals("VIDEO", true) || tag.equals("AUDIO", true))
                            ) {
                                val type = if (tag.equals("AUDIO", true)) MediaType.AUDIO else MediaType.VIDEO
                                DetectedMedia(
                                    url = MediaSniffer.normalizeStreamUrl(url),
                                    title = pageTitle.ifBlank { if (type == MediaType.AUDIO) "Audio Track" else "Video Clip" },
                                    mimeType = if (type == MediaType.AUDIO) "audio/mpeg" else "video/mp4",
                                    mediaType = type,
                                    extension = if (type == MediaType.AUDIO) "mp3" else "mp4",
                                    pageUrl = targetUrl,
                                    qualityLabel = quality
                                )
                            } else {
                                null
                            }
                            if (detected != null) submitCandidate(detected)
                        }

                        val wv = WebView(context).apply {
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                userAgentString = if (videoId != null) IOS_SAFARI_UA else ANDROID_CHROME_UA
                            }
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onMediaFound(url: String, tag: String, quality: String) {
                                        handleCandidateUrl(url, tag, quality)
                                    }

                                    @JavascriptInterface
                                    fun onPlayerJsonFound(jsonStr: String, pageUrl: String) {
                                        scope.launch {
                                            MediaSniffer.parsePlayerJsonStreams(jsonStr, pageUrl, pageTitle)
                                                .forEach { submitCandidate(it) }
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onPageUrlChanged(url: String, title: String) {
                                        if (title.isNotBlank()) pageTitle = title
                                    }
                                },
                                "MediaVaultBridge"
                            )
                            webViewClient = object : WebViewClient() {
                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    destroyWebViewSafe(view)
                                    webView = null
                                    completeIfReady()
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                    return scheme != "http" && scheme != "https"
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    view?.evaluateJavascript(MediaSniffer.INJECT_MEDIA_HOOK_JS, null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    pageTitle = view?.title.orEmpty()
                                    view?.evaluateJavascript(MediaSniffer.INJECT_MEDIA_HOOK_JS, null)
                                    view?.evaluateJavascript(MediaSniffer.DOM_SCANNER_JS) { raw ->
                                        runCatching {
                                            if (!raw.isNullOrBlank() && raw != "null") {
                                                val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                                                    org.json.JSONTokener(raw).nextValue().toString()
                                                } else raw
                                                val arr = JSONArray(unquoted)
                                                for (i in 0 until arr.length()) {
                                                    val parts = arr.optString(i).split("||")
                                                    if (parts.isNotEmpty() && parts[0].startsWith("http")) {
                                                        handleCandidateUrl(
                                                            parts[0],
                                                            parts.getOrNull(1).orEmpty().ifBlank { "VIDEO" },
                                                            parts.getOrNull(2).orEmpty()
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    if (AdBlockEngine.isAdUrl(reqUrl)) {
                                        return AdBlockEngine.emptyBlockedResponse()
                                    }
                                    if (reqUrl.startsWith("http")) {
                                        handleCandidateUrl(reqUrl)
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }
                            }
                        }
                        webView = wv
                        wv.loadUrl(targetUrl)

                        // Watch for verified streams & resolve early once found
                        scope.launch {
                            val deadline = System.currentTimeMillis() + timeoutMs - 800L
                            var firstFoundAt = 0L
                            while (System.currentTimeMillis() < deadline && cont.isActive) {
                                delay(450L)
                                if (collected.isNotEmpty()) {
                                    if (firstFoundAt == 0L) firstFoundAt = System.currentTimeMillis()
                                    val hasBoth = collected.values.any { it.mediaType == MediaType.VIDEO } &&
                                        collected.values.any { it.mediaType == MediaType.AUDIO }
                                    if (hasBoth || System.currentTimeMillis() - firstFoundAt >= 1800L) {
                                        break
                                    }
                                }
                            }
                            withContext(Dispatchers.Main) {
                                completeIfReady()
                            }
                        }

                        cont.invokeOnCancellation {
                            wv.post {
                                destroyWebViewSafe(wv)
                            }
                        }
                    }
                }
            } ?: collected.values.toList()
        } catch (_: Throwable) {
            collected.values.toList()
        } finally {
            scope.cancel()
        }
    }
}
