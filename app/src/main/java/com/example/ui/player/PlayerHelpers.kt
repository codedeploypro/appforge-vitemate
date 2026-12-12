package com.example.ui.player

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.local.DownloadItemEntity
import com.example.data.model.MediaType
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt
import kotlin.random.Random

object PlaylistNavigator {

    fun scopedPlaylist(
        library: List<DownloadItemEntity>,
        currentType: MediaType?
    ): List<DownloadItemEntity> {
        if (currentType == null) return library
        val sameType = library.filter { it.parsedMediaType == currentType }
        return if (sameType.isNotEmpty()) sameType else library
    }

    fun canGoPrevious(
        playlist: List<DownloadItemEntity>,
        currentId: Long,
        shuffle: Boolean
    ): Boolean {
        if (playlist.size <= 1) return false
        if (shuffle) return true
        val index = playlist.indexOfFirst { it.id == currentId }
        return index > 0
    }

    fun canGoNext(
        playlist: List<DownloadItemEntity>,
        currentId: Long,
        shuffle: Boolean
    ): Boolean {
        if (playlist.size <= 1) return false
        if (shuffle) return true
        val index = playlist.indexOfFirst { it.id == currentId }
        return index in 0 until (playlist.size - 1)
    }

    fun nextItemId(
        playlist: List<DownloadItemEntity>,
        currentId: Long,
        shuffle: Boolean,
        random: Random = Random.Default
    ): Long? {
        if (playlist.isEmpty()) return null
        if (playlist.size == 1) return null
        if (shuffle) {
            val candidates = playlist.filter { it.id != currentId }
            return candidates[random.nextInt(candidates.size)].id
        }
        val idx = playlist.indexOfFirst { it.id == currentId }
        return if (idx in 0 until (playlist.size - 1)) playlist[idx + 1].id else null
    }

    fun previousItemId(
        playlist: List<DownloadItemEntity>,
        currentId: Long,
        shuffle: Boolean,
        history: List<Long>,
        random: Random = Random.Default
    ): Long? {
        if (playlist.size <= 1) return null
        val prevFromHistory = history.lastOrNull { histId ->
            histId != currentId && playlist.any { it.id == histId }
        }
        if (shuffle && prevFromHistory != null) return prevFromHistory
        if (shuffle) {
            val candidates = playlist.filter { it.id != currentId }
            return candidates[random.nextInt(candidates.size)].id
        }
        val idx = playlist.indexOfFirst { it.id == currentId }
        return if (idx > 0) playlist[idx - 1].id else null
    }
}

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

data class MediaTrackMetadata(
    val displayTitle: String,
    val displaySubtitle: String,
    val artist: String,
    val formatLabel: String,
    val bitrateKbps: Int,
    val albumArt: Bitmap? = null,
    val lyricsLines: List<LyricLine> = emptyList(),
    val lyricsSource: String = ""
) {
    val formatAndBitrateText: String
        get() = if (bitrateKbps > 0) {
            "$formatLabel • $bitrateKbps kbps"
        } else {
            formatLabel
        }
}

object MediaMetadataParser {

    fun parseTitleAndSubtitle(
        rawTitle: String,
        metadataArtist: String?,
        extension: String,
        mediaType: MediaType,
        totalBytes: Long = 0L
    ): Pair<String, String> {
        val cleanRaw = rawTitle
            .replace(Regex("\\.(mp4|mp3|m4a|mkv|webm|wav|flac|ogg)$", RegexOption.IGNORE_CASE), "")
            .trim()
        val parts = cleanRaw
            .split(Regex("\\s*[|•]\\s*"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val title = when {
            parts.isNotEmpty() -> parts.first()
            cleanRaw.contains(" - ") -> cleanRaw.substringAfter(" - ").trim().ifBlank { cleanRaw }
            else -> cleanRaw.ifBlank { if (mediaType == MediaType.AUDIO) "Audio Track" else "Video" }
        }

        val cleanMetaArtist = metadataArtist?.trim()?.takeIf {
            it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true)
        }

        val subtitle = when {
            cleanMetaArtist != null -> cleanMetaArtist
            parts.size >= 3 -> {
                // Skip duplicate translated title if segment 1 looks like another title and segment 2 has artist/channel
                val seg1 = parts[1]
                val seg2 = parts[2]
                val looksLikeArtist = seg2.contains("&") || seg2.contains(",") || seg2.contains("feat", true) ||
                    seg1.any { it.code > 127 } && seg2.all { it.code <= 127 }
                if (looksLikeArtist) seg2 else "$seg1 • $seg2"
            }
            parts.size == 2 -> parts[1]
            cleanRaw.contains(" - ") -> cleanRaw.substringBefore(" - ").trim()
            mediaType == MediaType.AUDIO -> "${extension.uppercase().ifBlank { "AUDIO" }} Track"
            totalBytes > 0L -> "${extension.uppercase().ifBlank { "MP4" }} • ${FormatUtils.formatBytes(totalBytes)}"
            else -> extension.uppercase().ifBlank { "VIDEO" }
        }

        return title to subtitle
    }

    fun parseLrcOrPlainLyrics(rawText: String): List<LyricLine> {
        if (rawText.isBlank()) return emptyList()
        val lrcRegex = Regex("^\\s*(?:\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\])+\\s*(.*)$")
        val lines = mutableListOf<LyricLine>()
        rawText.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isBlank()) return@forEach
            // Skip LRC metadata tags like [ar:...], [ti:...], [al:...], [by:...]
            if (Regex("^\\[[a-zA-Z]+:.*\\]$").matches(trimmed)) return@forEach

            val match = lrcRegex.matchEntire(trimmed)
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val fracMs = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val lyricText = match.groupValues[4].trim()
                if (lyricText.isNotBlank()) {
                    lines += LyricLine(
                        timestampMs = (min * 60_000L) + (sec * 1_000L) + fracMs,
                        text = lyricText
                    )
                }
            } else {
                lines += LyricLine(timestampMs = null, text = trimmed)
            }
        }
        return lines
    }

    suspend fun extractTrackMetadata(
        context: Context,
        item: DownloadItemEntity,
        playableUri: Uri
    ): MediaTrackMetadata = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var metaTitle: String? = null
        var metaArtist: String? = null
        var bitrateKbps = 0
        var durationMs = item.durationMs
        var albumArt: Bitmap? = null

        try {
            val localFile = item.localPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, playableUri)
            }
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR)
            val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            if (bitrateBps > 0L) {
                bitrateKbps = (bitrateBps / 1000L).toInt().coerceAtLeast(1)
            }
            if (durationMs <= 0L) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }
            if (item.parsedMediaType == MediaType.AUDIO) {
                retriever.embeddedPicture?.let { bytes ->
                    albumArt = runCatching {
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }.getOrNull()
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }

        if (bitrateKbps <= 0 && durationMs > 0L && item.totalBytes > 0L) {
            bitrateKbps = ((item.totalBytes * 8L) / durationMs).toInt().coerceIn(32, 32000)
        }

        val ext = item.formatExtension.uppercase().ifBlank {
            if (item.parsedMediaType == MediaType.AUDIO) "M4A" else "MP4"
        }
        val (parsedTitle, parsedSubtitle) = parseTitleAndSubtitle(
            rawTitle = metaTitle?.takeIf { it.isNotBlank() } ?: item.title,
            metadataArtist = metaArtist,
            extension = ext,
            mediaType = item.parsedMediaType,
            totalBytes = item.totalBytes
        )

        val (lyrics, lyricsSource) = if (item.parsedMediaType == MediaType.AUDIO) {
            findLocalOrEmbeddedLyrics(item.localPath)
        } else {
            emptyList<LyricLine>() to ""
        }

        MediaTrackMetadata(
            displayTitle = parsedTitle,
            displaySubtitle = parsedSubtitle,
            artist = parsedSubtitle,
            formatLabel = ext,
            bitrateKbps = bitrateKbps,
            albumArt = albumArt,
            lyricsLines = lyrics,
            lyricsSource = lyricsSource
        )
    }

    private fun findLocalOrEmbeddedLyrics(localPath: String): Pair<List<LyricLine>, String> {
        if (localPath.isBlank()) return emptyList<LyricLine>() to ""
        val mediaFile = File(localPath)
        if (!mediaFile.exists()) return emptyList<LyricLine>() to ""

        val baseNoExt = mediaFile.nameWithoutExtension
        val parent = mediaFile.parentFile
        if (parent != null) {
            listOf("$baseNoExt.lrc", "$baseNoExt.txt").forEach { name ->
                val sidecar = File(parent, name)
                if (sidecar.exists() && sidecar.length() in 1L..512_000L) {
                    val parsed = runCatching {
                        parseLrcOrPlainLyrics(sidecar.readText(StandardCharsets.UTF_8))
                    }.getOrDefault(emptyList())
                    if (parsed.isNotEmpty()) {
                        return parsed to sidecar.name
                    }
                }
            }
        }

        // Lightweight safe scan for MP4 ©lyr or ID3 USLT embedded lyrics in small header/footer regions
        val embedded = extractEmbeddedLyricsFromFile(mediaFile)
        if (embedded.isNotBlank()) {
            val parsed = parseLrcOrPlainLyrics(embedded)
            if (parsed.isNotEmpty()) {
                return parsed to "Embedded Track Tag"
            }
        }
        return emptyList<LyricLine>() to ""
    }

    private fun extractEmbeddedLyricsFromFile(file: File): String {
        return runCatching {
            val maxScan = minOf(file.length(), 256_000L).toInt()
            if (maxScan <= 32) return ""
            val bytes = ByteArray(maxScan)
            file.inputStream().use { input ->
                var readTotal = 0
                while (readTotal < maxScan) {
                    val r = input.read(bytes, readTotal, maxScan - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
            }
            val raw = String(bytes, StandardCharsets.ISO_8859_1)
            // MP4 iTunes lyrics atom: ©lyr ... data .... <text>
            val lyrIdx = raw.indexOf("\u00A9lyr")
            if (lyrIdx >= 0) {
                val dataIdx = raw.indexOf("data", startIndex = lyrIdx)
                if (dataIdx in (lyrIdx + 4)..(lyrIdx + 64) && dataIdx + 12 < bytes.size) {
                    val atomSize = ((bytes[lyrIdx - 4].toInt() and 0xFF) shl 24) or
                        ((bytes[lyrIdx - 3].toInt() and 0xFF) shl 16) or
                        ((bytes[lyrIdx - 2].toInt() and 0xFF) shl 8) or
                        (bytes[lyrIdx - 1].toInt() and 0xFF)
                    val textStart = dataIdx + 12
                    val textEnd = (lyrIdx - 4 + atomSize).coerceIn(textStart, bytes.size)
                    if (textEnd > textStart) {
                        return String(bytes, textStart, textEnd - textStart, StandardCharsets.UTF_8).trim()
                    }
                }
            }
            ""
        }.getOrDefault("")
    }
}

data class SystemVolumeController(
    val volumeFraction: Float,
    val setVolumeFraction: (Float) -> Unit
)

@Composable
fun rememberSystemVolumeController(): SystemVolumeController {
    val context = androidx.compose.ui.platform.LocalContext.current
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun readFraction(): Float {
        if (audioManager == null) return 0.7f
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curr = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (curr.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    var volumeFraction by remember { mutableFloatStateOf(readFraction()) }

    DisposableEffect(audioManager) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                volumeFraction = readFraction()
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer
            )
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    val updateVolume: (Float) -> Unit = { target ->
        val clamped = target.coerceIn(0f, 1f)
        volumeFraction = clamped
        if (audioManager != null) {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val step = (clamped * max).roundToInt().coerceIn(0, max)
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
            }
        }
    }

    return SystemVolumeController(
        volumeFraction = volumeFraction,
        setVolumeFraction = updateVolume
    )
}
