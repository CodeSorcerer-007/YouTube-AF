package com.af.youtube.download

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Manages yt-dlp + FFmpeg initialization, stream metadata probing, MP4/MP3 execution,
 * process cancellation, and engine self-updates on background dispatchers.
 */
class MediaDownloadEngine(
    context: Context,
    private val mediaStoreExporter: MediaStoreExporter
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val initMutex = Mutex()
    private val updateMutex = Mutex()

    @Volatile
    private var initialized = false

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        if (initialized) return@withContext true
        initMutex.withLock {
            if (initialized) return@withLock true
            try {
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                initialized = true
                true
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to initialize yt-dlp/FFmpeg binaries: ${e.message}", e)
                false
            }
        }
    }

    /**
     * Keeps the bundled yt-dlp extractor fresh automatically (especially on fresh installs
     * where bundled binaries lag YouTube signature/PO-token updates). Safe to call offline.
     */
    suspend fun ensureFreshExtractor(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext false
        updateMutex.withLock {
            val currentVersion = getEngineVersion()
            val lastCheckMs = prefs.getLong(KEY_LAST_AUTO_UPDATE_MS, 0L)
            val nowMs = System.currentTimeMillis()
            val isStaleVersion = isVersionKnownStale(currentVersion)
            val isIntervalExpired = nowMs - lastCheckMs > AUTO_UPDATE_INTERVAL_MS

            if (!force && !isStaleVersion && !isIntervalExpired) {
                return@withLock true
            }

            runCatching {
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel._STABLE
                )
                prefs.edit().putLong(KEY_LAST_AUTO_UPDATE_MS, System.currentTimeMillis()).apply()
                Log.i(TAG, "Auto-updated yt-dlp: status=$status version=${getEngineVersion()}")
                true
            }.getOrElse { e ->
                Log.w(TAG, "Auto-update yt-dlp skipped/failed (${currentVersion}): ${e.message}")
                false
            }
        }
    }

    fun getEngineVersion(): String? = runCatching {
        YoutubeDL.getInstance().versionName(appContext)?.takeIf { it.isNotBlank() }
            ?: YoutubeDL.getInstance().version(appContext)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    suspend fun probeVideoFormats(rawUrl: String): StreamProbeResult = withContext(Dispatchers.IO) {
        val url = DownloadFormatSelector.normalizeYouTubeDownloadUrl(rawUrl)
            ?: throw IllegalArgumentException("Open a YouTube video or Short before downloading.")

        if (!ensureInitialized()) {
            throw IllegalStateException("Download engine could not initialize native binaries.")
        }
        ensureFreshExtractor(force = false)

        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--socket-timeout", 20)
            addOption("--retries", 3)
        }

        val info = YoutubeDL.getInstance().getInfo(request)
        val duration = info.duration.coerceAtLeast(0)
        val options = DownloadFormatSelector.resolveVideoOptions(info.formats, duration)

        StreamProbeResult(
            videoUrl = url,
            videoId = info.id.orEmpty(),
            title = info.title?.takeIf { it.isNotBlank() } ?: "YouTube Video",
            author = info.uploader?.takeIf { it.isNotBlank() } ?: "",
            durationSeconds = duration,
            thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
            videoOptions = options,
            engineVersion = getEngineVersion()
        )
    }

    suspend fun downloadAndExport(
        jobId: String,
        rawUrl: String,
        fallbackTitle: String,
        fallbackAuthor: String,
        mediaType: DownloadMediaType,
        targetHeight: Int,
        audioKbps: Int,
        qualityLabel: String,
        onProgress: (percent: Int, etaSec: Long, detail: String) -> Unit
    ): ExportedMediaResult = withContext(Dispatchers.IO) {
        val url = DownloadFormatSelector.normalizeYouTubeDownloadUrl(rawUrl)
            ?: throw IllegalArgumentException("Invalid YouTube URL.")

        if (!ensureInitialized()) {
            throw IllegalStateException("Download engine could not initialize native binaries.")
        }
        ensureFreshExtractor(force = false)
        if (!mediaStoreExporter.hasRequiredStoragePermission()) {
            throw SecurityException("Storage permission is required on Android 8–9.")
        }

        val stagingRoot = File(appContext.cacheDir, "af_downloads")
        val stagingDir = File(stagingRoot, jobId)
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        if (!stagingDir.mkdirs()) {
            throw IOException("Unable to prepare temporary staging folder.")
        }

        try {
            var resolvedTitle = fallbackTitle.trim()
            var resolvedAuthor = fallbackAuthor.trim()
            if (resolvedTitle.isBlank() || resolvedTitle.equals("YouTube Video", ignoreCase = true) ||
                resolvedTitle.equals("YouTube", ignoreCase = true)
            ) {
                runCatching {
                    val quickInfo = YoutubeDL.getInstance().getInfo(
                        YoutubeDLRequest(url).apply {
                            addOption("--no-playlist")
                            addOption("--no-warnings")
                            addOption("--socket-timeout", 15)
                        }
                    )
                    quickInfo.title?.takeIf { it.isNotBlank() }?.let { resolvedTitle = it }
                    quickInfo.uploader?.takeIf { it.isNotBlank() }?.let { resolvedAuthor = it }
                }
            }
            if (resolvedTitle.isBlank()) resolvedTitle = "YouTube Video"

            val outputTemplate = File(stagingDir, "media.%(ext)s").absolutePath
            var fallbackClients: String? = null
            var lastError: Throwable? = null

            for (attempt in 0..1) {
                currentCoroutineContext().ensureActive()
                val request = buildDownloadRequest(
                    url = url,
                    outputTemplate = outputTemplate,
                    mediaType = mediaType,
                    targetHeight = targetHeight,
                    audioKbps = audioKbps,
                    extractorClients = fallbackClients
                )
                try {
                    executeWithProgress(request, jobId, onProgress)
                    lastError = null
                    break
                } catch (t: Throwable) {
                    lastError = t
                    val stillActive = currentCoroutineContext().isActive
                    val canRecover = attempt == 0 &&
                        stillActive &&
                        t !is YoutubeDL.CanceledException &&
                        isRecoverableExtractorError(t)
                    if (!canRecover) {
                        throw t
                    }
                    Log.w(TAG, "Recoverable download failure (${t.message}); refreshing extractor and retrying")
                    stagingDir.listFiles()?.forEach { it.deleteRecursively() }
                    onProgress(3, -1L, "Refreshing extractor & retrying…")
                    val prevVersion = getEngineVersion()
                    ensureFreshExtractor(force = true)
                    currentCoroutineContext().ensureActive()
                    val newVersion = getEngineVersion()
                    // Only override default client rotation if updating yt-dlp alone did not advance version
                    if (prevVersion != null && prevVersion == newVersion) {
                        fallbackClients = "tv,web_safari,mweb"
                    }
                }
            }
            if (lastError != null) throw lastError

            val producedFile = findOutputFile(stagingDir, mediaType)
                ?: throw IOException("FFmpeg finished without producing the target media file.")

            onProgress(100, 0L, "Saving to device library…")
            mediaStoreExporter.exportToDeviceLibrary(
                sourceFile = producedFile,
                rawTitle = resolvedTitle,
                author = resolvedAuthor,
                qualityTag = qualityLabel,
                mediaType = mediaType
            )
        } finally {
            withContext(NonCancellable) {
                runCatching { stagingDir.deleteRecursively() }
            }
        }
    }

    fun cleanupJobStaging(jobId: String) {
        runCatching {
            val dir = File(File(appContext.cacheDir, "af_downloads"), jobId)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    fun cleanupStaleStagingDirs(maxAgeMs: Long = 12L * 60L * 60L * 1000L) {
        runCatching {
            val root = File(appContext.cacheDir, "af_downloads")
            if (!root.exists()) return
            val cutoff = System.currentTimeMillis() - maxAgeMs
            root.listFiles()?.forEach { child ->
                if (child.lastModified() < cutoff) {
                    child.deleteRecursively()
                }
            }
        }
    }

    private fun buildDownloadRequest(
        url: String,
        outputTemplate: String,
        mediaType: DownloadMediaType,
        targetHeight: Int,
        audioKbps: Int,
        extractorClients: String?
    ): YoutubeDLRequest = YoutubeDLRequest(url).apply {
        addOption("--no-playlist")
        addOption("--no-warnings")
        addOption("--newline")
        addOption("--socket-timeout", 25)
        addOption("--retries", 5)
        addOption("--fragment-retries", 5)
        addOption("--concurrent-fragments", 4)
        addOption("--add-metadata")
        if (!extractorClients.isNullOrBlank()) {
            addOption("--extractor-args", "youtube:player_client=$extractorClients")
        }
        addOption("-o", outputTemplate)

        if (mediaType == DownloadMediaType.VIDEO_MP4) {
            val formatSelector = if (targetHeight < 0) {
                DownloadFormatSelector.buildBestMaxQualitySelector()
            } else {
                DownloadFormatSelector.buildVideoFormatSelector(targetHeight)
            }
            addOption("-f", formatSelector)
            addOption("--merge-output-format", "mp4")
            addOption("--postprocessor-args", "Merger:-c:a aac")
        } else {
            addOption("-f", "bestaudio/best")
            addOption("-x")
            addOption("--audio-format", "mp3")
            addOption("--audio-quality", "${audioKbps.coerceIn(96, 320)}K")
            addOption("--embed-thumbnail")
        }
    }

    private fun executeWithProgress(
        request: YoutubeDLRequest,
        jobId: String,
        onProgress: (percent: Int, etaSec: Long, detail: String) -> Unit
    ) {
        var lastPercent = -1
        YoutubeDL.getInstance().execute(request, jobId) { progress, etaInSeconds, line ->
            val p = progress.toInt().coerceIn(0, 100)
            val trimmedLine = line.trim()
            val phaseDetail = when {
                trimmedLine.contains("[Merger]", ignoreCase = true) ||
                    trimmedLine.contains("Muxing", ignoreCase = true) -> "Muxing HD video & audio…"
                trimmedLine.contains("[ExtractAudio]", ignoreCase = true) -> "Converting audio to MP3…"
                trimmedLine.contains("EmbedThumbnail", ignoreCase = true) -> "Embedding album artwork…"
                trimmedLine.contains("[Metadata]", ignoreCase = true) -> "Writing media metadata…"
                p >= 100 -> "Finalizing media file…"
                p > 0 -> "Downloading ($p%)"
                else -> "Preparing stream…"
            }
            if (p != lastPercent || trimmedLine.contains("[")) {
                lastPercent = p
                onProgress(p, etaInSeconds, phaseDetail)
            }
        }
    }

    private fun isRecoverableExtractorError(error: Throwable): Boolean {
        val msg = error.message.orEmpty().lowercase(Locale.ROOT)
        return msg.contains("403") ||
            msg.contains("forbidden") ||
            msg.contains("nsig") ||
            msg.contains("signature") ||
            msg.contains("sabr") ||
            msg.contains("requested format is not available")
    }

    private fun isVersionKnownStale(version: String?): Boolean {
        if (version.isNullOrBlank()) return true
        return version.startsWith("2024.") ||
            version.startsWith("2025.") ||
            version < MIN_TRUSTED_YTDLP_VERSION
    }

    private fun findOutputFile(stagingDir: File, mediaType: DownloadMediaType): File? {
        val targetExt = if (mediaType == DownloadMediaType.VIDEO_MP4) "mp4" else "mp3"
        val files = stagingDir.listFiles()?.filter { f ->
            f.isFile &&
                f.length() > 0L &&
                !f.name.endsWith(".part", ignoreCase = true) &&
                !f.name.endsWith(".ytdl", ignoreCase = true)
        }.orEmpty()

        return files.firstOrNull { it.extension.equals(targetExt, ignoreCase = true) }
            ?: files.maxByOrNull { it.length() }
    }

    fun cancelProcess(jobId: String): Boolean = runCatching {
        YoutubeDL.getInstance().destroyProcessById(jobId)
    }.getOrDefault(false)

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ensureInitialized()) {
                throw IllegalStateException("Download engine initialization failed.")
            }
            updateMutex.withLock {
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel._STABLE
                )
                prefs.edit().putLong(KEY_LAST_AUTO_UPDATE_MS, System.currentTimeMillis()).apply()
                val ver = getEngineVersion()
                when (status) {
                    YoutubeDL.UpdateStatus.DONE ->
                        if (ver != null) "Updated extractor ($ver)" else "Extractor updated"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                        if (ver != null) "Already latest ($ver)" else "Already up to date"
                    null -> "Extractor check completed"
                }
            }
        }
    }

    companion object {
        private const val TAG = "AFDownloadEngine"
        private const val PREFS_NAME = "af_download_engine"
        private const val KEY_LAST_AUTO_UPDATE_MS = "last_auto_update_ms"
        private const val AUTO_UPDATE_INTERVAL_MS = 3L * 24L * 60L * 60L * 1000L
        private const val MIN_TRUSTED_YTDLP_VERSION = "2026.06"
    }
}
