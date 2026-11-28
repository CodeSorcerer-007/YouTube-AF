package com.af.youtube.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.af.youtube.MainActivity
import com.af.youtube.playback.PlaybackCommand
import com.af.youtube.playback.PlaybackManager
import com.af.youtube.R

class MediaPlaybackService : Service() {

    private var notificationManager: NotificationManager? = null
    private var isForeground = false
    private var lastTitle = "Ad-Free YouTube"
    private var lastArtist = "AF YouTube"
    private var lastIsPlaying = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_NOT_STICKY

        val action = intent.action
        val title = intent.getStringExtra(EXTRA_TITLE) ?: lastTitle
        val artist = intent.getStringExtra(EXTRA_ARTIST) ?: lastArtist
        val isPlaying = if (intent.hasExtra(EXTRA_IS_PLAYING)) {
            intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
        } else {
            lastIsPlaying
        }

        lastTitle = title
        lastArtist = artist
        lastIsPlaying = isPlaying

        when (action) {
            ACTION_STOP -> {
                stopForegroundService()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PLAY -> {
                PlaybackManager.dispatchCommand(PlaybackCommand.Play)
                lastIsPlaying = true
            }
            ACTION_PAUSE -> {
                PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
                lastIsPlaying = false
            }
            ACTION_NEXT -> {
                PlaybackManager.dispatchCommand(PlaybackCommand.Next)
            }
            ACTION_PREV -> {
                PlaybackManager.dispatchCommand(PlaybackCommand.Previous)
            }
        }

        updateNotification(lastTitle, lastArtist, lastIsPlaying)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        stopForegroundService()
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AF YouTube Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls background audio and video playback for A/F YouTube"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(title: String, artist: String, isPlaying: Boolean) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Previous Action
        val prevIntent = Intent(this, MediaActionReceiver::class.java).apply { action = MediaActionReceiver.ACTION_PREV }
        val prevPendingIntent = PendingIntent.getBroadcast(
            this,
            1,
            prevIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Play/Pause Action
        val toggleActionName = if (isPlaying) MediaActionReceiver.ACTION_PAUSE else MediaActionReceiver.ACTION_PLAY
        val toggleIntent = Intent(this, MediaActionReceiver::class.java).apply { action = toggleActionName }
        val togglePendingIntent = PendingIntent.getBroadcast(
            this,
            2,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Next Action
        val nextIntent = Intent(this, MediaActionReceiver::class.java).apply { action = MediaActionReceiver.ACTION_NEXT }
        val nextPendingIntent = PendingIntent.getBroadcast(
            this,
            3,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = Notification.Builder(this, CHANNEL_ID)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Pause" else "Play"

        val prevAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            "Previous",
            prevPendingIntent
        ).build()

        val toggleAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, playPauseIcon),
            playPauseTitle,
            togglePendingIntent
        ).build()

        val nextAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "Next",
            nextPendingIntent
        ).build()

        builder.setContentTitle(title.ifEmpty { "Ad-Free YouTube" })
            .setContentText(artist.ifEmpty { "AF YouTube" })
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(contentPendingIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .addAction(prevAction)
            .addAction(toggleAction)
            .addAction(nextAction)

        val mediaSessionToken = PlaybackManager.getMediaSessionToken()
        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        if (mediaSessionToken != null) {
            mediaStyle.setMediaSession(mediaSessionToken)
        }
        builder.style = mediaStyle

        val notification = builder.build()

        if (isPlaying) {
            if (!isForeground) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    isForeground = true
                } catch (e: Exception) {
                    Log.w("AFPlaybackService", "startForeground failed: ${e.message}")
                    notificationManager?.notify(NOTIFICATION_ID, notification)
                }
            } else {
                notificationManager?.notify(NOTIFICATION_ID, notification)
            }
        } else {
            if (isForeground) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_DETACH)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(false)
                }
                isForeground = false
            }
            notificationManager?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundService() {
        if (isForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            isForeground = false
        }
        notificationManager?.cancel(NOTIFICATION_ID)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopForegroundService()
    }

    companion object {
        const val CHANNEL_ID = "af_playback_channel"
        const val NOTIFICATION_ID = 2026

        const val ACTION_PLAY = "com.af.youtube.service.ACTION_PLAY"
        const val ACTION_PAUSE = "com.af.youtube.service.ACTION_PAUSE"
        const val ACTION_STOP = "com.af.youtube.service.ACTION_STOP"
        const val ACTION_NEXT = "com.af.youtube.service.ACTION_NEXT"
        const val ACTION_PREV = "com.af.youtube.service.ACTION_PREV"
        const val ACTION_UPDATE_STATE = "com.af.youtube.service.ACTION_UPDATE_STATE"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_POSITION = "extra_position"
        const val EXTRA_DURATION = "extra_duration"
    }
}
