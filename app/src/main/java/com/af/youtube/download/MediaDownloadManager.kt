package com.af.youtube.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import com.af.youtube.download.db.DownloadDatabase
import com.af.youtube.download.db.DownloadEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.util.UUID

/**
 * Coordinates queued and completed downloads, WorkManager lifecycle, engine initialization,
 * and persistent download history across restarts using Room database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaDownloadManager(
    context: Context,
    private val engine: MediaDownloadEngine,
    private val mediaStoreExporter: MediaStoreExporter
) {
    private val appContext = context.applicationContext
    // Single-threaded DB dispatcher preserves strict FIFO ordering for progress/completion writes.
    private val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val dbScope = CoroutineScope(SupervisorJob() + dbDispatcher)
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database = DownloadDatabase.getInstance(appContext)
    private val downloadDao = database.downloadDao()

    val tasksFlow: StateFlow<List<DownloadTaskState>> = downloadDao
        .observeAllDownloads()
        .map { entities -> entities.map { it.toTaskState() } }
        .stateIn(
            scope = managerScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        dbScope.launch {
            migrateLegacyJsonHistoryIfPresent()
            val activeWorkIds = queryActiveWorkJobIds()
            if (activeWorkIds.isEmpty()) {
                downloadDao.markActiveDownloadsCancelled()
            } else {
                downloadDao.markActiveDownloadsCancelledExcept(activeWorkIds)
            }
            downloadDao.trimToLimit(MAX_HISTORY_ITEMS)
        }
    }

    fun warmUpEngineAsync() {
        managerScope.launch {
            engine.cleanupStaleStagingDirs()
            engine.ensureInitialized()
            engine.ensureFreshExtractor(force = false)
        }
    }

    fun hasRequiredStoragePermission(): Boolean = mediaStoreExporter.hasRequiredStoragePermission()

    fun getEngineVersion(): String? = engine.getEngineVersion()

    suspend fun probeVideoFormats(rawUrl: String): Result<StreamProbeResult> = runCatching {
        engine.probeVideoFormats(rawUrl)
    }

    suspend fun updateExtractorEngine(): Result<String> = engine.updateEngine()

    fun enqueueVideoDownload(
        videoUrl: String,
        title: String,
        author: String,
        targetHeight: Int,
        qualityLabel: String
    ): String? {
        return enqueueInternal(
            videoUrl = videoUrl,
            title = title,
            author = author,
            mediaType = DownloadMediaType.VIDEO_MP4,
            targetHeight = targetHeight,
            audioKbps = 0,
            qualityLabel = qualityLabel
        )
    }

    fun enqueueAudioMp3Download(
        videoUrl: String,
        title: String,
        author: String,
        preset: AudioQualityPreset
    ): String? {
        return enqueueInternal(
            videoUrl = videoUrl,
            title = title,
            author = author,
            mediaType = DownloadMediaType.AUDIO_MP3,
            targetHeight = 0,
            audioKbps = preset.kbps,
            qualityLabel = "${preset.kbps}kbps MP3"
        )
    }

    private fun enqueueInternal(
        videoUrl: String,
        title: String,
        author: String,
        mediaType: DownloadMediaType,
        targetHeight: Int,
        audioKbps: Int,
        qualityLabel: String
    ): String? {
        val normalized = DownloadFormatSelector.normalizeYouTubeDownloadUrl(videoUrl) ?: return null
        val jobId = "dl_${UUID.randomUUID().toString().take(12)}"
        val safeTitle = title.trim().ifBlank { "YouTube Video" }

        val initialState = DownloadTaskState(
            id = jobId,
            videoUrl = normalized,
            title = safeTitle,
            author = author.trim(),
            mediaType = mediaType,
            qualityLabel = qualityLabel,
            targetHeight = targetHeight,
            audioKbps = audioKbps,
            status = DownloadJobStatus.QUEUED,
            progressPercent = 0,
            statusDetail = "Queued…"
        )

        // Persist to Room database
        dbScope.launch {
            downloadDao.upsertDownload(DownloadEntity.fromTaskState(initialState))
            downloadDao.trimToLimit(MAX_HISTORY_ITEMS)
        }

        val data = Data.Builder()
            .putString(MediaDownloadWorker.KEY_JOB_ID, jobId)
            .putString(MediaDownloadWorker.KEY_VIDEO_URL, normalized)
            .putString(MediaDownloadWorker.KEY_TITLE, safeTitle)
            .putString(MediaDownloadWorker.KEY_AUTHOR, author.trim())
            .putString(MediaDownloadWorker.KEY_MEDIA_TYPE, mediaType.name)
            .putInt(MediaDownloadWorker.KEY_TARGET_HEIGHT, targetHeight)
            .putInt(MediaDownloadWorker.KEY_AUDIO_KBPS, audioKbps)
            .putString(MediaDownloadWorker.KEY_QUALITY_LABEL, qualityLabel)
            .build()

        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(data)
            .addTag(WORK_TAG_PREFIX + jobId)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            WORK_NAME_PREFIX + jobId,
            ExistingWorkPolicy.REPLACE,
            request
        )
        return jobId
    }

    fun cancelDownload(jobId: String) {
        WorkManager.getInstance(appContext).cancelUniqueWork(WORK_NAME_PREFIX + jobId)
        markCancelled(jobId)
        managerScope.launch {
            engine.cancelProcess(jobId)
            engine.cleanupJobStaging(jobId)
        }
    }

    fun retryDownload(task: DownloadTaskState) {
        removeHistoryEntry(task.id)
        enqueueInternal(
            videoUrl = task.videoUrl,
            title = task.title,
            author = task.author,
            mediaType = task.mediaType,
            targetHeight = task.targetHeight,
            audioKbps = task.audioKbps,
            qualityLabel = task.qualityLabel
        )
    }

    fun removeHistoryEntry(jobId: String) {
        dbScope.launch {
            downloadDao.deleteDownload(jobId)
        }
    }

    fun clearCompletedHistory() {
        dbScope.launch {
            downloadDao.deleteCompletedDownloads()
        }
    }

    fun openInExternalApp(context: Context, task: DownloadTaskState): Boolean {
        val rawUri = task.outputUriString ?: return false
        val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return false
        val mime = if (task.mediaType == DownloadMediaType.VIDEO_MP4) "video/mp4" else "audio/mpeg"
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    internal fun updateTaskProgress(
        id: String,
        status: DownloadJobStatus,
        progressPercent: Int,
        etaSeconds: Long,
        detail: String
    ) {
        dbScope.launch {
            downloadDao.updateProgress(
                id = id,
                status = status.name,
                progressPercent = progressPercent.coerceIn(0, 100),
                etaSeconds = etaSeconds,
                statusDetail = detail
            )
        }
    }

    internal fun markCompleted(id: String, exported: ExportedMediaResult) {
        dbScope.launch {
            downloadDao.markCompleted(
                id = id,
                statusDetail = "Saved to ${exported.displayLocation}",
                outputUriString = exported.uri.toString(),
                fileName = exported.fileName,
                displayLocation = exported.displayLocation,
                fileSizeBytes = exported.byteSize
            )
        }
    }

    internal fun markFailed(id: String, errorMessage: String) {
        dbScope.launch {
            downloadDao.markFailed(id, errorMessage)
        }
    }

    internal fun markCancelled(id: String) {
        dbScope.launch {
            downloadDao.markCancelled(id)
        }
    }

    private fun queryActiveWorkJobIds(): List<String> {
        return runCatching {
            WorkManager.getInstance(appContext)
                .getWorkInfos(
                    WorkQuery.fromStates(
                        WorkInfo.State.RUNNING,
                        WorkInfo.State.ENQUEUED,
                        WorkInfo.State.BLOCKED
                    )
                )
                .get()
                .mapNotNull { info ->
                    info.tags.firstOrNull { it.startsWith(WORK_TAG_PREFIX) }?.removePrefix(WORK_TAG_PREFIX)
                }
        }.getOrDefault(emptyList())
    }

    private suspend fun migrateLegacyJsonHistoryIfPresent() {
        val legacyFile = File(appContext.filesDir, LEGACY_HISTORY_FILE_NAME)
        if (!legacyFile.exists() || legacyFile.length() == 0L) return
        runCatching {
            val arr = JSONArray(legacyFile.readText())
            val entities = ArrayList<DownloadEntity>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val videoUrl = o.optString("videoUrl")
                if (id.isBlank() || videoUrl.isBlank()) continue
                val rawStatus = runCatching {
                    DownloadJobStatus.valueOf(o.optString("status"))
                }.getOrDefault(DownloadJobStatus.FAILED)
                val normalizedStatus = if (rawStatus.isActive) DownloadJobStatus.CANCELLED else rawStatus
                val detail = if (rawStatus.isActive) "Interrupted on restart" else o.optString("statusDetail")
                entities.add(
                    DownloadEntity(
                        id = id,
                        videoUrl = videoUrl,
                        title = o.optString("title").ifBlank { "YouTube Video" },
                        author = o.optString("author"),
                        mediaType = runCatching {
                            DownloadMediaType.valueOf(o.optString("mediaType"))
                        }.getOrDefault(DownloadMediaType.VIDEO_MP4).name,
                        qualityLabel = o.optString("qualityLabel"),
                        targetHeight = o.optInt("targetHeight", 0),
                        audioKbps = o.optInt("audioKbps", 320),
                        status = normalizedStatus.name,
                        progressPercent = o.optInt("progressPercent", 0),
                        etaSeconds = -1L,
                        statusDetail = detail,
                        outputUriString = o.optString("outputUriString").ifBlank { null },
                        fileName = o.optString("fileName").ifBlank { null },
                        displayLocation = o.optString("displayLocation").ifBlank { null },
                        fileSizeBytes = o.optLong("fileSizeBytes", 0L),
                        errorMessage = o.optString("errorMessage").ifBlank { null },
                        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
            if (entities.isNotEmpty()) {
                downloadDao.upsertDownloads(entities)
            }
            val backupFile = File(appContext.filesDir, "$LEGACY_HISTORY_FILE_NAME.migrated")
            if (!legacyFile.renameTo(backupFile)) {
                legacyFile.delete()
            }
        }.onFailure { e ->
            Log.w(TAG, "Legacy JSON download history migration skipped: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "AFDownloadManager"
        private const val LEGACY_HISTORY_FILE_NAME = "af_downloads_history.json"
        private const val WORK_TAG_PREFIX = "af_dl_tag_"
        private const val WORK_NAME_PREFIX = "af_dl_work_"
        private const val MAX_HISTORY_ITEMS = 40
    }
}
