package com.af.youtube.download.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.af.youtube.download.DownloadJobStatus
import com.af.youtube.download.DownloadMediaType
import com.af.youtube.download.DownloadTaskState

/**
 * Room entity representing a download task.
 * Maps directly to [DownloadTaskState] for compatibility with existing UI layer.
 */
@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey
    val id: String,
    val videoUrl: String,
    val title: String,
    val author: String,
    val mediaType: String,
    val qualityLabel: String,
    val targetHeight: Int,
    val audioKbps: Int,
    val status: String,
    val progressPercent: Int,
    val etaSeconds: Long = 0L,
    val statusDetail: String,
    val outputUriString: String? = null,
    val fileName: String? = null,
    val displayLocation: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    /**
     * Convert Room entity to domain model for UI consumption.
     */
    fun toTaskState(): DownloadTaskState {
        return DownloadTaskState(
            id = id,
            videoUrl = videoUrl,
            title = title,
            author = author,
            mediaType = runCatching { DownloadMediaType.valueOf(mediaType) }
                .getOrDefault(DownloadMediaType.VIDEO_MP4),
            qualityLabel = qualityLabel,
            targetHeight = targetHeight,
            audioKbps = audioKbps,
            status = runCatching { DownloadJobStatus.valueOf(status) }
                .getOrDefault(DownloadJobStatus.FAILED),
            progressPercent = progressPercent,
            etaSeconds = etaSeconds,
            statusDetail = statusDetail,
            outputUriString = outputUriString,
            fileName = fileName,
            displayLocation = displayLocation,
            fileSizeBytes = fileSizeBytes,
            errorMessage = errorMessage,
            createdAtMs = createdAtMs
        )
    }

    companion object {
        /**
         * Convert domain model to Room entity for persistence.
         */
        fun fromTaskState(state: DownloadTaskState): DownloadEntity {
            return DownloadEntity(
                id = state.id,
                videoUrl = state.videoUrl,
                title = state.title,
                author = state.author,
                mediaType = state.mediaType.name,
                qualityLabel = state.qualityLabel,
                targetHeight = state.targetHeight,
                audioKbps = state.audioKbps,
                status = state.status.name,
                progressPercent = state.progressPercent,
                etaSeconds = state.etaSeconds,
                statusDetail = state.statusDetail,
                outputUriString = state.outputUriString,
                fileName = state.fileName,
                displayLocation = state.displayLocation,
                fileSizeBytes = state.fileSizeBytes,
                errorMessage = state.errorMessage,
                createdAtMs = state.createdAtMs
            )
        }
    }
}
