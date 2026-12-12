package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DetectedMedia
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaType
import com.example.data.network.MediaSniffer
import com.example.data.network.UrlResolutionResult
import com.example.data.prefs.PreferencesRepository
import com.example.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val preferencesRepository: PreferencesRepository,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private data class ProgressWatermark(
        @Volatile var maxDownloaded: Long = 0L,
        @Volatile var stableTotal: Long = -1L,
        @Volatile var maxFraction: Double = 0.0
    )

    private val progressWatermarks = ConcurrentHashMap<Long, ProgressWatermark>()

    private suspend fun updateProgressMonotonic(
        id: Long,
        rawDownloaded: Long,
        rawTotal: Long,
        speedBytesPerSec: Long,
        isSegmentEstimate: Boolean = false
    ): Pair<Long, Long> {
        val wm = progressWatermarks.getOrPut(id) { ProgressWatermark() }
        val safeDownloaded: Long
        val safeTotal: Long
        synchronized(wm) {
            safeDownloaded = maxOf(wm.maxDownloaded, rawDownloaded.coerceAtLeast(0L))
            wm.maxDownloaded = safeDownloaded

            if (isSegmentEstimate && rawTotal > 0L) {
                val rawFrac = (safeDownloaded.toDouble() / rawTotal.toDouble()).coerceIn(0.0, 0.99)
                val monotonicFrac = maxOf(wm.maxFraction, rawFrac)
                wm.maxFraction = monotonicFrac
                val candidateTotal = if (monotonicFrac > 0.01) {
                    maxOf(safeDownloaded, (safeDownloaded.toDouble() / monotonicFrac).toLong())
                } else {
                    rawTotal
                }
                if (wm.stableTotal <= 0L) {
                    wm.stableTotal = candidateTotal
                } else {
                    wm.stableTotal = maxOf(safeDownloaded, candidateTotal)
                }
                safeTotal = wm.stableTotal
            } else {
                if (rawTotal > 0L) {
                    if (wm.stableTotal <= 0L) {
                        wm.stableTotal = maxOf(rawTotal, safeDownloaded)
                    } else {
                        wm.stableTotal = maxOf(wm.stableTotal, rawTotal, safeDownloaded)
                    }
                } else if (wm.stableTotal > 0L && safeDownloaded > wm.stableTotal) {
                    wm.stableTotal = safeDownloaded
                }
                safeTotal = wm.stableTotal
            }
        }
        downloadDao.updateProgress(
            id = id,
            downloadedBytes = safeDownloaded,
            totalBytes = safeTotal,
            speedBytesPerSec = speedBytesPerSec,
            status = DownloadStatus.DOWNLOADING.name
        )
        return safeDownloaded to safeTotal
    }

    private val downloadsDir: File
        get() = File(context.filesDir, "downloads").apply { mkdirs() }

    private val thumbsDir: File
        get() = File(context.filesDir, "thumbs").apply { mkdirs() }

    init {
        scope.launch {
            downloadDao.pauseInterruptedDownloads()
        }
    }

    val allDownloads: Flow<List<DownloadItemEntity>> = downloadDao.observeAll()
    val queueDownloads: Flow<List<DownloadItemEntity>> = downloadDao.observeQueue()
    val completedDownloads: Flow<List<DownloadItemEntity>> = downloadDao.observeCompleted()
    val vaultDownloads: Flow<List<DownloadItemEntity>> = downloadDao.observeVaulted()

    fun observeItem(id: Long): Flow<DownloadItemEntity?> = downloadDao.observeById(id)

    suspend fun getById(id: Long): DownloadItemEntity? = downloadDao.getById(id)

    suspend fun enqueueDownload(
        detected: DetectedMedia,
        customTitle: String? = null
    ): Result<Long> {
        val prefs = preferencesRepository.preferences.first()
        if (prefs.wifiOnlyEnabled && !isWifiConnected()) {
            return Result.failure(IllegalStateException("Wi-Fi only mode is enabled. Connect to Wi-Fi or disable it in Settings."))
        }

        val cleanTitle = (customTitle?.trim()?.takeIf { it.isNotBlank() } ?: detected.title)
        val ext = detected.extension.lowercase().ifBlank {
            if (detected.mediaType == MediaType.AUDIO) "mp3" else "mp4"
        }
        val uniqueFileName = makeUniqueFileName(FormatUtils.sanitizeFileName(cleanTitle, ext))
        val targetFile = File(downloadsDir, uniqueFileName)

        val entity = DownloadItemEntity(
            title = cleanTitle,
            fileName = uniqueFileName,
            sourceUrl = detected.url,
            pageUrl = detected.pageUrl,
            mimeType = detected.mimeType,
            mediaType = detected.mediaType.name,
            formatExtension = ext,
            totalBytes = detected.contentLengthBytes,
            downloadedBytes = 0L,
            status = DownloadStatus.QUEUED.name,
            localPath = targetFile.absolutePath,
            muxAudioUrl = detected.muxAudioUrl
        )

        val id = downloadDao.insert(entity)
        startDownloadJob(id)
        return Result.success(id)
    }

    fun startDownloadJob(id: Long) {
        if (activeJobs[id]?.isActive == true) return
        val job = scope.launch {
            executeDownload(id)
        }
        activeJobs[id] = job
    }

    fun pauseDownload(id: Long) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            downloadDao.updateStatus(id, DownloadStatus.PAUSED.name)
        }
    }

    fun resumeDownload(id: Long) {
        startDownloadJob(id)
    }

    fun cancelDownload(id: Long) {
        activeJobs.remove(id)?.cancel()
        progressWatermarks.remove(id)
        scope.launch {
            val item = downloadDao.getById(id)
            if (item != null) {
                runCatching { File(item.localPath).delete() }
                runCatching { File(item.thumbnailPath).delete() }
            }
            downloadDao.deleteById(id)
        }
    }

    suspend fun renameDownload(id: Long, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotBlank()) {
            downloadDao.updateTitle(id, trimmed)
        }
    }

    suspend fun deleteDownload(item: DownloadItemEntity) = withContext(Dispatchers.IO) {
        activeJobs.remove(item.id)?.cancel()
        progressWatermarks.remove(item.id)
        if (item.localPath.isNotBlank()) {
            runCatching { File(item.localPath).delete() }
        }
        if (item.thumbnailPath.isNotBlank()) {
            runCatching { File(item.thumbnailPath).delete() }
        }
        if (item.mediaStoreUri.isNotBlank()) {
            runCatching {
                context.contentResolver.delete(Uri.parse(item.mediaStoreUri), null, null)
            }
        }
        downloadDao.deleteById(item.id)
    }

    suspend fun setVaultStatus(item: DownloadItemEntity, vaulted: Boolean) = withContext(Dispatchers.IO) {
        if (vaulted) {
            if (item.mediaStoreUri.isNotBlank()) {
                runCatching {
                    context.contentResolver.delete(Uri.parse(item.mediaStoreUri), null, null)
                }
            }
            downloadDao.updateVaultStatus(item.id, true, "")
        } else {
            val prefs = preferencesRepository.preferences.first()
            val localFile = File(item.localPath)
            val exported = if (prefs.saveToGalleryEnabled && localFile.exists()) {
                exportToMediaStore(localFile, localFile.name, item.mimeType, item.parsedMediaType)
            } else {
                ""
            }
            downloadDao.updateVaultStatus(item.id, false, exported)
        }
    }

    suspend fun extractAudioFromLocalVideo(item: DownloadItemEntity): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(item.localPath)
            require(sourceFile.exists() && sourceFile.length() > 0L) { "Source video file missing." }
            val m4aTitle = "${item.title} (Audio)"
            val extracted = extractAudioTrack(sourceFile, m4aTitle)
                ?: error("No playable audio track found in this video.")
            val (outAudioFile, outExt, outMime) = extracted
            val finalBytes = outAudioFile.length()
            val (durationMs, _) = extractMetadata(outAudioFile, MediaType.AUDIO)
            val prefs = preferencesRepository.preferences.first()
            val exportedUri = if (prefs.saveToGalleryEnabled && !item.isVaulted) {
                exportToMediaStore(outAudioFile, outAudioFile.name, outMime, MediaType.AUDIO)
            } else {
                ""
            }
            val audioEntity = DownloadItemEntity(
                title = m4aTitle,
                fileName = outAudioFile.name,
                sourceUrl = item.sourceUrl,
                pageUrl = item.pageUrl,
                mimeType = outMime,
                mediaType = MediaType.AUDIO.name,
                formatExtension = outExt,
                totalBytes = finalBytes,
                downloadedBytes = finalBytes,
                status = DownloadStatus.COMPLETED.name,
                localPath = outAudioFile.absolutePath,
                mediaStoreUri = exportedUri,
                durationMs = durationMs,
                isVaulted = item.isVaulted
            )
            downloadDao.insert(audioEntity)
        }
    }

    suspend fun importFromUri(uri: Uri, typeHint: MediaType? = null): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "imported_${System.currentTimeMillis()}"
            var sizeBytes = -1L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val mimeType = resolver.getType(uri) ?: "video/mp4"
            val ext = displayName.substringAfterLast('.', "").lowercase().ifBlank {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                    ?: if (typeHint == MediaType.AUDIO || mimeType.startsWith("audio/")) "mp3" else "mp4"
            }

            val mediaType = when {
                typeHint != null -> typeHint
                mimeType.startsWith("audio/") || ext in MediaSniffer.AUDIO_EXTENSIONS -> MediaType.AUDIO
                else -> MediaType.VIDEO
            }

            val uniqueFileName = makeUniqueFileName(FormatUtils.sanitizeFileName(displayName, ext))
            val destFile = File(downloadsDir, uniqueFileName)

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 131072)
                }
            } ?: error("Unable to read selected file")

            val actualBytes = destFile.length().takeIf { it > 0L } ?: sizeBytes
            val (durationMs, thumbPath) = extractMetadata(destFile, mediaType)

            val entity = DownloadItemEntity(
                title = displayName.substringBeforeLast('.').ifBlank { displayName },
                fileName = uniqueFileName,
                sourceUrl = uri.toString(),
                mimeType = mimeType,
                mediaType = mediaType.name,
                formatExtension = ext,
                totalBytes = actualBytes,
                downloadedBytes = actualBytes,
                status = DownloadStatus.COMPLETED.name,
                localPath = destFile.absolutePath,
                thumbnailPath = thumbPath,
                durationMs = durationMs
            )
            downloadDao.insert(entity)
        }
    }

    fun getPlayableUri(item: DownloadItemEntity): Uri {
        val localFile = File(item.localPath)
        if (item.localPath.isNotBlank() && localFile.exists()) {
            return Uri.fromFile(localFile)
        }
        if (item.mediaStoreUri.isNotBlank()) {
            return Uri.parse(item.mediaStoreUri)
        }
        return Uri.parse(item.sourceUrl)
    }

    fun createShareIntent(item: DownloadItemEntity): Intent? {
        val file = File(item.localPath)
        val shareUri: Uri = when {
            file.exists() -> FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            item.mediaStoreUri.isNotBlank() -> Uri.parse(item.mediaStoreUri)
            else -> return null
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank {
                if (item.parsedMediaType == MediaType.AUDIO) "audio/*" else "video/*"
            }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share ${item.title}")
    }

    fun createOpenWithIntent(item: DownloadItemEntity): Intent? {
        val file = File(item.localPath)
        val uri: Uri = when {
            file.exists() -> FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            item.mediaStoreUri.isNotBlank() -> Uri.parse(item.mediaStoreUri)
            else -> return null
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                uri,
                item.mimeType.ifBlank {
                    if (item.parsedMediaType == MediaType.AUDIO) "audio/*" else "video/*"
                }
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, "Open with")
    }

    fun calculateStorageUsedBytes(): Long {
        val downloadsSize = downloadsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val thumbsSize = thumbsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return downloadsSize + thumbsSize
    }

    fun clearThumbnailAndTempCache(): Long {
        var cleared = 0L
        context.cacheDir.walkTopDown().filter { it.isFile }.forEach {
            val len = it.length()
            if (it.delete()) cleared += len
        }
        return cleared
    }

    private suspend fun executeDownload(id: Long) {
        val item = downloadDao.getById(id) ?: return
        val prefs = preferencesRepository.preferences.first()
        val targetFile = File(item.localPath.ifBlank { File(downloadsDir, item.fileName).absolutePath })
        targetFile.parentFile?.mkdirs()

        val existingBytes = if (targetFile.exists()) targetFile.length() else 0L
        val bufferSize = if (prefs.fastModeEnabled) 262144 else 65536

        try {
            val isBlockedUrl = if (item.muxAudioUrl.isNotBlank()) {
                MediaSniffer.hasUmpOrControlParams(item.sourceUrl) ||
                    MediaSniffer.hasUmpOrControlParams(item.muxAudioUrl)
            } else {
                MediaSniffer.isUnplayableChunkOrControlUrl(item.sourceUrl)
            }
            if (isBlockedUrl) {
                downloadDao.updateStatus(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = "Encrypted UMP/chunked stream cannot be downloaded directly."
                )
                return
            }
            val seedDownloaded = maxOf(existingBytes, item.downloadedBytes)
            val initFrac = if (item.totalBytes > 0L && seedDownloaded > 0L) {
                (seedDownloaded.toDouble() / item.totalBytes.toDouble()).coerceIn(0.0, 0.99)
            } else {
                0.0
            }
            progressWatermarks[id] = ProgressWatermark(
                maxDownloaded = seedDownloaded,
                stableTotal = item.totalBytes,
                maxFraction = initFrac
            )
            val (shownDown, shownTotal) = updateProgressMonotonic(
                id = id,
                rawDownloaded = seedDownloaded,
                rawTotal = item.totalBytes,
                speedBytesPerSec = 0L
            )
            DownloadForegroundService.startOrUpdate(
                context = context,
                title = "Downloading ${item.title}",
                subtitle = "Connecting to media stream…",
                progressPercent = if (shownTotal > 0L) ((shownDown * 100L) / shownTotal).toInt().coerceIn(0, 99) else -1
            )

            // Dual-track HD video + M4A audio muxing (for 1080p / 720p Full HD streams)
            if (item.muxAudioUrl.isNotBlank() && item.parsedMediaType == MediaType.VIDEO) {
                val (muxedOk, muxError) = downloadAndMuxAdaptivePair(
                    id = id,
                    item = item,
                    targetFile = targetFile,
                    bufferSize = bufferSize,
                    saveToGallery = prefs.saveToGalleryEnabled
                )
                if (muxedOk) return

                val rescuedOk = if (item.pageUrl.startsWith("http")) {
                    rescueVideoDownload(
                        id = id,
                        item = item,
                        targetFile = targetFile,
                        bufferSize = bufferSize,
                        saveToGallery = prefs.saveToGalleryEnabled,
                        priorError = muxError
                    )
                } else {
                    false
                }
                if (!rescuedOk) {
                    downloadDao.updateStatus(
                        id = id,
                        status = DownloadStatus.FAILED.name,
                        errorMessage = muxError ?: "Could not download or merge Full HD video and audio tracks."
                    )
                    DownloadForegroundService.showCompletedNotification(context, item.title, "Failed", success = false)
                }
                return
            }

            val sendReferer = MediaSniffer.shouldSendReferer(item.sourceUrl)
            val ua = MediaSniffer.userAgentForUrl(item.sourceUrl)
            val effectiveRef = MediaSniffer.effectiveRefererForUrl(item.sourceUrl, item.pageUrl)
            val cookies = if (sendReferer) MediaSniffer.cookiesForUrl(item.sourceUrl, effectiveRef) else null

            // For googlevideo progressive/adaptive streams (non-HLS/non-DASH), use resilient continuous+range downloader
            if (item.sourceUrl.contains("videoplayback", ignoreCase = true) &&
                !item.formatExtension.equals("m3u8", ignoreCase = true) &&
                !item.formatExtension.equals("mpd", ignoreCase = true)
            ) {
                val (streamOk, streamErr) = downloadStreamResilient(
                    id = id,
                    url = item.sourceUrl,
                    pageUrl = effectiveRef,
                    targetFile = targetFile,
                    knownTotalBytes = item.totalBytes,
                    initialOffset = existingBytes,
                    bufferSize = bufferSize,
                    notificationTitle = item.title
                )
                if (streamOk) {
                    finalizeDownloadedFile(id, item, targetFile, item.mimeType, prefs.saveToGalleryEnabled)
                    return
                }
                if (item.pageUrl.startsWith("http")) {
                    val rescued = if (item.parsedMediaType == MediaType.AUDIO) {
                        rescueAudioDownload(id, item, targetFile, bufferSize, prefs.saveToGalleryEnabled)
                    } else {
                        rescueVideoDownload(
                            id = id,
                            item = item,
                            targetFile = targetFile,
                            bufferSize = bufferSize,
                            saveToGallery = prefs.saveToGalleryEnabled,
                            priorError = streamErr
                        )
                    }
                    if (rescued) return
                }
                downloadDao.updateStatus(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = streamErr ?: "Stream download failed."
                )
                DownloadForegroundService.showCompletedNotification(context, item.title, "Failed", success = false)
                return
            }

            val requestBuilder = Request.Builder()
                .url(item.sourceUrl)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
            if (sendReferer && effectiveRef.isNotBlank()) {
                requestBuilder.header("Referer", effectiveRef)
            }
            if (!cookies.isNullOrBlank()) {
                requestBuilder.header("Cookie", cookies)
            }
            if (existingBytes > 0L && item.totalBytes > existingBytes) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            var pendingFailureReason: String? = null
            var shouldTryAltAndRescue = false
            var completedDirect = false

            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    pendingFailureReason = "HTTP ${response.code}: ${response.message}"
                    if (response.code in setOf(400, 401, 403, 405, 406, 410, 416, 429, 503)) {
                        shouldTryAltAndRescue = true
                    }
                    return@use
                }

                val isPartial = response.code == 206
                val body = response.body ?: run {
                    pendingFailureReason = "Empty response body"
                    shouldTryAltAndRescue = true
                    return@use
                }

                val contentLength = body.contentLength()
                val totalBytes = when {
                    isPartial && contentLength > 0L -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    item.totalBytes > 0L -> item.totalBytes
                    else -> -1L
                }

                val append = isPartial && existingBytes > 0L
                var downloaded = if (append) existingBytes else 0L

                val responseMime = response.header("Content-Type")?.substringBefore(';')?.lowercase().orEmpty()
                if (responseMime.contains("text/html") ||
                    responseMime.contains("application/xhtml") ||
                    responseMime.contains("application/json") ||
                    responseMime.contains("text/plain") ||
                    responseMime.contains("yt-ump") ||
                    responseMime.startsWith("image/")
                ) {
                    pendingFailureReason = "Link returned $responseMime instead of a playable audio/video file."
                    shouldTryAltAndRescue = true
                    return@use
                }

                val isHlsPlaylist = item.formatExtension.equals("m3u8", ignoreCase = true) ||
                    responseMime.contains("mpegurl")
                val isDashManifest = item.formatExtension.equals("mpd", ignoreCase = true) ||
                    responseMime.contains("dash+xml")

                if (!isHlsPlaylist && !isDashManifest && totalBytes in 0L until 4096L) {
                    pendingFailureReason = "Invalid media size ($totalBytes B). No playable audio or video stream returned."
                    shouldTryAltAndRescue = true
                    return@use
                }

                if (isHlsPlaylist) {
                    val playlistText = body.string()
                    handleHlsPlaylistDownload(
                        id = id,
                        item = item,
                        playlistUrl = response.request.url.toString(),
                        playlistText = playlistText,
                        targetFile = targetFile,
                        bufferSize = bufferSize,
                        saveToGallery = prefs.saveToGalleryEnabled
                    )
                    completedDirect = true
                    return@use
                }

                if (isDashManifest) {
                    val mpdText = body.string()
                    val dashOk = downloadDashManifest(
                        id = id,
                        item = item,
                        mpdUrl = response.request.url.toString(),
                        mpdText = mpdText,
                        targetFile = targetFile,
                        bufferSize = bufferSize,
                        saveToGallery = prefs.saveToGalleryEnabled
                    )
                    if (!dashOk) {
                        runCatching { targetFile.delete() }
                    }
                    completedDirect = true
                    return@use
                }

                val resolvedMime = if (responseMime.isNotBlank() &&
                    responseMime != "application/octet-stream" &&
                    responseMime != "application/force-download" &&
                    responseMime != "binary/octet-stream"
                ) {
                    responseMime
                } else {
                    item.mimeType
                }

                var rejectedMagic = false
                body.byteStream().use { input ->
                    FileOutputStream(targetFile, append).use { output ->
                        val buffer = ByteArray(bufferSize)
                        var lastReportTime = System.currentTimeMillis()
                        var lastNotifyTime = 0L
                        var bytesSinceLastReport = 0L
                        var checkedMagic = append

                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break

                            if (!checkedMagic && downloaded == 0L && read > 0) {
                                checkedMagic = true
                                val headText = String(buffer, 0, minOf(read, 128), Charsets.UTF_8).trimStart().lowercase()
                                if (headText.startsWith("<!doctype") ||
                                    headText.startsWith("<html") ||
                                    headText.startsWith("<?xml") ||
                                    headText.startsWith("{")
                                ) {
                                    rejectedMagic = true
                                    break
                                }
                            }

                            output.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceLastReport += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTime
                            if (elapsedMs >= 350L) {
                                val speed = (bytesSinceLastReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                                val (reportedDown, reportedTotal) = updateProgressMonotonic(
                                    id = id,
                                    rawDownloaded = downloaded,
                                    rawTotal = totalBytes,
                                    speedBytesPerSec = speed
                                )
                                if (now - lastNotifyTime >= 1200L) {
                                    val pct = if (reportedTotal > 0L) ((reportedDown * 100L) / reportedTotal).toInt().coerceIn(0, 99) else -1
                                    DownloadForegroundService.startOrUpdate(
                                        context = context,
                                        title = item.title,
                                        subtitle = "${FormatUtils.formatBytes(reportedDown)} • ${FormatUtils.formatSpeed(speed)}",
                                        progressPercent = pct
                                    )
                                    lastNotifyTime = now
                                }
                                lastReportTime = now
                                bytesSinceLastReport = 0L
                            }
                        }
                        output.flush()
                    }
                }

                if (rejectedMagic) {
                    runCatching { targetFile.delete() }
                    pendingFailureReason = "Link returned non-media text/webpage instead of a real audio/video file."
                    shouldTryAltAndRescue = true
                    return@use
                }

                finalizeDownloadedFile(id, item, targetFile, resolvedMime, prefs.saveToGalleryEnabled)
                completedDirect = true
            }

            if (completedDirect) return

            if (shouldTryAltAndRescue) {
                val rangeOk = downloadInRangeChunks(
                    id = id,
                    url = item.sourceUrl,
                    pageUrl = item.pageUrl,
                    targetFile = targetFile,
                    knownTotalBytes = item.totalBytes,
                    initialOffset = existingBytes,
                    bufferSize = bufferSize,
                    notificationTitle = item.title
                )
                if (rangeOk) {
                    finalizeDownloadedFile(id, item, targetFile, item.mimeType, prefs.saveToGalleryEnabled)
                    return
                }
                when (downloadWithAlternativeHeaders(id, item, targetFile, bufferSize, prefs.saveToGalleryEnabled)) {
                    AltHeaderOutcome.DOWNLOADED_FILE -> {
                        finalizeDownloadedFile(id, item, targetFile, item.mimeType, prefs.saveToGalleryEnabled)
                        return
                    }
                    AltHeaderOutcome.HANDLED_PLAYLIST -> return
                    AltHeaderOutcome.FAILED -> Unit
                }
                if (item.pageUrl.startsWith("http")) {
                    val rescued = if (item.parsedMediaType == MediaType.AUDIO) {
                        rescueAudioDownload(id, item, targetFile, bufferSize, prefs.saveToGalleryEnabled)
                    } else {
                        rescueVideoDownload(
                            id = id,
                            item = item,
                            targetFile = targetFile,
                            bufferSize = bufferSize,
                            saveToGallery = prefs.saveToGalleryEnabled,
                            priorError = pendingFailureReason
                        )
                    }
                    if (rescued) return
                }
            }

            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = pendingFailureReason ?: "Download failed."
            )
            DownloadForegroundService.showCompletedNotification(context, item.title, "Failed", success = false)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = e.localizedMessage ?: "Download failed"
            )
            DownloadForegroundService.showCompletedNotification(context, item.title, "Failed", success = false)
        } finally {
            progressWatermarks.remove(id)
            activeJobs.remove(id)
            if (activeJobs.isEmpty()) {
                DownloadForegroundService.stop(context)
            }
        }
    }

    private suspend fun finalizeDownloadedFile(
        id: Long,
        item: DownloadItemEntity,
        targetFile: File,
        resolvedMime: String,
        saveToGallery: Boolean
    ) {
        var finalFile = targetFile
        var finalMime = resolvedMime
        var finalExt = item.formatExtension.lowercase()

        var finalBytes = finalFile.length()
        if (finalBytes < 4096L) {
            runCatching { finalFile.delete() }
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Downloaded data too small ($finalBytes B) — not a valid audio/video file."
            )
            return
        }

        // Verify downloaded file isn't actually an HTML/JSON error page saved to disk
        val looksLikeTextPage = runCatching {
            val head = ByteArray(128)
            val count = finalFile.inputStream().use { it.read(head) }
            if (count > 0) {
                val txt = String(head, 0, count, Charsets.UTF_8).trimStart().lowercase()
                txt.startsWith("<!doctype") || txt.startsWith("<html") || txt.startsWith("{")
            } else {
                false
            }
        }.getOrDefault(false)
        if (looksLikeTextPage) {
            runCatching { finalFile.delete() }
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Downloaded content was an HTML/JSON error response instead of media."
            )
            return
        }

        var trackInspection = inspectMediaTracks(finalFile)
        val isIsoMp4Family = finalExt in setOf("mp4", "m4a", "m4v", "3gp", "mp3")
        if (isIsoMp4Family && trackInspection.trackCount == 0 && trackInspection.durationMs <= 0L && finalBytes < 16_384L) {
            runCatching { finalFile.delete() }
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Downloaded file has no playable audio or video tracks."
            )
            return
        }

        // If user requested AUDIO and downloaded file contains a video track (e.g. Audio-from-Video extraction),
        // extract the genuine AAC/Opus audio track into a clean .m4a/.weba file and remove the video stream.
        if (item.parsedMediaType == MediaType.AUDIO && trackInspection.hasVideo && trackInspection.hasAudio) {
            val extracted = extractAudioTrack(finalFile, finalFile.nameWithoutExtension)
            if (extracted != null) {
                val (audioFile, audioExt, audioMime) = extracted
                if (finalFile != audioFile) runCatching { finalFile.delete() }
                finalFile = audioFile
                finalMime = audioMime
                finalExt = audioExt
                finalBytes = finalFile.length()
                trackInspection = inspectMediaTracks(finalFile)
            }
        }

        val resolvedMediaType = when {
            finalExt in MediaSniffer.AUDIO_EXTENSIONS -> MediaType.AUDIO
            trackInspection.hasAudio && !trackInspection.hasVideo -> MediaType.AUDIO
            trackInspection.hasVideo -> MediaType.VIDEO
            else -> item.parsedMediaType
        }

        val (durationMs, thumbPath) = extractMetadata(finalFile, resolvedMediaType)
        val finalDuration = if (durationMs > 0L) durationMs else trackInspection.durationMs
        val exportedUri = if (saveToGallery) {
            exportToMediaStore(finalFile, finalFile.name, finalMime, resolvedMediaType)
        } else {
            ""
        }

        val completedItem = (downloadDao.getById(id) ?: item).copy(
            fileName = finalFile.name,
            formatExtension = finalExt,
            mimeType = finalMime,
            mediaType = resolvedMediaType.name,
            totalBytes = finalBytes,
            downloadedBytes = finalBytes,
            speedBytesPerSec = 0L,
            status = DownloadStatus.COMPLETED.name,
            localPath = finalFile.absolutePath,
            mediaStoreUri = exportedUri,
            thumbnailPath = thumbPath,
            durationMs = finalDuration,
            errorMessage = ""
        )
        downloadDao.update(completedItem)
        DownloadForegroundService.showCompletedNotification(
            context = context,
            title = completedItem.title,
            sizeLabel = FormatUtils.formatBytes(finalBytes),
            success = true
        )
    }

    private suspend fun downloadAndMuxAdaptivePair(
        id: Long,
        item: DownloadItemEntity,
        targetFile: File,
        bufferSize: Int,
        saveToGallery: Boolean
    ): Pair<Boolean, String?> {
        val isWebm = item.formatExtension.equals("webm", ignoreCase = true) ||
            item.mimeType.contains("webm", ignoreCase = true)
        val tempVideo = File(context.cacheDir, "mux_video_${id}_${System.currentTimeMillis()}.${if (isWebm) "webm" else "mp4"}")
        val tempAudio = File(context.cacheDir, "mux_audio_${id}_${System.currentTimeMillis()}.${if (isWebm) "weba" else "m4a"}")
        return try {
            val (videoOk, videoErr) = downloadStreamResilient(
                id = id,
                url = item.sourceUrl,
                pageUrl = item.pageUrl,
                targetFile = tempVideo,
                knownTotalBytes = -1L,
                initialOffset = 0L,
                bufferSize = bufferSize,
                progressOffsetBytes = 0L,
                combinedTotalBytes = item.totalBytes,
                notificationTitle = item.title
            )
            if (!videoOk) return false to (videoErr ?: "Video track download interrupted.")

            val videoBytes = tempVideo.length()
            val expectedCombined = maxOf(item.totalBytes, videoBytes + 512_000L)
            DownloadForegroundService.startOrUpdate(
                context = context,
                title = "Downloading ${item.title}",
                subtitle = "Fetching HD audio track…",
                progressPercent = 90
            )
            val (audioOk, audioErr) = downloadStreamResilient(
                id = id,
                url = item.muxAudioUrl,
                pageUrl = item.pageUrl,
                targetFile = tempAudio,
                knownTotalBytes = -1L,
                initialOffset = 0L,
                bufferSize = bufferSize,
                progressOffsetBytes = videoBytes,
                combinedTotalBytes = expectedCombined,
                notificationTitle = item.title
            )
            if (!audioOk) return false to (audioErr ?: "Audio track download failed.")

            DownloadForegroundService.startOrUpdate(
                context = context,
                title = "Merging ${item.title}",
                subtitle = "Combining video + audio tracks…",
                progressPercent = 96
            )
            val (muxedOk, muxError) = muxVideoAndAudioToMp4(tempVideo, tempAudio, targetFile, isWebm = isWebm)
            if (!muxedOk || targetFile.length() < 4096L) {
                runCatching { targetFile.delete() }
                return false to (muxError ?: "Muxer failed to combine video and audio tracks.")
            }
            val outMime = if (isWebm) "video/webm" else "video/mp4"
            finalizeDownloadedFile(id, item, targetFile, outMime, saveToGallery)
            true to null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Adaptive mux download failed.")
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
        }
    }

    private fun muxVideoAndAudioToMp4(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        isWebm: Boolean = false
    ): Pair<Boolean, String?> {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var videoTrackSrc = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    videoTrackSrc = i
                    videoFormat = fmt
                    break
                }
            }

            var audioTrackSrc = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    audioTrackSrc = i
                    audioFormat = fmt
                    break
                }
            }

            if (videoTrackSrc == -1 || videoFormat == null || audioTrackSrc == -1 || audioFormat == null) {
                return false to "Muxer: missing playable video or audio track."
            }

            videoExtractor.selectTrack(videoTrackSrc)
            audioExtractor.selectTrack(audioTrackSrc)

            val videoMaxInput = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                0
            }
            val audioMaxInput = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                0
            }
            val videoBuffer = ByteBuffer.allocate(maxOf(videoMaxInput, 3 * 1024 * 1024))
            val audioBuffer = ByteBuffer.allocate(maxOf(audioMaxInput, 512 * 1024))

            val outputFormat = if (isWebm) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            muxer = MediaMuxer(outputFile.absolutePath, outputFormat)
            val muxVideoTrack = muxer.addTrack(videoFormat)
            val muxAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var needVideo = true
            var needAudio = true
            var videoSize = -1
            var audioSize = -1
            var videoPts = 0L
            var audioPts = 0L
            var videoFlags = 0
            var audioFlags = 0

            while (true) {
                if (needVideo) {
                    videoBuffer.clear()
                    videoSize = videoExtractor.readSampleData(videoBuffer, 0)
                    if (videoSize >= 0) {
                        videoPts = videoExtractor.sampleTime.coerceAtLeast(0L)
                        videoFlags = if ((videoExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                    }
                    needVideo = false
                }
                if (needAudio) {
                    audioBuffer.clear()
                    audioSize = audioExtractor.readSampleData(audioBuffer, 0)
                    if (audioSize >= 0) {
                        audioPts = audioExtractor.sampleTime.coerceAtLeast(0L)
                        audioFlags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                    }
                    needAudio = false
                }

                val hasVideo = videoSize >= 0
                val hasAudio = audioSize >= 0
                if (!hasVideo && !hasAudio) break

                val writeVideo = hasVideo && (!hasAudio || videoPts <= audioPts)
                if (writeVideo) {
                    bufferInfo.offset = 0
                    bufferInfo.size = videoSize
                    bufferInfo.presentationTimeUs = videoPts
                    bufferInfo.flags = videoFlags
                    muxer.writeSampleData(muxVideoTrack, videoBuffer, bufferInfo)
                    videoExtractor.advance()
                    needVideo = true
                } else {
                    bufferInfo.offset = 0
                    bufferInfo.size = audioSize
                    bufferInfo.presentationTimeUs = audioPts
                    bufferInfo.flags = audioFlags
                    muxer.writeSampleData(muxAudioTrack, audioBuffer, bufferInfo)
                    audioExtractor.advance()
                    needAudio = true
                }
            }

            muxer.stop()
            val ok = outputFile.length() >= 4096L
            ok to if (ok) null else "Muxed output file is empty."
        } catch (e: Exception) {
            runCatching { outputFile.delete() }
            false to "Muxer: ${e.localizedMessage ?: e::class.java.simpleName}"
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    /**
     * Resilient stream downloader for large HD / 2K / 4K files:
     * 1. Attempts continuous single-stream GET (resuming seamlessly with open-ended Range on drops),
     *    which avoids CDN 403 cutoffs caused by repeated small Range chunk requests around 14 MB.
     * 2. If server rejects continuous GET with 403/416, automatically hands off from current byte
     *    offset to [downloadInRangeChunks] (which also supports YouTube's native &range= query param).
     */
    private suspend fun downloadStreamResilient(
        id: Long,
        url: String,
        pageUrl: String,
        targetFile: File,
        knownTotalBytes: Long,
        initialOffset: Long,
        bufferSize: Int,
        progressOffsetBytes: Long = 0L,
        combinedTotalBytes: Long = -1L,
        notificationTitle: String = ""
    ): Pair<Boolean, String?> {
        val ua = MediaSniffer.userAgentForUrl(url)
        val effectiveRef = MediaSniffer.effectiveRefererForUrl(url, pageUrl)
        val cookies = MediaSniffer.cookiesForUrl(url, effectiveRef)
        val sendReferer = MediaSniffer.shouldSendReferer(url)
        val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

        var offset = initialOffset.coerceAtLeast(0L)
        var total = knownTotalBytes
        var lastError: String? = null
        var needRangeFallback = false
        val buffer = ByteArray(bufferSize)
        var lastReportTime = System.currentTimeMillis()
        var lastNotifyTime = 0L
        var bytesSinceLastReport = 0L

        for (attempt in 1..3) {
            coroutineContext.ensureActive()
            if (total > 0L && offset >= total) break

            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", if (attempt == 3) desktopUa else ua)
                .header("Accept", "*/*")
                .apply {
                    if (offset > 0L) header("Range", "bytes=$offset-")
                    if (attempt == 1 && sendReferer && effectiveRef.isNotBlank()) header("Referer", effectiveRef)
                    if (attempt == 1 && !cookies.isNullOrBlank()) header("Cookie", cookies)
                }
                .build()

            var completedCleanly = false
            try {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        lastError = "HTTP ${resp.code}: ${resp.message}"
                        if (resp.code == 416 && offset > 0L) {
                            offset = 0L
                        }
                        if (resp.code in setOf(403, 416, 429) && (url.contains("videoplayback", ignoreCase = true) || attempt >= 2)) {
                            needRangeFallback = true
                        }
                        return@use
                    }
                    val isResume206 = resp.code == 206 && offset > 0L
                    if (resp.code == 200 && offset > 0L) {
                        // Server ignored resume Range; restart file write cleanly while UI watermark stays monotonic
                        offset = 0L
                    }
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.lowercase().orEmpty()
                    if (mime.contains("html") || mime.contains("json") || mime.contains("yt-ump") || mime.contains("text/plain")) {
                        lastError = "Stream returned $mime instead of media."
                        return@use
                    }
                    val rangeTotal = resp.header("Content-Range")
                        ?.let { Regex("/(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
                    val headerLen = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (rangeTotal != null && rangeTotal > 0L) {
                        total = rangeTotal
                    } else if (resp.code == 200 && headerLen > 0L && offset == 0L) {
                        total = headerLen
                    }

                    val bodyStream = resp.body?.byteStream() ?: run {
                        lastError = "Empty stream body"
                        return@use
                    }
                    FileOutputStream(targetFile, isResume206).use { output ->
                        var checkedMagic = isResume206
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = bodyStream.read(buffer)
                            if (read == -1) break
                            if (!checkedMagic && offset == 0L && read > 0) {
                                checkedMagic = true
                                val headText = String(buffer, 0, minOf(read, 128), Charsets.UTF_8).trimStart().lowercase()
                                if (headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                                    headText.startsWith("<?xml") || headText.startsWith("{")
                                ) {
                                    lastError = "Link returned webpage text instead of media."
                                    return@use
                                }
                            }
                            output.write(buffer, 0, read)
                            offset += read
                            bytesSinceLastReport += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTime
                            if (elapsedMs >= 350L) {
                                val speed = (bytesSinceLastReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                                val rawDown = progressOffsetBytes + offset
                                val rawTotal = if (combinedTotalBytes > 0L) {
                                    maxOf(combinedTotalBytes, rawDown)
                                } else {
                                    total
                                }
                                val (reportedDown, reportedTotal) = updateProgressMonotonic(
                                    id = id,
                                    rawDownloaded = rawDown,
                                    rawTotal = rawTotal,
                                    speedBytesPerSec = speed
                                )
                                if (notificationTitle.isNotBlank() && now - lastNotifyTime >= 1200L) {
                                    val pct = if (reportedTotal > 0L) ((reportedDown * 100L) / reportedTotal).toInt().coerceIn(0, 99) else -1
                                    DownloadForegroundService.startOrUpdate(
                                        context = context,
                                        title = notificationTitle,
                                        subtitle = "${FormatUtils.formatBytes(reportedDown)} • ${FormatUtils.formatSpeed(speed)}",
                                        progressPercent = pct
                                    )
                                    lastNotifyTime = now
                                }
                                lastReportTime = now
                                bytesSinceLastReport = 0L
                            }
                        }
                        output.flush()
                    }
                    if (total <= 0L || offset >= total) {
                        completedCleanly = true
                    } else {
                        lastError = "Connection closed early at ${FormatUtils.formatBytes(offset)}"
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: e::class.java.simpleName
            }

            if (completedCleanly && targetFile.length() >= 4096L) {
                return true to null
            }
            if (needRangeFallback) break
            if (attempt < 3) delay(attempt * 700L)
        }

        // Fall back seamlessly from current offset to bounded/query-param Range chunks
        var rangeErr: String? = null
        val rangeOk = downloadInRangeChunks(
            id = id,
            url = url,
            pageUrl = effectiveRef,
            targetFile = targetFile,
            knownTotalBytes = total,
            initialOffset = offset,
            bufferSize = bufferSize,
            progressOffsetBytes = progressOffsetBytes,
            combinedTotalBytes = combinedTotalBytes,
            notificationTitle = notificationTitle,
            onFailureReason = { rangeErr = it }
        )
        return if (rangeOk) true to null else false to (rangeErr ?: lastError)
    }

    private fun appendRangeQueryParam(url: String, startByte: Long, endByte: Long, reqNum: Int): String {
        val base = url
            .replace(Regex("([?&])(range|rn)=[^&]*"), "$1")
            .replace("?&", "?")
            .replace("&&", "&")
            .trimEnd('&', '?')
        val sep = if ('?' in base) '&' else '?'
        return "$base${sep}range=$startByte-$endByte&rn=$reqNum"
    }

    private suspend fun downloadInRangeChunks(
        id: Long,
        url: String,
        pageUrl: String,
        targetFile: File,
        knownTotalBytes: Long,
        initialOffset: Long,
        bufferSize: Int,
        progressOffsetBytes: Long = 0L,
        combinedTotalBytes: Long = -1L,
        notificationTitle: String = "",
        onFailureReason: ((String) -> Unit)? = null
    ): Boolean {
        val ua = MediaSniffer.userAgentForUrl(url)
        val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        val effectiveRef = MediaSniffer.effectiveRefererForUrl(url, pageUrl)
        val cookies = MediaSniffer.cookiesForUrl(url, effectiveRef)
        val sendReferer = MediaSniffer.shouldSendReferer(url)

        val isVideoPlayback = url.contains("videoplayback", ignoreCase = true)
        var chunkSize = if (isVideoPlayback) 2_097_152L else 4_194_304L
        var useQueryRange = isVideoPlayback
        var reqCounter = 0
        var offset = initialOffset.coerceAtLeast(0L)
        var total = knownTotalBytes
        var lastReportTime = System.currentTimeMillis()
        var lastNotifyTime = 0L
        var bytesSinceLastReport = 0L
        val buffer = ByteArray(bufferSize)

        return try {
            FileOutputStream(targetFile, offset > 0L).use { output ->
                while (true) {
                    coroutineContext.ensureActive()
                    if (total > 0L && offset >= total) break

                    var chunkSucceeded = false
                    var finishedStream = false
                    var lastChunkErr = ""

                    for (attempt in 1..4) {
                        coroutineContext.ensureActive()
                        val endByte = if (total > 0L) {
                            minOf(offset + chunkSize - 1L, total - 1L)
                        } else {
                            offset + chunkSize - 1L
                        }
                        if (total > 0L && offset >= total) {
                            chunkSucceeded = true
                            break
                        }

                        val targetUrl = if (useQueryRange && isVideoPlayback) {
                            appendRangeQueryParam(url, offset, endByte, reqCounter++)
                        } else {
                            url
                        }

                        val chunkReq = Request.Builder()
                            .url(targetUrl)
                            .get()
                            .header("User-Agent", if (attempt >= 3) desktopUa else ua)
                            .header("Accept", "*/*")
                            .apply {
                                if (!useQueryRange) {
                                    header("Range", "bytes=$offset-$endByte")
                                }
                                if (sendReferer && effectiveRef.isNotBlank() && attempt <= 2) header("Referer", effectiveRef)
                                if (!cookies.isNullOrBlank() && attempt == 1) header("Cookie", cookies)
                            }
                            .build()

                        var chunkBytesRead = 0L
                        var retryableHttp = false

                        try {
                            okHttpClient.newCall(chunkReq).execute().use { resp ->
                                if (!resp.isSuccessful && resp.code != 206) {
                                    lastChunkErr = "HTTP ${resp.code}: ${resp.message}"
                                    if (resp.code in setOf(403, 413, 416, 429, 500, 502, 503, 504)) {
                                        if (resp.code == 403 && isVideoPlayback) {
                                            useQueryRange = !useQueryRange
                                        }
                                        if (resp.code in setOf(403, 413, 416) && chunkSize > 524_288L) {
                                            chunkSize = 524_288L
                                        }
                                        retryableHttp = true
                                    }
                                    return@use
                                }
                                val mime = resp.header("Content-Type")?.substringBefore(';')?.lowercase().orEmpty()
                                if (mime.contains("html") || mime.contains("json") || mime.contains("yt-ump") || mime.contains("text/plain")) {
                                    lastChunkErr = "Stream returned $mime instead of media."
                                    return@use
                                }
                                val rangeTotal = resp.header("Content-Range")
                                    ?.let { Regex("/(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
                                val headerLen = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                                if (resp.code == 200 && !useQueryRange && offset > 0L) {
                                    lastChunkErr = "Server returned full stream (HTTP 200) instead of partial range."
                                    return@use
                                }
                                if (rangeTotal != null && rangeTotal > 0L) {
                                    total = rangeTotal
                                } else if (resp.code == 200 && !useQueryRange && headerLen > 0L && offset == 0L) {
                                    total = headerLen
                                    finishedStream = true
                                }

                                val stream = resp.body?.byteStream()
                                if (stream == null) {
                                    lastChunkErr = "Empty stream body"
                                    retryableHttp = true
                                    return@use
                                }
                                var checkedMagic = offset > 0L
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val read = stream.read(buffer)
                                    if (read == -1) break
                                    if (!checkedMagic && offset == 0L && read > 0) {
                                        checkedMagic = true
                                        val headText = String(buffer, 0, minOf(read, 128), Charsets.UTF_8).trimStart().lowercase()
                                        if (headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                                            headText.startsWith("<?xml") || headText.startsWith("{")
                                        ) {
                                            lastChunkErr = "Link returned webpage text instead of media."
                                            return@use
                                        }
                                    }
                                    output.write(buffer, 0, read)
                                    offset += read
                                    chunkBytesRead += read
                                    bytesSinceLastReport += read

                                    val now = System.currentTimeMillis()
                                    val elapsedMs = now - lastReportTime
                                    if (elapsedMs >= 350L) {
                                        val speed = (bytesSinceLastReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                                        val rawDown = progressOffsetBytes + offset
                                        val rawTotal = if (combinedTotalBytes > 0L) {
                                            maxOf(combinedTotalBytes, rawDown)
                                        } else {
                                            total
                                        }
                                        val (reportedDown, reportedTotal) = updateProgressMonotonic(
                                            id = id,
                                            rawDownloaded = rawDown,
                                            rawTotal = rawTotal,
                                            speedBytesPerSec = speed
                                        )
                                        if (notificationTitle.isNotBlank() && now - lastNotifyTime >= 1200L) {
                                            val pct = if (reportedTotal > 0L) ((reportedDown * 100L) / reportedTotal).toInt().coerceIn(0, 99) else -1
                                            DownloadForegroundService.startOrUpdate(
                                                context = context,
                                                title = notificationTitle,
                                                subtitle = "${FormatUtils.formatBytes(reportedDown)} • ${FormatUtils.formatSpeed(speed)}",
                                                progressPercent = pct
                                            )
                                            lastNotifyTime = now
                                        }
                                        lastReportTime = now
                                        bytesSinceLastReport = 0L
                                    }
                                }

                                chunkSucceeded = true
                                if (!finishedStream && total <= 0L && chunkBytesRead < chunkSize) {
                                    finishedStream = true
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            lastChunkErr = e.localizedMessage ?: e::class.java.simpleName
                            retryableHttp = true
                        }

                        if (chunkSucceeded) break
                        if (!retryableHttp && lastChunkErr.isNotBlank()) break
                        if (attempt < 4) {
                            delay(attempt * 600L)
                        }
                    }

                    if (!chunkSucceeded) {
                        if (lastChunkErr.isNotBlank()) onFailureReason?.invoke(lastChunkErr)
                        return false
                    }
                    if (finishedStream) break
                    if (total > 0L && offset >= total) break
                }
                output.flush()
            }
            targetFile.length() >= 4096L
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            onFailureReason?.invoke(e.localizedMessage ?: e::class.java.simpleName)
            false
        }
    }

    private enum class AltHeaderOutcome {
        FAILED,
        DOWNLOADED_FILE,
        HANDLED_PLAYLIST
    }

    private suspend fun handleHlsPlaylistDownload(
        id: Long,
        item: DownloadItemEntity,
        playlistUrl: String,
        playlistText: String,
        targetFile: File,
        bufferSize: Int,
        saveToGallery: Boolean
    ) {
        val isAudioHls = item.parsedMediaType == MediaType.AUDIO
        val tempHlsFile = File(context.cacheDir, "hls_${id}_${System.currentTimeMillis()}.tmp")
        val hlsRes = downloadHlsPlaylist(
            id = id,
            playlistUrl = playlistUrl,
            playlistText = playlistText,
            referer = item.pageUrl,
            targetFile = tempHlsFile,
            bufferSize = bufferSize,
            notificationTitle = item.title,
            preferSeparateAudioMux = !isAudioHls
        )
        if (hlsRes.totalBytes < 4096L) {
            runCatching { tempHlsFile.delete() }
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Unable to download HLS media segments (encrypted or empty stream)."
            )
            return
        }
        val hlsExt = when {
            isAudioHls && hlsRes.isFmp4 -> "m4a"
            isAudioHls -> "aac"
            hlsRes.isFmp4 -> "mp4"
            else -> "ts"
        }
        val hlsMime = when (hlsExt) {
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "mp4" -> "video/mp4"
            else -> "video/mp2t"
        }
        val hlsFileName = item.fileName.substringBeforeLast('.') + ".$hlsExt"
        val hlsFile = File(downloadsDir, makeUniqueFileName(hlsFileName))
        if (!tempHlsFile.renameTo(hlsFile)) {
            tempHlsFile.copyTo(hlsFile, overwrite = true)
            runCatching { tempHlsFile.delete() }
        }
        runCatching { if (targetFile.exists() && targetFile != hlsFile) targetFile.delete() }
        val updated = (downloadDao.getById(id) ?: item).copy(
            fileName = hlsFile.name,
            formatExtension = hlsExt,
            mimeType = hlsMime,
            localPath = hlsFile.absolutePath
        )
        downloadDao.update(updated)
        finalizeDownloadedFile(id, updated, hlsFile, hlsMime, saveToGallery)
    }

    private suspend fun downloadWithAlternativeHeaders(
        id: Long,
        item: DownloadItemEntity,
        targetFile: File,
        bufferSize: Int,
        saveToGallery: Boolean
    ): AltHeaderOutcome {
        val hostRef = runCatching {
            val u = URI(item.sourceUrl)
            "${u.scheme}://${u.host}/"
        }.getOrDefault("")
        val effectiveRef = MediaSniffer.effectiveRefererForUrl(item.sourceUrl, item.pageUrl)
        val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        val mobileUa = MediaSniffer.userAgentForUrl(item.sourceUrl)
        val profiles = listOf(
            // Profile 1: Fresh GET with page/platform Referer and no Cookie/Origin
            Request.Builder().url(item.sourceUrl).get()
                .header("User-Agent", mobileUa)
                .header("Accept", "*/*")
                .apply { if (effectiveRef.isNotBlank()) header("Referer", effectiveRef) }
                .build(),
            // Profile 2: Host Referer only
            Request.Builder().url(item.sourceUrl).get()
                .header("User-Agent", mobileUa)
                .header("Accept", "*/*")
                .apply { if (hostRef.isNotBlank()) header("Referer", hostRef) }
                .build(),
            // Profile 3: Desktop Chrome UA without Referer/Cookie
            Request.Builder().url(item.sourceUrl).get()
                .header("User-Agent", desktopUa)
                .header("Accept", "*/*")
                .build()
        )

        val buffer = ByteArray(bufferSize)
        for (req in profiles) {
            coroutineContext.ensureActive()
            val outcome = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) return@use AltHeaderOutcome.FAILED
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.lowercase().orEmpty()
                    if (mime.contains("html") || mime.contains("json") || mime.contains("text/plain") || mime.contains("yt-ump")) {
                        return@use AltHeaderOutcome.FAILED
                    }
                    if (item.formatExtension.equals("m3u8", ignoreCase = true) || mime.contains("mpegurl")) {
                        val playlistText = resp.body?.string().orEmpty()
                        if (playlistText.isNotBlank()) {
                            handleHlsPlaylistDownload(
                                id = id,
                                item = item,
                                playlistUrl = resp.request.url.toString(),
                                playlistText = playlistText,
                                targetFile = targetFile,
                                bufferSize = bufferSize,
                                saveToGallery = saveToGallery
                            )
                            return@use AltHeaderOutcome.HANDLED_PLAYLIST
                        }
                        return@use AltHeaderOutcome.FAILED
                    }
                    if (item.formatExtension.equals("mpd", ignoreCase = true) || mime.contains("dash+xml")) {
                        val mpdText = resp.body?.string().orEmpty()
                        if (mpdText.isNotBlank() && downloadDashManifest(
                                id = id,
                                item = item,
                                mpdUrl = resp.request.url.toString(),
                                mpdText = mpdText,
                                targetFile = targetFile,
                                bufferSize = bufferSize,
                                saveToGallery = saveToGallery
                            )
                        ) {
                            return@use AltHeaderOutcome.HANDLED_PLAYLIST
                        }
                        return@use AltHeaderOutcome.FAILED
                    }
                    val total = resp.body?.contentLength()?.takeIf { it > 0L } ?: item.totalBytes
                    val stream = resp.body?.byteStream() ?: return@use AltHeaderOutcome.FAILED
                    var downloaded = 0L
                    var lastReportTime = System.currentTimeMillis()
                    var bytesSinceLastReport = 0L
                    FileOutputStream(targetFile, false).use { output ->
                        var checkedMagic = false
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = stream.read(buffer)
                            if (read == -1) break
                            if (!checkedMagic && read > 0) {
                                checkedMagic = true
                                val headText = String(buffer, 0, minOf(read, 128), Charsets.UTF_8).trimStart().lowercase()
                                if (headText.startsWith("<!doctype") || headText.startsWith("<html") || headText.startsWith("{")) {
                                    return@use AltHeaderOutcome.FAILED
                                }
                            }
                            output.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceLastReport += read
                            val now = System.currentTimeMillis()
                            val elapsed = now - lastReportTime
                            if (elapsed >= 350L) {
                                val speed = (bytesSinceLastReport * 1000L) / elapsed.coerceAtLeast(1L)
                                updateProgressMonotonic(
                                    id = id,
                                    rawDownloaded = downloaded,
                                    rawTotal = total,
                                    speedBytesPerSec = speed
                                )
                                lastReportTime = now
                                bytesSinceLastReport = 0L
                            }
                        }
                        output.flush()
                    }
                    if (targetFile.length() >= 4096L) AltHeaderOutcome.DOWNLOADED_FILE else AltHeaderOutcome.FAILED
                }
            }.getOrDefault(AltHeaderOutcome.FAILED)
            if (outcome != AltHeaderOutcome.FAILED) return outcome
        }
        return AltHeaderOutcome.FAILED
    }

    private suspend fun rescueVideoDownload(
        id: Long,
        item: DownloadItemEntity,
        targetFile: File,
        bufferSize: Int,
        saveToGallery: Boolean,
        priorError: String? = null
    ): Boolean {
        DownloadForegroundService.startOrUpdate(
            context = context,
            title = "Retrying ${item.title}",
            subtitle = "Switching to backup HD mirror…",
            progressPercent = -1
        )
        val resolution = MediaSniffer.resolveUrlForDownload(okHttpClient, item.pageUrl, MediaType.VIDEO)
        val candidates = when (resolution) {
            is UrlResolutionResult.DirectMedia -> listOf(resolution.media)
            is UrlResolutionResult.ExtractedFromPage -> resolution.items
            is UrlResolutionResult.Error -> emptyList()
        }.filter { it.mediaType == MediaType.VIDEO }

        if (candidates.isEmpty()) return false

        val isMuxerCrash = priorError?.startsWith("Muxer:") == true
        val failedClient = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
            .find(item.sourceUrl)?.groupValues?.getOrNull(1).orEmpty()

        // 1. If prior attempt failed due to HTTP/403/network error, try a fresh adaptive muxed candidate
        // preferring a DIFFERENT YouTube client tag first (e.g., IOS or ANDROID when ANDROID_VR failed)
        if (!isMuxerCrash) {
            val muxedCandidates = candidates.filter {
                it.muxAudioUrl.isNotBlank() && !it.extension.equals("m3u8", ignoreCase = true)
            }
            val orderedMuxed = muxedCandidates.sortedBy { candidate ->
                val candClient = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
                    .find(candidate.url)?.groupValues?.getOrNull(1).orEmpty()
                if (failedClient.isNotBlank() && candClient.equals(failedClient, ignoreCase = true)) 1 else 0
            }
            for (freshMuxed in orderedMuxed.take(2)) {
                runCatching { targetFile.delete() }
                val ext = freshMuxed.extension.ifBlank { "mp4" }
                val rescueTarget = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, ext)))
                val updatedMuxed = (downloadDao.getById(id) ?: item).copy(
                    sourceUrl = freshMuxed.url,
                    muxAudioUrl = freshMuxed.muxAudioUrl,
                    formatExtension = ext,
                    mimeType = freshMuxed.mimeType,
                    fileName = rescueTarget.name,
                    localPath = rescueTarget.absolutePath
                )
                downloadDao.update(updatedMuxed)
                val (ok, _) = downloadAndMuxAdaptivePair(id, updatedMuxed, rescueTarget, bufferSize, saveToGallery)
                if (ok) return true
                runCatching { rescueTarget.delete() }
            }
        }

        // 2. Fallback to progressive muxed MP4 (e.g., 720p itag=22 / 360p itag=18) — single-file MP4 with audio
        val progressiveVideos = candidates.filter {
            it.muxAudioUrl.isBlank() && !it.extension.equals("m3u8", ignoreCase = true)
        }
        for (progMedia in progressiveVideos) {
            runCatching { targetFile.delete() }
            val ext = progMedia.extension.ifBlank { "mp4" }
            val rescuedFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, ext)))
            val (ok, _) = downloadStreamResilient(
                id = id,
                url = progMedia.url,
                pageUrl = item.pageUrl,
                targetFile = rescuedFile,
                knownTotalBytes = progMedia.contentLengthBytes,
                initialOffset = 0L,
                bufferSize = bufferSize,
                notificationTitle = item.title
            )
            if (ok) {
                val updated = (downloadDao.getById(id) ?: item).copy(
                    sourceUrl = progMedia.url,
                    muxAudioUrl = "",
                    formatExtension = ext,
                    mimeType = progMedia.mimeType,
                    fileName = rescuedFile.name,
                    localPath = rescuedFile.absolutePath
                )
                downloadDao.update(updated)
                finalizeDownloadedFile(id, updated, rescuedFile, progMedia.mimeType, saveToGallery)
                return true
            } else {
                runCatching { rescuedFile.delete() }
            }
        }

        // 3. Fallback to HLS (.m3u8) segmented playlist (never hits single-file 14MB 403 cutoff)
        val hlsCandidates = candidates.filter { it.extension.equals("m3u8", ignoreCase = true) }
        for (hlsCandidate in hlsCandidates) {
            val playlistText = fetchHlsPlaylistText(hlsCandidate.url, item.pageUrl)
            if (playlistText.isNotBlank()) {
                val tempFile = File(context.cacheDir, "rescue_hls_${id}_${System.currentTimeMillis()}.tmp")
                val hlsRes = downloadHlsPlaylist(
                    id = id,
                    playlistUrl = hlsCandidate.url,
                    playlistText = playlistText,
                    referer = item.pageUrl,
                    targetFile = tempFile,
                    bufferSize = bufferSize,
                    notificationTitle = item.title,
                    preferSeparateAudioMux = true
                )
                if (hlsRes.totalBytes >= 4096L) {
                    val outExt = if (hlsRes.isFmp4) "mp4" else "ts"
                    val outMime = if (hlsRes.isFmp4) "video/mp4" else "video/mp2t"
                    val outFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, outExt)))
                    if (!tempFile.renameTo(outFile)) {
                        tempFile.copyTo(outFile, overwrite = true)
                        runCatching { tempFile.delete() }
                    }
                    runCatching { targetFile.delete() }
                    val updated = (downloadDao.getById(id) ?: item).copy(
                        sourceUrl = hlsCandidate.url,
                        muxAudioUrl = "",
                        formatExtension = outExt,
                        mimeType = outMime,
                        fileName = outFile.name,
                        localPath = outFile.absolutePath
                    )
                    downloadDao.update(updated)
                    finalizeDownloadedFile(id, updated, outFile, outMime, saveToGallery)
                    return true
                } else {
                    runCatching { tempFile.delete() }
                }
            }
        }

        return false
    }

    private suspend fun rescueAudioDownload(
        id: Long,
        item: DownloadItemEntity,
        targetFile: File,
        bufferSize: Int,
        saveToGallery: Boolean
    ): Boolean {
        DownloadForegroundService.startOrUpdate(
            context = context,
            title = "Retrying ${item.title}",
            subtitle = "Switching to backup audio stream…",
            progressPercent = -1
        )
        val resolution = MediaSniffer.resolveUrlForDownload(okHttpClient, item.pageUrl, MediaType.AUDIO)
        val candidates = when (resolution) {
            is UrlResolutionResult.DirectMedia -> listOf(resolution.media)
            is UrlResolutionResult.ExtractedFromPage -> resolution.items
            is UrlResolutionResult.Error -> emptyList()
        }
        if (candidates.isEmpty()) return false

        val failedClient = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
            .find(item.sourceUrl)?.groupValues?.getOrNull(1).orEmpty()

        // 1. Try fresh direct audio streams first (preferring M4A/MP3/AAC and a DIFFERENT YouTube client from the failed one)
        val directAudioCandidates = candidates.filter {
            it.mediaType == MediaType.AUDIO &&
                !it.extractAudioFromVideo &&
                !it.extension.equals("m3u8", ignoreCase = true)
        }.sortedWith(
            compareBy<DetectedMedia> { candidate ->
                val candClient = Regex("[?&]c=([^&]+)", RegexOption.IGNORE_CASE)
                    .find(candidate.url)?.groupValues?.getOrNull(1).orEmpty()
                if (failedClient.isNotBlank() && candClient.equals(failedClient, ignoreCase = true)) 1 else 0
            }.thenBy { candidate ->
                when (candidate.extension.lowercase()) {
                    "m4a", "mp3", "aac" -> 0
                    else -> 1
                }
            }
        )
        for (audioMedia in directAudioCandidates) {
            runCatching { targetFile.delete() }
            val ext = audioMedia.extension.ifBlank { "m4a" }
            val rescuedFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, ext)))
            val (ok, _) = downloadStreamResilient(
                id = id,
                url = audioMedia.url,
                pageUrl = item.pageUrl,
                targetFile = rescuedFile,
                knownTotalBytes = audioMedia.contentLengthBytes,
                initialOffset = 0L,
                bufferSize = bufferSize,
                notificationTitle = item.title
            )
            if (ok) {
                val updated = (downloadDao.getById(id) ?: item).copy(
                    sourceUrl = audioMedia.url,
                    formatExtension = ext,
                    mimeType = audioMedia.mimeType,
                    fileName = rescuedFile.name,
                    localPath = rescuedFile.absolutePath
                )
                downloadDao.update(updated)
                finalizeDownloadedFile(id, updated, rescuedFile, audioMedia.mimeType, saveToGallery)
                return true
            } else {
                runCatching { rescuedFile.delete() }
            }
        }

        // 2. Fallback to HLS Audio (.m3u8) segmented playlist (never hits single-file 403 cutoff)
        val hlsAudioCandidates = candidates.filter {
            it.mediaType == MediaType.AUDIO && it.extension.equals("m3u8", ignoreCase = true)
        }
        for (hlsAudio in hlsAudioCandidates) {
            val playlistText = fetchHlsPlaylistText(hlsAudio.url, item.pageUrl)
            if (playlistText.isNotBlank()) {
                val tempHls = File(context.cacheDir, "rescue_audio_hls_${id}_${System.currentTimeMillis()}.m4a")
                val hlsRes = downloadHlsPlaylist(
                    id = id,
                    playlistUrl = hlsAudio.url,
                    playlistText = playlistText,
                    referer = item.pageUrl,
                    targetFile = tempHls,
                    bufferSize = bufferSize,
                    notificationTitle = item.title
                )
                if (hlsRes.totalBytes >= 4096L) {
                    val outExt = if (hlsRes.isFmp4) "m4a" else "aac"
                    val outMime = if (hlsRes.isFmp4) "audio/mp4" else "audio/aac"
                    val rescuedFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, outExt)))
                    if (!tempHls.renameTo(rescuedFile)) {
                        tempHls.copyTo(rescuedFile, overwrite = true)
                        runCatching { tempHls.delete() }
                    }
                    runCatching { targetFile.delete() }
                    val updated = (downloadDao.getById(id) ?: item).copy(
                        sourceUrl = hlsAudio.url,
                        formatExtension = outExt,
                        mimeType = outMime,
                        fileName = rescuedFile.name,
                        localPath = rescuedFile.absolutePath
                    )
                    downloadDao.update(updated)
                    finalizeDownloadedFile(id, updated, rescuedFile, outMime, saveToGallery)
                    return true
                } else {
                    runCatching { tempHls.delete() }
                }
            }
        }

        // 3. Fallback: download single-file progressive muxed video (e.g., 360p MP4 itag=18 with muxAudioUrl.isBlank())
        // Sorted smallest-first so audio extraction completes quickly without hitting silent adaptive video-only tracks!
        val muxedVideos = candidates.filter {
            it.mediaType == MediaType.VIDEO &&
                it.muxAudioUrl.isBlank() &&
                !it.extension.equals("m3u8", ignoreCase = true) &&
                !it.extension.equals("mpd", ignoreCase = true)
        }.sortedBy { it.contentLengthBytes.takeIf { sz -> sz > 0L } ?: Long.MAX_VALUE }
        for (muxedVideo in muxedVideos.take(4)) {
            val vidExt = muxedVideo.extension.ifBlank { "mp4" }
            val tempVideo = File(context.cacheDir, "audio_extract_${id}_${System.currentTimeMillis()}.$vidExt")
            try {
                val (videoOk, _) = downloadStreamResilient(
                    id = id,
                    url = muxedVideo.url,
                    pageUrl = item.pageUrl,
                    targetFile = tempVideo,
                    knownTotalBytes = muxedVideo.contentLengthBytes,
                    initialOffset = 0L,
                    bufferSize = bufferSize,
                    notificationTitle = item.title
                )
                if (videoOk) {
                    val extracted = extractAudioTrack(tempVideo, item.title)
                    if (extracted != null) {
                        val (audioFile, audioExt, audioMime) = extracted
                        runCatching { targetFile.delete() }
                        val updated = (downloadDao.getById(id) ?: item).copy(
                            sourceUrl = muxedVideo.url,
                            formatExtension = audioExt,
                            mimeType = audioMime,
                            fileName = audioFile.name,
                            localPath = audioFile.absolutePath
                        )
                        downloadDao.update(updated)
                        finalizeDownloadedFile(id, updated, audioFile, audioMime, saveToGallery)
                        return true
                    }
                }
            } finally {
                runCatching { tempVideo.delete() }
            }
        }

        // 4. Final audio fallback: download HLS Video (.m3u8) with a valid media extension and extract clean AAC/Opus audio
        val hlsVideos = candidates.filter {
            it.mediaType == MediaType.VIDEO && it.extension.equals("m3u8", ignoreCase = true)
        }
        for (hlsVideo in hlsVideos) {
            val playlistText = fetchHlsPlaylistText(hlsVideo.url, item.pageUrl)
            if (playlistText.isBlank()) continue
            val tempHlsBase = File(context.cacheDir, "audio_hls_vid_${id}_${System.currentTimeMillis()}.ts")
            try {
                val hlsRes = downloadHlsPlaylist(
                    id = id,
                    playlistUrl = hlsVideo.url,
                    playlistText = playlistText,
                    referer = item.pageUrl,
                    targetFile = tempHlsBase,
                    bufferSize = bufferSize,
                    notificationTitle = item.title
                )
                if (hlsRes.totalBytes >= 4096L) {
                    val containerFile = if (hlsRes.isFmp4) {
                        File(context.cacheDir, "audio_hls_vid_${id}_${System.currentTimeMillis()}.mp4").also {
                            if (!tempHlsBase.renameTo(it)) tempHlsBase.copyTo(it, overwrite = true)
                        }
                    } else {
                        tempHlsBase
                    }
                    try {
                        val extracted = extractAudioTrack(containerFile, item.title)
                        if (extracted != null) {
                            val (audioFile, audioExt, audioMime) = extracted
                            runCatching { targetFile.delete() }
                            val updated = (downloadDao.getById(id) ?: item).copy(
                                sourceUrl = hlsVideo.url,
                                formatExtension = audioExt,
                                mimeType = audioMime,
                                fileName = audioFile.name,
                                localPath = audioFile.absolutePath
                            )
                            downloadDao.update(updated)
                            finalizeDownloadedFile(id, updated, audioFile, audioMime, saveToGallery)
                            return true
                        }
                    } finally {
                        if (containerFile != tempHlsBase) runCatching { containerFile.delete() }
                    }
                }
            } finally {
                runCatching { tempHlsBase.delete() }
            }
        }

        return false
    }

    private fun extractAudioTrack(sourceVideo: File, baseTitle: String): Triple<File, String, String>? {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var outFile: File? = null
        return try {
            extractor.setDataSource(sourceVideo.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            var audioMime = ""
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    audioMime = mime
                    break
                }
            }
            if (audioTrackIndex == -1 || audioFormat == null) return null

            val isWebmAudio = audioMime.contains("opus") || audioMime.contains("vorbis")
            val outExt = if (isWebmAudio) "weba" else "m4a"
            val outMime = if (isWebmAudio) "audio/webm" else "audio/mp4"
            val outFmt = if (isWebmAudio) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            val destFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(baseTitle, outExt)))
            outFile = destFile

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(destFile.absolutePath, outFmt)
            val muxTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val maxInput = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(131072)
            } else {
                262144
            }
            val byteBuffer = ByteBuffer.allocate(maxInput)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = extractor.readSampleData(byteBuffer, 0)
                if (sampleSize < 0) break
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxTrackIndex, byteBuffer, bufferInfo)
                extractor.advance()
            }
            muxer.stop()
            if (destFile.length() >= 4096L) {
                Triple(destFile, outExt, outMime)
            } else {
                runCatching { destFile.delete() }
                null
            }
        } catch (_: Exception) {
            runCatching { outFile?.delete() }
            null
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private data class HlsDownloadResult(
        val totalBytes: Long,
        val isFmp4: Boolean
    )

    private fun fetchHlsPlaylistText(url: String, referer: String): String {
        val ua = MediaSniffer.userAgentForUrl(url)
        val sendRef = MediaSniffer.shouldSendReferer(url)
        val cookies = if (sendRef) MediaSniffer.cookiesForUrl(url, referer) else null
        val reqs = listOf(
            Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .apply {
                    if (sendRef && referer.isNotBlank()) header("Referer", referer)
                    if (!cookies.isNullOrBlank()) header("Cookie", cookies)
                }
                .build(),
            Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .build()
        )
        for (req in reqs) {
            val txt = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (txt.isNotBlank()) return txt
        }
        return ""
    }

    private suspend fun downloadHlsPlaylist(
        id: Long,
        playlistUrl: String,
        playlistText: String,
        referer: String,
        targetFile: File,
        bufferSize: Int,
        notificationTitle: String = "",
        preferSeparateAudioMux: Boolean = false
    ): HlsDownloadResult {
        var activeUrl = playlistUrl
        var activeText = playlistText
        var pairedAudioPlaylistUrl: String? = null

        // Resolve master playlist to highest-bandwidth variant media playlist (+ matched separate AUDIO rendition if present)
        if (activeText.contains("#EXT-X-STREAM-INF")) {
            val lines = activeText.lines()
            val audioGroupUrls = mutableMapOf<String, String>()
            val masterBase = runCatching { URI(activeUrl) }.getOrNull()
            lines.forEach { rawLine ->
                val line = rawLine.trim()
                if (line.startsWith("#EXT-X-MEDIA:") && line.contains("TYPE=AUDIO", ignoreCase = true)) {
                    val groupId = Regex("GROUP-ID=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    val audioUri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    if (!groupId.isNullOrBlank() && !audioUri.isNullOrBlank()) {
                        val resolved = masterBase?.resolve(audioUri)?.toString() ?: audioUri
                        val isDefault = line.contains("DEFAULT=YES", ignoreCase = true)
                        if (!audioGroupUrls.containsKey(groupId) || isDefault) {
                            audioGroupUrls[groupId] = resolved
                        }
                    }
                }
            }

            var bestBandwidth = -1L
            var bestVariantPath: String? = null
            var bestAudioGroupId: String? = null
            for (i in lines.indices) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val audioGroup = Regex("AUDIO=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    val nextUrl = lines.drop(i + 1).firstOrNull {
                        val t = it.trim()
                        t.isNotBlank() && !t.startsWith("#")
                    }?.trim()
                    if (!nextUrl.isNullOrBlank() && bw >= bestBandwidth) {
                        bestBandwidth = bw
                        bestVariantPath = nextUrl
                        bestAudioGroupId = audioGroup
                    }
                }
            }
            val chosen = bestVariantPath ?: return HlsDownloadResult(-1L, false)
            if (preferSeparateAudioMux && !bestAudioGroupId.isNullOrBlank()) {
                pairedAudioPlaylistUrl = audioGroupUrls[bestAudioGroupId]
            }
            activeUrl = masterBase?.resolve(chosen)?.toString() ?: chosen
            activeText = fetchHlsPlaylistText(activeUrl, referer)
            if (activeText.isBlank()) return HlsDownloadResult(-1L, false)
        }

        // If master HLS has separate audio rendition (common on YouTube IOS), download video & audio and mux cleanly
        if (preferSeparateAudioMux && !pairedAudioPlaylistUrl.isNullOrBlank()) {
            val audioPlaylistText = fetchHlsPlaylistText(pairedAudioPlaylistUrl, referer)
            if (audioPlaylistText.isNotBlank()) {
                val tempVid = File(context.cacheDir, "hls_vid_${id}_${System.currentTimeMillis()}.tmp")
                val tempAud = File(context.cacheDir, "hls_aud_${id}_${System.currentTimeMillis()}.tmp")
                try {
                    val vidRes = downloadHlsMediaSegments(
                        id = id,
                        mediaPlaylistUrl = activeUrl,
                        mediaPlaylistText = activeText,
                        referer = referer,
                        targetFile = tempVid,
                        notificationTitle = notificationTitle
                    )
                    if (vidRes.totalBytes >= 4096L) {
                        val audRes = downloadHlsMediaSegments(
                            id = id,
                            mediaPlaylistUrl = pairedAudioPlaylistUrl,
                            mediaPlaylistText = audioPlaylistText,
                            referer = referer,
                            targetFile = tempAud,
                            notificationTitle = notificationTitle
                        )
                        if (audRes.totalBytes >= 4096L) {
                            val (muxOk, _) = muxVideoAndAudioToMp4(tempVid, tempAud, targetFile, isWebm = false)
                            if (muxOk && targetFile.length() >= 4096L) {
                                return HlsDownloadResult(targetFile.length(), isFmp4 = true)
                            }
                        }
                        // Fallback if muxing fails (e.g. raw TS segments): preserve video stream rather than failing
                        if (!tempVid.renameTo(targetFile)) {
                            tempVid.copyTo(targetFile, overwrite = true)
                        }
                        return HlsDownloadResult(targetFile.length(), vidRes.isFmp4)
                    }
                } finally {
                    runCatching { tempVid.delete() }
                    runCatching { tempAud.delete() }
                }
            }
        }

        return downloadHlsMediaSegments(
            id = id,
            mediaPlaylistUrl = activeUrl,
            mediaPlaylistText = activeText,
            referer = referer,
            targetFile = targetFile,
            notificationTitle = notificationTitle
        )
    }

    private suspend fun downloadHlsMediaSegments(
        id: Long,
        mediaPlaylistUrl: String,
        mediaPlaylistText: String,
        referer: String,
        targetFile: File,
        notificationTitle: String = ""
    ): HlsDownloadResult {
        // Reject encrypted HLS streams that require external DRM/AES keys
        val hasEncryptedKey = mediaPlaylistText.lines().any { line ->
            val trimmed = line.trim()
            trimmed.startsWith("#EXT-X-KEY") && !trimmed.contains("METHOD=NONE", ignoreCase = true)
        }
        if (hasEncryptedKey) return HlsDownloadResult(-1L, false)

        val baseUri = runCatching { URI(mediaPlaylistUrl) }.getOrNull()
        val segments = mutableListOf<String>()
        var isFmp4 = false
        mediaPlaylistText.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-MAP:")) {
                isFmp4 = true
                val mapUri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                if (!mapUri.isNullOrBlank()) {
                    val resolved = baseUri?.resolve(mapUri)?.toString() ?: mapUri
                    segments.add(resolved)
                }
            } else if (line.isNotBlank() && !line.startsWith("#")) {
                val resolved = baseUri?.resolve(line)?.toString() ?: line
                segments.add(resolved)
            }
        }
        if (segments.isEmpty()) return HlsDownloadResult(-1L, isFmp4)

        var totalDownloaded = 0L
        var lastReportTime = System.currentTimeMillis()
        var lastNotifyTime = 0L
        var bytesSinceLastReport = 0L

        FileOutputStream(targetFile).use { output ->
            segments.forEachIndexed { index, segUrl ->
                coroutineContext.ensureActive()
                val segUa = MediaSniffer.userAgentForUrl(segUrl)
                val sendSegReferer = MediaSniffer.shouldSendReferer(segUrl)
                val segCookies = if (sendSegReferer) MediaSniffer.cookiesForUrl(segUrl, referer) else null

                var segDone = false
                var segErr: Throwable? = null
                for (attempt in 1..3) {
                    coroutineContext.ensureActive()
                    val segReq = Request.Builder()
                        .url(segUrl)
                        .header("User-Agent", segUa)
                        .apply {
                            if (sendSegReferer && referer.isNotBlank() && attempt <= 2) header("Referer", referer)
                            if (!segCookies.isNullOrBlank() && attempt <= 2) header("Cookie", segCookies)
                        }
                        .build()
                    val res = runCatching {
                        okHttpClient.newCall(segReq).execute().use { segResp ->
                            if (!segResp.isSuccessful) {
                                error("Segment HTTP ${segResp.code}")
                            }
                            val segBytes = segResp.body?.bytes() ?: ByteArray(0)
                            output.write(segBytes)
                            totalDownloaded += segBytes.size
                            bytesSinceLastReport += segBytes.size

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTime
                            if (elapsedMs >= 350L || index == segments.lastIndex) {
                                val speed = if (elapsedMs > 0L) (bytesSinceLastReport * 1000L) / elapsedMs else 0L
                                val estimatedTotal = (totalDownloaded * segments.size) / (index + 1).coerceAtLeast(1)
                                val (reportedDown, reportedTotal) = updateProgressMonotonic(
                                    id = id,
                                    rawDownloaded = totalDownloaded,
                                    rawTotal = estimatedTotal,
                                    speedBytesPerSec = speed,
                                    isSegmentEstimate = true
                                )
                                if (notificationTitle.isNotBlank() && now - lastNotifyTime >= 1200L) {
                                    val pct = if (reportedTotal > 0L) {
                                        ((reportedDown * 100L) / reportedTotal).toInt().coerceIn(0, 99)
                                    } else {
                                        (((index + 1) * 100) / segments.size.coerceAtLeast(1)).coerceIn(0, 99)
                                    }
                                    DownloadForegroundService.startOrUpdate(
                                        context = context,
                                        title = notificationTitle,
                                        subtitle = "${FormatUtils.formatBytes(reportedDown)} • ${FormatUtils.formatSpeed(speed)}",
                                        progressPercent = pct
                                    )
                                    lastNotifyTime = now
                                }
                                lastReportTime = now
                                bytesSinceLastReport = 0L
                            }
                        }
                    }
                    if (res.isSuccess) {
                        segDone = true
                        break
                    } else {
                        segErr = res.exceptionOrNull()
                        if (segErr is CancellationException) throw segErr
                        if (attempt < 3) delay(attempt * 500L)
                    }
                }
                if (!segDone) {
                    throw (segErr ?: IllegalStateException("Segment download failed"))
                }
            }
            output.flush()
        }
        return HlsDownloadResult(totalDownloaded, isFmp4)
    }

    private suspend fun downloadDashManifest(
        id: Long,
        item: DownloadItemEntity,
        mpdUrl: String,
        mpdText: String,
        targetFile: File,
        bufferSize: Int,
        saveToGallery: Boolean
    ): Boolean {
        if (mpdText.contains("<ContentProtection", ignoreCase = true) &&
            (mpdText.contains("cenc", ignoreCase = true) || mpdText.contains("widevine", ignoreCase = true) || mpdText.contains("playready", ignoreCase = true))
        ) {
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = "This DASH stream is DRM-protected and cannot be downloaded."
            )
            return false
        }

        val baseUri = runCatching { URI(mpdUrl) }.getOrNull()
        val mpdBaseUrl = Regex("<BaseURL[^>]*>([^<]+)</BaseURL>", RegexOption.IGNORE_CASE)
            .findAll(mpdText)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .map { raw -> baseUri?.resolve(raw)?.toString() ?: raw }
            .toList()

        if (mpdBaseUrl.isNotEmpty()) {
            val videoOrAudioUrl = mpdBaseUrl.first()
            val outExt = when {
                item.parsedMediaType == MediaType.AUDIO -> "m4a"
                videoOrAudioUrl.contains(".webm", ignoreCase = true) -> "webm"
                else -> "mp4"
            }
            val outMime = if (outExt == "m4a") "audio/mp4" else if (outExt == "webm") "video/webm" else "video/mp4"
            val outFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, outExt)))
            val (ok, err) = downloadStreamResilient(
                id = id,
                url = videoOrAudioUrl,
                pageUrl = item.pageUrl.ifBlank { mpdUrl },
                targetFile = outFile,
                knownTotalBytes = -1L,
                initialOffset = 0L,
                bufferSize = bufferSize,
                notificationTitle = item.title
            )
            if (ok) {
                runCatching { if (targetFile.exists() && targetFile != outFile) targetFile.delete() }
                val updated = (downloadDao.getById(id) ?: item).copy(
                    sourceUrl = videoOrAudioUrl,
                    formatExtension = outExt,
                    mimeType = outMime,
                    fileName = outFile.name,
                    localPath = outFile.absolutePath
                )
                downloadDao.update(updated)
                finalizeDownloadedFile(id, updated, outFile, outMime, saveToGallery)
                return true
            } else {
                runCatching { outFile.delete() }
                downloadDao.updateStatus(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = err ?: "Unable to download DASH stream."
                )
                return false
            }
        }

        // SegmentList fallback (<Initialization sourceURL="..."/> + <SegmentURL media="..."/>)
        val initUrl = Regex("<Initialization[^>]+sourceURL=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(mpdText)?.groupValues?.getOrNull(1)
            ?.let { baseUri?.resolve(it)?.toString() ?: it }
        val segUrls = Regex("<SegmentURL[^>]+media=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .findAll(mpdText)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .map { baseUri?.resolve(it)?.toString() ?: it }
            .toList()

        val allSegments = buildList {
            if (!initUrl.isNullOrBlank()) add(initUrl)
            addAll(segUrls)
        }
        if (allSegments.isEmpty()) {
            downloadDao.updateStatus(
                id = id,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Unsupported or live DASH MPD manifest without downloadable segments."
            )
            return false
        }

        val outExt = if (item.parsedMediaType == MediaType.AUDIO) "m4a" else "mp4"
        val outMime = if (item.parsedMediaType == MediaType.AUDIO) "audio/mp4" else "video/mp4"
        val outFile = File(downloadsDir, makeUniqueFileName(FormatUtils.sanitizeFileName(item.title, outExt)))
        var totalBytes = 0L
        FileOutputStream(outFile).use { out ->
            allSegments.forEachIndexed { idx, segUrl ->
                coroutineContext.ensureActive()
                val req = Request.Builder()
                    .url(segUrl)
                    .header("User-Agent", MediaSniffer.userAgentForUrl(segUrl))
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("DASH segment HTTP ${resp.code}")
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    out.write(bytes)
                    totalBytes += bytes.size
                    val est = (totalBytes * allSegments.size) / (idx + 1).coerceAtLeast(1)
                    updateProgressMonotonic(
                        id = id,
                        rawDownloaded = totalBytes,
                        rawTotal = est,
                        speedBytesPerSec = 0L,
                        isSegmentEstimate = true
                    )
                }
            }
            out.flush()
        }
        if (totalBytes < 4096L) {
            runCatching { outFile.delete() }
            downloadDao.updateStatus(id, DownloadStatus.FAILED.name, "Empty DASH segment stream.")
            return false
        }
        runCatching { if (targetFile.exists() && targetFile != outFile) targetFile.delete() }
        val updated = (downloadDao.getById(id) ?: item).copy(
            formatExtension = outExt,
            mimeType = outMime,
            fileName = outFile.name,
            localPath = outFile.absolutePath
        )
        downloadDao.update(updated)
        finalizeDownloadedFile(id, updated, outFile, outMime, saveToGallery)
        return true
    }

    private data class TrackInspection(
        val trackCount: Int,
        val hasVideo: Boolean,
        val hasAudio: Boolean,
        val durationMs: Long
    )

    private fun inspectMediaTracks(file: File): TrackInspection {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val count = extractor.trackCount
            var hasVideo = false
            var hasAudio = false
            var maxDurationUs = 0L
            for (i in 0 until count) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
                if (mime.startsWith("video/")) hasVideo = true
                if (mime.startsWith("audio/")) hasAudio = true
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    maxDurationUs = maxOf(maxDurationUs, format.getLong(MediaFormat.KEY_DURATION))
                }
            }
            TrackInspection(
                trackCount = count,
                hasVideo = hasVideo,
                hasAudio = hasAudio,
                durationMs = maxDurationUs / 1000L
            )
        } catch (_: Exception) {
            TrackInspection(trackCount = 0, hasVideo = false, hasAudio = false, durationMs = 0L)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun extractMetadata(file: File, mediaType: MediaType): Pair<Long, String> {
        var durationMs = 0L
        var thumbPath = ""
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            if (mediaType == MediaType.VIDEO) {
                val frame: Bitmap? = retriever.getFrameAtTime(
                    (durationMs / 4L).coerceAtLeast(500L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.frameAtTime
                if (frame != null) {
                    val thumbFile = File(thumbsDir, "${file.nameWithoutExtension}_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(thumbFile).use { out ->
                        frame.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    }
                    frame.recycle()
                    thumbPath = thumbFile.absolutePath
                }
            }
        } catch (_: Exception) {
            // Non-fatal: audio or streaming container without local metadata
        } finally {
            runCatching { retriever.release() }
        }
        return durationMs to thumbPath
    }

    private fun exportToMediaStore(
        file: File,
        fileName: String,
        mimeType: String,
        mediaType: MediaType
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ""
        val resolver = context.contentResolver
        val (primaryCollection, primaryDir) = when (mediaType) {
            MediaType.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/MediaVault"
            MediaType.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/MediaVault"
        }

        fun insertAndCopy(collection: Uri, relativeDir: String, effectiveMime: String): String {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, effectiveMime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return ""
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 131072)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri.toString()
        }

        return runCatching {
            insertAndCopy(primaryCollection, primaryDir, mimeType)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: runCatching {
            // Fallback to MediaStore.Downloads so exotic containers (MKV/AVI/FLV/OPUS/AMR/TS) still export cleanly
            insertAndCopy(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${Environment.DIRECTORY_DOWNLOADS}/MediaVault",
                "application/octet-stream"
            )
        }.getOrDefault("")
    }

    private fun makeUniqueFileName(desired: String): String {
        var candidate = desired
        val base = desired.substringBeforeLast('.')
        val ext = desired.substringAfterLast('.', "")
        var counter = 1
        while (File(downloadsDir, candidate).exists()) {
            candidate = if (ext.isNotBlank()) "${base}_$counter.$ext" else "${base}_$counter"
            counter++
        }
        return candidate
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
