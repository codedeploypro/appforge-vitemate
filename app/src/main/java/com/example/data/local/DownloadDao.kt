package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' AND isVaulted = 0 ORDER BY createdAt DESC")
    fun observeCompleted(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' AND isVaulted = 1 ORDER BY createdAt DESC")
    fun observeVaulted(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE status != 'COMPLETED' ORDER BY createdAt DESC")
    fun observeQueue(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadItemEntity?

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<DownloadItemEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DownloadItemEntity): Long

    @Update
    suspend fun update(item: DownloadItemEntity)

    @Query(
        "UPDATE downloads SET downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, " +
            "speedBytesPerSec = :speedBytesPerSec, status = :status WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        status: String
    )

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorMessage: String = "")

    @Query("UPDATE downloads SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("UPDATE downloads SET isVaulted = :vaulted, mediaStoreUri = :mediaStoreUri WHERE id = :id")
    suspend fun updateVaultStatus(id: Long, vaulted: Boolean, mediaStoreUri: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE downloads SET status = 'PAUSED', speedBytesPerSec = 0 WHERE status = 'DOWNLOADING' OR status = 'QUEUED'")
    suspend fun pauseInterruptedDownloads()
}
