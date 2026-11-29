package com.af.youtube.download

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume

data class ExportedMediaResult(
    val uri: Uri,
    val fileName: String,
    val displayLocation: String,
    val byteSize: Long,
    val mimeType: String
)

/**
 * Exports completed MP4 videos and MP3 audio tracks into Android's shared MediaStore library
 * so saved files appear immediately inside Google Photos / Gallery and system Music apps.
 */
class MediaStoreExporter(private val context: Context) {

    private val appContext = context.applicationContext

    fun hasRequiredStoragePermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun exportToDeviceLibrary(
        sourceFile: File,
        rawTitle: String,
        author: String,
        qualityTag: String,
        mediaType: DownloadMediaType
    ): ExportedMediaResult = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            throw IOException("Downloaded media file is missing or empty.")
        }

        val cleanBase = DownloadFormatSelector.sanitizeFileName(rawTitle)
        val cleanTag = DownloadFormatSelector.sanitizeFileName(qualityTag, maxChars = 24)
        val ext = if (mediaType == DownloadMediaType.VIDEO_MP4) "mp4" else "mp3"
        val mime = if (mediaType == DownloadMediaType.VIDEO_MP4) "video/mp4" else "audio/mpeg"
        val baseWithTag = if (cleanTag.isNotEmpty() && !cleanBase.contains(cleanTag, ignoreCase = true)) {
            "$cleanBase ($cleanTag)"
        } else {
            cleanBase
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportScopedMediaStore(sourceFile, baseWithTag, rawTitle, author, ext, mime, mediaType)
        } else {
            exportLegacyPublicMedia(sourceFile, baseWithTag, ext, mime, mediaType)
        }
    }

    private fun exportScopedMediaStore(
        sourceFile: File,
        baseName: String,
        rawTitle: String,
        author: String,
        ext: String,
        mime: String,
        mediaType: DownloadMediaType
    ): ExportedMediaResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw IllegalStateException("Scoped MediaStore called on < Q")
        }

        val resolver = appContext.contentResolver
        val isVideo = mediaType == DownloadMediaType.VIDEO_MP4
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val basePublicDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
        val relativePath = "$basePublicDir/$SUBFOLDER_NAME"
        val targetFileName = "$baseName.$ext"
        val nowSec = System.currentTimeMillis() / 1000L

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, targetFileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.DATE_ADDED, nowSec)
            put(MediaStore.MediaColumns.DATE_MODIFIED, nowSec)
            put(MediaStore.MediaColumns.TITLE, rawTitle.ifBlank { baseName })
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (isVideo) {
                put(MediaStore.Video.Media.DATE_TAKEN, nowSec * 1000L)
            } else {
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                if (author.isNotBlank()) {
                    put(MediaStore.Audio.Media.ARTIST, author)
                }
            }
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IOException("Unable to create MediaStore destination in $relativePath.")

        try {
            resolver.openOutputStream(itemUri, "w")?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
                output.flush()
            } ?: throw IOException("Unable to open output stream for $itemUri.")

            val finalizeValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, finalizeValues, null, null)

            return ExportedMediaResult(
                uri = itemUri,
                fileName = targetFileName,
                displayLocation = if (isVideo) "Gallery · Movies/$SUBFOLDER_NAME" else "Music/$SUBFOLDER_NAME",
                byteSize = sourceFile.length(),
                mimeType = mime
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun exportLegacyPublicMedia(
        sourceFile: File,
        baseName: String,
        ext: String,
        mime: String,
        mediaType: DownloadMediaType
    ): ExportedMediaResult {
        if (!hasRequiredStoragePermission()) {
            throw SecurityException("Storage permission is required on Android 8–9 to save to Gallery/Music.")
        }

        val isVideo = mediaType == DownloadMediaType.VIDEO_MP4
        val rootDir = Environment.getExternalStoragePublicDirectory(
            if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
        )
        val destDir = File(rootDir, SUBFOLDER_NAME)
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw IOException("Failed to create folder ${destDir.absolutePath}")
        }

        var candidate = File(destDir, "$baseName.$ext")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(destDir, "${baseName}_$counter.$ext")
            counter++
        }

        sourceFile.inputStream().use { input ->
            candidate.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }

        val scannedUri = scanFileBlocking(candidate.absolutePath, mime) ?: Uri.fromFile(candidate)
        return ExportedMediaResult(
            uri = scannedUri,
            fileName = candidate.name,
            displayLocation = if (isVideo) "Gallery · Movies/$SUBFOLDER_NAME" else "Music/$SUBFOLDER_NAME",
            byteSize = candidate.length(),
            mimeType = mime
        )
    }

    private suspend fun scanFileBlocking(path: String, mimeType: String): Uri? =
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(path),
                arrayOf(mimeType)
            ) { _, uri ->
                if (cont.isActive) {
                    cont.resume(uri)
                }
            }
        }

    companion object {
        const val SUBFOLDER_NAME = "AF YouTube"
    }
}
