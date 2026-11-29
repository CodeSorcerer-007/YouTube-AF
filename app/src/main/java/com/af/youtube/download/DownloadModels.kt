package com.af.youtube.download

import com.yausername.youtubedl_android.mapper.VideoFormat
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class DownloadMediaType {
    VIDEO_MP4,
    AUDIO_MP3
}

enum class AudioQualityPreset(
    val kbps: Int,
    val title: String,
    val subtitle: String
) {
    STUDIO_320(320, "320 kbps · Studio MP3", "Maximum MP3 clarity with cover art & tags"),
    HIGH_192(192, "192 kbps · High MP3", "Balanced clarity and storage footprint"),
    COMPACT_128(128, "128 kbps · Compact MP3", "Fast downloads for lectures and podcasts")
}

data class VideoQualityOption(
    val height: Int,
    val fps: Int,
    val codecLabel: String,
    val estimatedBytes: Long,
    val width: Int = 0
) {
    val isVertical: Boolean
        get() = width in 1 until height

    val displayResolution: Int
        get() = if (isVertical) width else height

    val label: String
        get() {
            val base = when {
                displayResolution >= 2160 -> "${displayResolution}p · 4K"
                displayResolution >= 1440 -> "${displayResolution}p · 2K"
                displayResolution >= 1080 -> "${displayResolution}p · Full HD"
                displayResolution >= 720 -> "${displayResolution}p · HD"
                else -> "${displayResolution}p"
            }
            return if (isVertical) "$base · Portrait" else base
        }

    val detailLine: String
        get() = buildString {
            append(codecLabel)
            if (fps >= 48) {
                append(" · ").append(fps).append("fps")
            }
            if (estimatedBytes > 0L) {
                append(" · ~").append(DownloadFormatSelector.formatByteSize(estimatedBytes))
            }
        }
}

enum class VideoQualityPreset(
    val height: Int,
    val title: String,
    val subtitle: String,
    val isHd: Boolean
) {
    FULL_HD_1080(1080, "1080p · Full HD", "Crisp clarity · Gallery & social ready", true),
    HD_720(720, "720p · HD", "Standard HD · Fast download & low data", true),
    SD_480(480, "480p · Standard", "Smooth playback · Low storage footprint", false),
    COMPACT_360(360, "360p · Compact", "Minimal data usage · Instant download", false);
}

data class StreamProbeResult(
    val videoUrl: String,
    val videoId: String,
    val title: String,
    val author: String,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
    val videoOptions: List<VideoQualityOption>,
    val engineVersion: String?
)

enum class DownloadJobStatus {
    QUEUED,
    FETCHING,
    DOWNLOADING,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    val isActive: Boolean
        get() = !isTerminal
}

data class DownloadTaskState(
    val id: String,
    val videoUrl: String,
    val title: String,
    val author: String,
    val mediaType: DownloadMediaType,
    val qualityLabel: String,
    val targetHeight: Int = 0,
    val audioKbps: Int = 320,
    val status: DownloadJobStatus = DownloadJobStatus.QUEUED,
    val progressPercent: Int = 0,
    val etaSeconds: Long = -1L,
    val statusDetail: String = "",
    val outputUriString: String? = null,
    val fileName: String? = null,
    val displayLocation: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

sealed interface StreamProbeUiState {
    data object Idle : StreamProbeUiState
    data class Loading(val url: String) : StreamProbeUiState
    data class Ready(val result: StreamProbeResult) : StreamProbeUiState
    data class Error(val url: String, val message: String) : StreamProbeUiState
}

/**
 * Pure stream resolution, format selection, filename sanitization, and size estimation utilities.
 */
object DownloadFormatSelector {

    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val WHITESPACE_RUN = Regex("""\s+""")

    fun normalizeYouTubeDownloadUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val host = parsed.host?.lowercase(Locale.ROOT) ?: return null
        val isTrustedYouTube = host == "youtu.be" ||
            host == "youtube.com" ||
            host.endsWith(".youtube.com")
        if (!isTrustedYouTube) return null

        val filteredQuery = parsed.rawQuery
            ?.split('&')
            ?.filter { param ->
                val eq = param.indexOf('=')
                val rawKey = if (eq >= 0) param.substring(0, eq) else param
                val key = runCatching {
                    URLDecoder.decode(rawKey, StandardCharsets.UTF_8.name())
                }.getOrDefault(rawKey)
                key.isNotEmpty() && key != "si" && key != "pp"
            }
            ?.joinToString("&")
            ?.takeIf { it.isNotEmpty() }

        return URI(
            "https",
            parsed.rawUserInfo,
            parsed.host,
            parsed.port,
            parsed.rawPath,
            filteredQuery,
            null
        ).let { rebuilt ->
            // Reconstruct without re-encoding already raw path/query
            buildString {
                append("https://").append(parsed.host)
                if (parsed.port > 0) append(':').append(parsed.port)
                append(rebuilt.rawPath ?: parsed.rawPath.orEmpty())
                if (filteredQuery != null) append('?').append(filteredQuery)
            }
        }
    }

    fun isDownloadableYouTubePage(rawUrl: String?): Boolean {
        val normalized = normalizeYouTubeDownloadUrl(rawUrl) ?: return false
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path.orEmpty()
        val hasVParam = uri.rawQuery
            ?.split('&')
            ?.any { p ->
                val eq = p.indexOf('=')
                eq > 0 && p.substring(0, eq) == "v" && p.substring(eq + 1).isNotBlank()
            } == true
        return hasVParam ||
            path.startsWith("/shorts/") ||
            (host == "youtu.be" && path.length > 1)
    }

    fun resolveVideoOptions(
        formats: List<VideoFormat>?,
        durationSeconds: Int = 0
    ): List<VideoQualityOption> {
        if (formats.isNullOrEmpty()) return emptyList()

        val bestAudioBytes = formats.asSequence()
            .filter { f ->
                val vcodec = f.vcodec.orEmpty()
                val acodec = f.acodec.orEmpty()
                (vcodec == "none" || vcodec.isEmpty()) && acodec.isNotEmpty() && acodec != "none"
            }
            .maxByOrNull { f ->
                val scoreCodec = if (f.acodec.orEmpty().startsWith("mp4a")) 10_000L else 0L
                scoreCodec + f.abr.coerceAtLeast(f.tbr).toLong()
            }
            ?.let { estimateStreamBytes(it, durationSeconds) }
            ?: 0L

        val grouped = LinkedHashMap<Int, VideoFormat>()
        val candidates = formats.filter { f ->
            val vcodec = f.vcodec.orEmpty()
            val ext = f.ext.orEmpty().lowercase(Locale.ROOT)
            f.height >= 144 &&
                ext != "mhtml" &&
                vcodec.isNotEmpty() &&
                vcodec != "none"
        }

        for (fmt in candidates) {
            val h = fmt.height
            val current = grouped[h]
            if (current == null || scoreVideoFormat(fmt) > scoreVideoFormat(current)) {
                grouped[h] = fmt
            }
        }

        return grouped.entries
            .sortedByDescending { it.key }
            .map { (height, fmt) ->
                val videoBytes = estimateStreamBytes(fmt, durationSeconds)
                val needsAudioMerge = fmt.acodec.isNullOrBlank() || fmt.acodec == "none"
                val totalEstimate = if (videoBytes > 0L && needsAudioMerge) {
                    videoBytes + bestAudioBytes
                } else {
                    videoBytes
                }
                VideoQualityOption(
                    height = height,
                    fps = fmt.fps,
                    codecLabel = if (fmt.vcodec.orEmpty().startsWith("avc1")) "MP4 · H.264" else "MP4",
                    estimatedBytes = totalEstimate,
                    width = fmt.width
                )
            }
    }

    private fun scoreVideoFormat(fmt: VideoFormat): Long {
        val vcodec = fmt.vcodec.orEmpty().lowercase(Locale.ROOT)
        val ext = fmt.ext.orEmpty().lowercase(Locale.ROOT)
        val shortEdge = if (fmt.width > 0) minOf(fmt.width, fmt.height) else fmt.height
        var score = 0L
        // Prefer H.264 (avc1) up to 1080p short-edge for fast zero-transcode Gallery/Photos compatibility
        if (shortEdge <= 1080 && vcodec.startsWith("avc1")) score += 100_000L
        else if (vcodec.startsWith("vp9") || vcodec.startsWith("vp09")) score += 60_000L
        else if (vcodec.startsWith("av01")) score += 45_000L
        if (ext == "mp4") score += 10_000L
        score += fmt.fps.coerceAtLeast(0) * 100L
        score += fmt.tbr.coerceAtLeast(0).toLong()
        return score
    }

    private fun estimateStreamBytes(fmt: VideoFormat, durationSeconds: Int): Long {
        if (fmt.fileSize > 0L) return fmt.fileSize
        if (fmt.fileSizeApproximate > 0L) return fmt.fileSizeApproximate
        if (durationSeconds > 0 && fmt.tbr > 0) {
            return (fmt.tbr.toLong() * 1000L / 8L) * durationSeconds.toLong()
        }
        return 0L
    }

    fun buildVideoFormatSelector(targetHeight: Int): String {
        if (targetHeight <= 0) {
            return "bestvideo[vcodec^=avc1][height<=1080]+bestaudio[acodec^=mp4a]/" +
                "bestvideo[ext=mp4]+bestaudio[ext=m4a]/" +
                "bestvideo+bestaudio[acodec^=mp4a]/" +
                "bestvideo+bestaudio/best"
        }
        return if (targetHeight <= 1080) {
            "bestvideo[height=${targetHeight}][vcodec^=avc1]+bestaudio[acodec^=mp4a]/" +
                "bestvideo[height<=${targetHeight}][vcodec^=avc1]+bestaudio[acodec^=mp4a]/" +
                "bestvideo[height=${targetHeight}][ext=mp4]+bestaudio[ext=m4a]/" +
                "bestvideo[height=${targetHeight}]+bestaudio[acodec^=mp4a]/" +
                "bestvideo[height=${targetHeight}]+bestaudio/" +
                "bestvideo[height<=${targetHeight}]+bestaudio/" +
                "best[height<=${targetHeight}]/best"
        } else {
            "bestvideo[height=${targetHeight}][vcodec^=vp9]+bestaudio[acodec^=mp4a]/" +
                "bestvideo[height=${targetHeight}][ext=mp4]+bestaudio[ext=m4a]/" +
                "bestvideo[height=${targetHeight}]+bestaudio[acodec^=mp4a]/" +
                "bestvideo[height=${targetHeight}]+bestaudio/" +
                "bestvideo[height<=${targetHeight}]+bestaudio/" +
                "best[height<=${targetHeight}]/best"
        }
    }

    fun buildBestMaxQualitySelector(): String =
        "bestvideo[height<=1080][vcodec^=avc1]+bestaudio[acodec^=mp4a]/" +
            "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/" +
            "bestvideo[height<=1080]+bestaudio[acodec^=mp4a]/" +
            "bestvideo[height<=1080]+bestaudio/" +
            "best[height<=1080]/best"

    fun sanitizeFileName(raw: String, maxChars: Int = 72): String {
        val cleaned = raw
            .replace(INVALID_FILENAME_CHARS, " ")
            .replace(WHITESPACE_RUN, " ")
            .trim()
            .trim('.')
        if (cleaned.isEmpty()) return "AF_YouTube_Media"
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars).trimEnd()
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }
}
