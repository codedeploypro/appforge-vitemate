package com.example.util

import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown"
        if (bytes < 1024L) return "$bytes B"
        val unit = 1024.0
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceAtMost(4)
        val pre = "KMGT"[exp - 1]
        val value = bytes / unit.pow(exp.toDouble())
        return String.format(Locale.US, "%.1f %sB", value, pre)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "00:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatEta(totalBytes: Long, downloadedBytes: Long, speedBytesPerSec: Long): String {
        if (totalBytes <= 0L || speedBytesPerSec <= 0L || downloadedBytes >= totalBytes) return ""
        val remainingSec = ((totalBytes - downloadedBytes) / speedBytesPerSec).coerceAtLeast(1L)
        return when {
            remainingSec < 60L -> "${remainingSec}s left"
            remainingSec < 3600L -> "${remainingSec / 60L}m ${remainingSec % 60L}s left"
            else -> "${remainingSec / 3600L}h ${(remainingSec % 3600L) / 60L}m left"
        }
    }

    fun sanitizeFileName(raw: String, fallbackExt: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .take(80)
        val base = cleaned.ifBlank { "media_${System.currentTimeMillis()}" }
        return if (base.contains('.')) base else "$base.$fallbackExt"
    }
}
