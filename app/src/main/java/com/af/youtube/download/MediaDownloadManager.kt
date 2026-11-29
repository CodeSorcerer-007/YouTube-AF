package com.af.youtube.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Coordinates queued and completed downloads, WorkManager lifecycle, engine initialization,
 * and persistent download history across restarts.
 */
class MediaDownloadManager(
    context: Context,
    private val engine: MediaDownloadEngine,
    private val mediaStoreExporter: MediaStoreExporter
) {
    private val appContext = context.applicationContext
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyFile = File(appContext.filesDir, HISTORY_FILE_NAME)
    private val historyLock = Any()

    private val _tasksFlow = MutableStateFlow<List<DownloadTaskState>>(emptyList())
    val tasksFlow: StateFlow<List<DownloadTaskState>> = _tasksFlow.asStateFlow()

    init {
        _tasksFlow.value = loadPersistedHistory()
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

        _tasksFlow.update { current ->
            (listOf(initialState) + current).take(MAX_HISTORY_ITEMS)
        }
        persistHistoryAsync()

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
        _tasksFlow.update { list -> list.filterNot { it.id == jobId } }
        persistHistoryAsync()
    }

    fun clearCompletedHistory() {
        _tasksFlow.update { list -> list.filter { it.status.isActive } }
        persistHistoryAsync()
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
        _tasksFlow.update { list ->
            list.map { item ->
                if (item.id == id && !item.status.isTerminal) {
                    item.copy(
                        status = status,
                        progressPercent = progressPercent.coerceIn(0, 100),
                        etaSeconds = etaSeconds,
                        statusDetail = detail
                    )
                } else {
                    item
                }
            }
        }
    }

    internal fun markCompleted(id: String, exported: ExportedMediaResult) {
        _tasksFlow.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(
                        status = DownloadJobStatus.COMPLETED,
                        progressPercent = 100,
                        etaSeconds = 0L,
                        statusDetail = "Saved to ${exported.displayLocation}",
                        outputUriString = exported.uri.toString(),
                        fileName = exported.fileName,
                        displayLocation = exported.displayLocation,
                        fileSizeBytes = exported.byteSize,
                        errorMessage = null
                    )
                } else {
                    item
                }
            }
        }
        persistHistoryAsync()
    }

    internal fun markFailed(id: String, errorMessage: String) {
        _tasksFlow.update { list ->
            list.map { item ->
                if (item.id == id && item.status != DownloadJobStatus.CANCELLED) {
                    item.copy(
                        status = DownloadJobStatus.FAILED,
                        etaSeconds = -1L,
                        statusDetail = errorMessage,
                        errorMessage = errorMessage
                    )
                } else {
                    item
                }
            }
        }
        persistHistoryAsync()
    }

    internal fun markCancelled(id: String) {
        _tasksFlow.update { list ->
            list.map { item ->
                if (item.id == id && !item.status.isTerminal) {
                    item.copy(
                        status = DownloadJobStatus.CANCELLED,
                        etaSeconds = -1L,
                        statusDetail = "Cancelled"
                    )
                } else {
                    item
                }
            }
        }
        persistHistoryAsync()
    }

    private fun persistHistoryAsync() {
        val snapshot = _tasksFlow.value
        managerScope.launch {
            savePersistedHistory(snapshot)
        }
    }

    private fun savePersistedHistory(items: List<DownloadTaskState>) {
        synchronized(historyLock) {
            runCatching {
                val arr = JSONArray()
                for (t in items.take(MAX_HISTORY_ITEMS)) {
                    val obj = JSONObject().apply {
                        put("id", t.id)
                        put("videoUrl", t.videoUrl)
                        put("title", t.title)
                        put("author", t.author)
                        put("mediaType", t.mediaType.name)
                        put("qualityLabel", t.qualityLabel)
                        put("targetHeight", t.targetHeight)
                        put("audioKbps", t.audioKbps)
                        put("status", t.status.name)
                        put("progressPercent", t.progressPercent)
                        put("statusDetail", t.statusDetail)
                        t.outputUriString?.let { put("outputUriString", it) }
                        t.fileName?.let { put("fileName", it) }
                        t.displayLocation?.let { put("displayLocation", it) }
                        put("fileSizeBytes", t.fileSizeBytes)
                        t.errorMessage?.let { put("errorMessage", it) }
                        put("createdAtMs", t.createdAtMs)
                    }
                    arr.put(obj)
                }
                // Atomic write: write to a temp file first then rename to prevent JSON
                // truncation if the process is killed mid-write.
                val tmpFile = historyFile.resolveSibling("${HISTORY_FILE_NAME}.tmp")
                tmpFile.writeText(arr.toString())
                if (!tmpFile.renameTo(historyFile)) {
                    // On some Android versions renameTo may fail across paths; fall back
                    historyFile.writeText(tmpFile.readText())
                    tmpFile.delete()
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed persisting download history: ${e.message}")
            }
        }
    }

    private fun loadPersistedHistory(): List<DownloadTaskState> {
        synchronized(historyLock) {
            if (!historyFile.exists()) return emptyList()
            return runCatching {
                val arr = JSONArray(historyFile.readText())
                val out = ArrayList<DownloadTaskState>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val rawStatus = runCatching {
                        DownloadJobStatus.valueOf(o.optString("status"))
                    }.getOrDefault(DownloadJobStatus.FAILED)
                    // Active jobs from a previous killed process cleanly transition to interrupted state
                    val normalizedStatus = if (rawStatus.isActive) DownloadJobStatus.CANCELLED else rawStatus
                    val detail = if (rawStatus.isActive) "Interrupted on restart" else o.optString("statusDetail")
                    out.add(
                        DownloadTaskState(
                            id = o.optString("id"),
                            videoUrl = o.optString("videoUrl"),
                            title = o.optString("title"),
                            author = o.optString("author"),
                            mediaType = runCatching {
                                DownloadMediaType.valueOf(o.optString("mediaType"))
                            }.getOrDefault(DownloadMediaType.VIDEO_MP4),
                            qualityLabel = o.optString("qualityLabel"),
                            targetHeight = o.optInt("targetHeight", 0),
                            audioKbps = o.optInt("audioKbps", 320),
                            status = normalizedStatus,
                            progressPercent = o.optInt("progressPercent", 0),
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
                out
            }.getOrDefault(emptyList())
        }
    }

    companion object {
        private const val TAG = "AFDownloadManager"
        private const val HISTORY_FILE_NAME = "af_downloads_history.json"
        private const val WORK_TAG_PREFIX = "af_dl_tag_"
        private const val WORK_NAME_PREFIX = "af_dl_work_"
        private const val MAX_HISTORY_ITEMS = 40
    }
}
