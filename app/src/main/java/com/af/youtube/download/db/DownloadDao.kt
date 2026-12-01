package com.af.youtube.download.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for download history.
 * Provides type-safe SQL operations with Flow-based reactive updates.
 */
@Dao
interface DownloadDao {
    
    /**
     * Observe all downloads ordered by creation time (newest first).
     */
    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeAllDownloads(): Flow<List<DownloadEntity>>
    
    /**
     * Get all downloads as a one-time snapshot.
     */
    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    suspend fun getAllDownloads(): List<DownloadEntity>
    
    /**
     * Get a specific download by ID.
     */
    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getDownloadById(id: String): DownloadEntity?
    
    /**
     * Insert or replace a download.
     * Uses REPLACE strategy to update existing entries with same ID.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadEntity)
    
    /**
     * Insert or replace multiple downloads atomically.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownloads(downloads: List<DownloadEntity>)
    
    /**
     * Update download progress and status.
     */
    @Query("""
        UPDATE downloads 
        SET status = :status, 
            progressPercent = :progressPercent, 
            etaSeconds = :etaSeconds, 
            statusDetail = :statusDetail
        WHERE id = :id AND status NOT IN ('COMPLETED', 'FAILED', 'CANCELLED')
    """)
    suspend fun updateProgress(
        id: String,
        status: String,
        progressPercent: Int,
        etaSeconds: Long,
        statusDetail: String
    )
    
    /**
     * Mark download as completed with output file details.
     */
    @Query("""
        UPDATE downloads 
        SET status = 'COMPLETED',
            progressPercent = 100,
            etaSeconds = 0,
            statusDetail = :statusDetail,
            outputUriString = :outputUriString,
            fileName = :fileName,
            displayLocation = :displayLocation,
            fileSizeBytes = :fileSizeBytes,
            errorMessage = NULL
        WHERE id = :id
    """)
    suspend fun markCompleted(
        id: String,
        statusDetail: String,
        outputUriString: String,
        fileName: String,
        displayLocation: String,
        fileSizeBytes: Long
    )
    
    /**
     * Mark download as failed with error message.
     */
    @Query("""
        UPDATE downloads 
        SET status = 'FAILED',
            etaSeconds = -1,
            statusDetail = :errorMessage,
            errorMessage = :errorMessage
        WHERE id = :id AND status != 'CANCELLED'
    """)
    suspend fun markFailed(id: String, errorMessage: String)
    
    /**
     * Mark download as cancelled.
     */
    @Query("""
        UPDATE downloads 
        SET status = 'CANCELLED',
            etaSeconds = -1,
            statusDetail = 'Cancelled'
        WHERE id = :id
    """)
    suspend fun markCancelled(id: String)
    
    /**
     * Delete a specific download entry.
     */
    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: String)
    
    /**
     * Delete all completed downloads (status = COMPLETED or FAILED or CANCELLED).
     */
    @Query("""
        DELETE FROM downloads 
        WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')
    """)
    suspend fun deleteCompletedDownloads()
    
    /**
     * Clean up old entries, keeping only the most recent N downloads.
     */
    @Transaction
    suspend fun trimToLimit(limit: Int) {
        val idsToKeep = getTopNIds(limit)
        if (idsToKeep.isNotEmpty()) {
            deleteExcept(idsToKeep)
        }
    }
    
    @Query("SELECT id FROM downloads ORDER BY createdAtMs DESC LIMIT :limit")
    suspend fun getTopNIds(limit: Int): List<String>
    
    @Query("DELETE FROM downloads WHERE id NOT IN (:idsToKeep)")
    suspend fun deleteExcept(idsToKeep: List<String>)
    
    /**
     * Mark active downloads as cancelled (for startup cleanup after process kill).
     */
    @Query("""
        UPDATE downloads 
        SET status = 'CANCELLED',
            statusDetail = 'Interrupted on restart',
            etaSeconds = -1
        WHERE status IN ('QUEUED', 'FETCHING', 'DOWNLOADING', 'PROCESSING')
    """)
    suspend fun markActiveDownloadsCancelled()

    /**
     * Mark orphaned active downloads as cancelled while preserving any still scheduled in WorkManager.
     */
    @Query("""
        UPDATE downloads 
        SET status = 'CANCELLED',
            statusDetail = 'Interrupted on restart',
            etaSeconds = -1
        WHERE status IN ('QUEUED', 'FETCHING', 'DOWNLOADING', 'PROCESSING')
          AND id NOT IN (:activeIds)
    """)
    suspend fun markActiveDownloadsCancelledExcept(activeIds: List<String>)
}
