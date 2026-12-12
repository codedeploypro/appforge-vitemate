package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaType

@Entity(tableName = "downloads")
data class DownloadItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val fileName: String,
    val sourceUrl: String,
    val pageUrl: String = "",
    val mimeType: String,
    val mediaType: String = MediaType.VIDEO.name,
    val formatExtension: String = "mp4",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val localPath: String = "",
    val mediaStoreUri: String = "",
    val thumbnailPath: String = "",
    val durationMs: Long = 0L,
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val muxAudioUrl: String = "",
    val isVaulted: Boolean = false
) {
    val parsedMediaType: MediaType
        get() = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.VIDEO)

    val parsedStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)

    val progressFraction: Float
        get() = when {
            parsedStatus == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}
