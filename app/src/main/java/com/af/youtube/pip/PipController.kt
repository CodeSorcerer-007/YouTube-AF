package com.af.youtube.pip

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.util.Rational
import androidx.activity.ComponentActivity
import com.af.youtube.R
import com.af.youtube.service.MediaActionReceiver

/**
 * Encapsulates all Picture-in-Picture lifecycle logic, keeping [ComponentActivity] lean.
 *
 * Usage:
 * ```
 *   private lateinit var pipController: PipController
 *   // In onCreate after setContent:
 *   pipController = PipController(this).also { pip ->
 *       pip.onModeChanged = { isInPip -> isInPipModeState.value = isInPip }
 *   }
 * ```
 */
class PipController(private val activity: ComponentActivity) {

    private val isPipSupported: Boolean by lazy {
        activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private var isVideoPlaying = false
    private var isVerticalVideo = false
    private var playerBoundsRect: Rect? = null

    // De-bounce: only call setPictureInPictureParams when state actually changes.
    private var lastPipPlayingState: Boolean? = null
    private var lastPipVerticalState: Boolean? = null
    private var lastPipRect: Rect? = null

    /** Listener fired when PiP mode actually changes; activity uses it to update Compose state. */
    var onModeChanged: ((isInPip: Boolean) -> Unit)? = null

    fun updatePlaybackState(playing: Boolean, vertical: Boolean) {
        isVideoPlaying = playing
        isVerticalVideo = vertical
        updatePipParams()
    }

    /** Accepts nullable Rect so the caller lambda doesn't need to null-check. */
    fun updatePlayerRect(rect: Rect?) {
        if (rect != null && rect != playerBoundsRect) {
            playerBoundsRect = rect
            updatePipParams()
        }
    }

    fun clearState() {
        isVideoPlaying = false
        updatePipParams()
    }

    /** Called from [ComponentActivity.onUserLeaveHint]. */
    fun onUserLeaveHint(powerManager: PowerManager?) {
        if (!isPipSupported || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val screenInteractive = powerManager?.isInteractive != false
        if (isVideoPlaying && screenInteractive && !activity.isInPictureInPictureMode) {
            enterPipMode()
        }
    }

    /** Called from [ComponentActivity.onPictureInPictureModeChanged]. */
    fun onPictureModeChanged(isInPip: Boolean) {
        onModeChanged?.invoke(isInPip)
    }

    fun enterPipMode() {
        if (!isPipSupported) return
        try {
            activity.enterPictureInPictureMode(buildPipParams())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enter PiP: ${e.message}")
        }
    }

    private fun updatePipParams() {
        if (!isPipSupported) return
        if (lastPipPlayingState == isVideoPlaying &&
            lastPipVerticalState == isVerticalVideo &&
            lastPipRect == playerBoundsRect
        ) return
        lastPipPlayingState = isVideoPlaying
        lastPipVerticalState = isVerticalVideo
        lastPipRect = playerBoundsRect?.let { Rect(it) }
        try {
            activity.setPictureInPictureParams(buildPipParams())
        } catch (e: Exception) {
            Log.w(TAG, "PiP params update error: ${e.message}")
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(if (isVerticalVideo) Rational(9, 16) else Rational(16, 9))

        playerBoundsRect?.let { rect ->
            if (!rect.isEmpty) builder.setSourceRectHint(rect)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isVideoPlaying)
            builder.setSeamlessResizeEnabled(true)
        }

        val rewIntent = Intent(activity, MediaActionReceiver::class.java).apply {
            action = MediaActionReceiver.ACTION_REWIND_10
        }
        val rewPending = PendingIntent.getBroadcast(
            activity, 11, rewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isVideoPlaying) MediaActionReceiver.ACTION_PAUSE else MediaActionReceiver.ACTION_PLAY
        val toggleIcon = if (isVideoPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play
        val toggleLabel = activity.getString(if (isVideoPlaying) R.string.media_pause else R.string.media_play)
        val togglePending = PendingIntent.getBroadcast(
            activity, 12,
            Intent(activity, MediaActionReceiver::class.java).apply { action = toggleAction },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fwdIntent = Intent(activity, MediaActionReceiver::class.java).apply {
            action = MediaActionReceiver.ACTION_FORWARD_10
        }
        val fwdPending = PendingIntent.getBroadcast(
            activity, 13, fwdIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        builder.setActions(
            listOf(
                RemoteAction(
                    Icon.createWithResource(activity, R.drawable.ic_pip_rewind_10),
                    activity.getString(R.string.media_rewind_10),
                    activity.getString(R.string.media_rewind_10),
                    rewPending
                ),
                RemoteAction(
                    Icon.createWithResource(activity, toggleIcon),
                    toggleLabel,
                    toggleLabel,
                    togglePending
                ),
                RemoteAction(
                    Icon.createWithResource(activity, R.drawable.ic_pip_forward_10),
                    activity.getString(R.string.media_forward_10),
                    activity.getString(R.string.media_forward_10),
                    fwdPending
                )
            )
        )
        return builder.build()
    }

    companion object {
        private const val TAG = "AFPipController"
    }
}
