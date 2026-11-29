package com.af.youtube.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.af.youtube.MainActivity
import com.af.youtube.R
import com.af.youtube.di.ContainerProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * WorkManager foreground worker that downloads video/MP3 streams via yt-dlp + FFmpeg,
 * updates progress notifications, handles OS cancellation cleanly, and exports output
 * to Google Photos / Gallery or Music via MediaStore.
 */
class MediaDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val notificationManager: NotificationManager by lazy {
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val videoUrl = inputData.getString(KEY_VIDEO_URL) ?: return Result.failure()
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "YouTube Video" }
        val author = inputData.getString(KEY_AUTHOR).orEmpty()
        val mediaTypeName = inputData.getString(KEY_MEDIA_TYPE) ?: DownloadMediaType.VIDEO_MP4.name
        val mediaType = runCatching { DownloadMediaType.valueOf(mediaTypeName) }
            .getOrDefault(DownloadMediaType.VIDEO_MP4)
        val targetHeight = inputData.getInt(KEY_TARGET_HEIGHT, 0)
        val audioKbps = inputData.getInt(KEY_AUDIO_KBPS, 320)
        val qualityLabel = inputData.getString(KEY_QUALITY_LABEL).orEmpty()

        val container = (applicationContext as? ContainerProvider)?.container ?: return Result.failure()
        val manager = container.downloadManager
        val engine = container.downloadEngine

        ensureChannels()
        val notifId = jobId.hashCode() and 0x7FFFFFFF

        setForeground(buildProgressForegroundInfo(notifId, title, 0, "Preparing stream…"))
        manager.updateTaskProgress(
            id = jobId,
            status = DownloadJobStatus.DOWNLOADING,
            progressPercent = 0,
            etaSeconds = -1L,
            detail = "Preparing stream…"
        )

        val cancelHook = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                CoroutineScope(Dispatchers.IO).launch {
                    engine.cancelProcess(jobId)
                }
            }
        }

        return try {
            var lastNotifTimeMs = 0L
            val exported = engine.downloadAndExport(
                jobId = jobId,
                rawUrl = videoUrl,
                fallbackTitle = title,
                fallbackAuthor = author,
                mediaType = mediaType,
                targetHeight = targetHeight,
                audioKbps = audioKbps,
                qualityLabel = qualityLabel
            ) { percent, eta, detail ->
                val nextStatus = if (percent >= 100 || detail.contains("Muxing") || detail.contains("Converting") || detail.contains("Saving")) {
                    DownloadJobStatus.PROCESSING
                } else {
                    DownloadJobStatus.DOWNLOADING
                }
                manager.updateTaskProgress(
                    id = jobId,
                    status = nextStatus,
                    progressPercent = percent,
                    etaSeconds = eta,
                    detail = detail
                )
                val now = System.currentTimeMillis()
                if (now - lastNotifTimeMs >= 450L || percent == 100) {
                    lastNotifTimeMs = now
                    notificationManager.notify(
                        notifId,
                        buildProgressNotification(notifId, title, percent, detail)
                    )
                }
            }

            manager.markCompleted(jobId, exported)
            postCompletionNotification(notifId + 1, title, exported)
            Result.success()
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                engine.cancelProcess(jobId)
                engine.cleanupJobStaging(jobId)
                manager.markCancelled(jobId)
            }
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Download worker failed for $jobId: ${e.message}", e)
            val errMsg = e.message?.takeIf { it.isNotBlank() } ?: "Download failed"
            manager.markFailed(jobId, errMsg)
            postErrorNotification(notifId + 1, title, errMsg)
            Result.failure()
        } finally {
            cancelHook?.dispose()
        }
    }

    private fun buildProgressForegroundInfo(
        notifId: Int,
        title: String,
        progress: Int,
        detail: String
    ): ForegroundInfo {
        val notification = buildProgressNotification(notifId, title, progress, detail)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private fun buildProgressNotification(
        notifId: Int,
        title: String,
        progress: Int,
        detail: String
    ): android.app.Notification {
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val openAppIntent = PendingIntent.getActivity(
            applicationContext,
            notifId,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(applicationContext, CHANNEL_PROGRESS_ID)
            .setSmallIcon(R.drawable.ic_stat_af_playback)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                applicationContext.getString(R.string.action_cancel),
                cancelIntent
            )
            .build()
    }

    private fun postCompletionNotification(
        notifId: Int,
        title: String,
        exported: ExportedMediaResult
    ) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(exported.uri, exported.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val contentPi = PendingIntent.getActivity(
            applicationContext,
            notifId,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = "${exported.displayLocation} · ${DownloadFormatSelector.formatByteSize(exported.byteSize)}"
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_COMPLETE_ID)
            .setSmallIcon(R.drawable.ic_stat_af_playback)
            .setContentTitle(exported.fileName)
            .setContentText(subtitle)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()
        notificationManager.notify(notifId, notification)
    }

    private fun postErrorNotification(notifId: Int, title: String, errorMsg: String) {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_COMPLETE_ID)
            .setSmallIcon(R.drawable.ic_stat_af_playback)
            .setContentTitle("Download failed: $title")
            .setContentText(errorMsg)
            .setAutoCancel(true)
            .build()
        notificationManager.notify(notifId, notification)
    }

    private fun ensureChannels() {
        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS_ID,
            applicationContext.getString(R.string.notification_channel_downloads),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = applicationContext.getString(R.string.notification_channel_downloads_desc)
            setShowBadge(false)
        }
        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE_ID,
            applicationContext.getString(R.string.notification_channel_downloads_done),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = applicationContext.getString(R.string.notification_channel_downloads_done_desc)
        }
        notificationManager.createNotificationChannel(progressChannel)
        notificationManager.createNotificationChannel(completeChannel)
    }

    companion object {
        private const val TAG = "AFDownloadWorker"
        private const val CHANNEL_PROGRESS_ID = "af_youtube_downloads"
        private const val CHANNEL_COMPLETE_ID = "af_youtube_downloads_done"

        const val KEY_JOB_ID = "job_id"
        const val KEY_VIDEO_URL = "video_url"
        const val KEY_TITLE = "title"
        const val KEY_AUTHOR = "author"
        const val KEY_MEDIA_TYPE = "media_type"
        const val KEY_TARGET_HEIGHT = "target_height"
        const val KEY_AUDIO_KBPS = "audio_kbps"
        const val KEY_QUALITY_LABEL = "quality_label"
    }
}
