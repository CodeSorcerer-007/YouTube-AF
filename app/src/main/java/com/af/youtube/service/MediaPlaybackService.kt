package com.af.youtube.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.af.youtube.MainActivity
import com.af.youtube.R
import com.af.youtube.di.ContainerProvider
import com.af.youtube.playback.PlaybackCommand
import com.af.youtube.playback.PlaybackManager
import com.af.youtube.playback.PlaybackSnapshot
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MediaPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSession: MediaSession? = null
    private var webPlayer: WebMediaPlayer? = null
    private var powerManager: PowerManager? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var currentVideoId = ""
    private var currentArtworkBytes: ByteArray? = null
    private var artworkFetchJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val becomingNoisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    private val screenStateFilter = IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_SCREEN_ON)
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
            }
        }
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            syncWakeLockForSnapshot(latestSnapshot)
        }
    }

    @Volatile
    private var latestSnapshot: PlaybackSnapshot = PlaybackSnapshot()

    override fun onCreate() {
        super.onCreate()
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AFYouTube:BackgroundAudio"
        )?.apply {
            setReferenceCounted(false)
        }

        (applicationContext as? ContainerProvider)?.container?.let { c ->
            latestSnapshot = c.playbackSessionManager.snapshotFlow.value
            currentArtworkBytes = c.artworkCache.getCached(latestSnapshot.videoId)
            currentVideoId = latestSnapshot.videoId
        }

        ensureNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build().apply {
                setSmallIcon(R.drawable.ic_stat_af_playback)
            }
        setMediaNotificationProvider(notificationProvider)

        val player = WebMediaPlayer(Looper.getMainLooper())
        webPlayer = player

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rewButton = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
            .setDisplayName(getString(R.string.media_rewind_10))
            .setSessionCommand(SessionCommand(CUSTOM_ACTION_REWIND_10, Bundle.EMPTY))
            .build()

        val fwdButton = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10)
            .setDisplayName(getString(R.string.media_forward_10))
            .setSessionCommand(SessionCommand(CUSTOM_ACTION_FORWARD_10, Bundle.EMPTY))
            .build()

        mediaSession = MediaSession.Builder(this, player)
            .setId("AFYouTubeMedia3Session")
            .setSessionActivity(sessionActivity)
            .setCustomLayout(listOf(rewButton, fwdButton))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(SessionCommand(CUSTOM_ACTION_REWIND_10, Bundle.EMPTY))
                        .add(SessionCommand(CUSTOM_ACTION_FORWARD_10, Bundle.EMPTY))
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        CUSTOM_ACTION_REWIND_10 -> {
                            PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(-10_000L))
                        }
                        CUSTOM_ACTION_FORWARD_10 -> {
                            PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(10_000L))
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()

        ContextCompat.registerReceiver(
            this,
            becomingNoisyReceiver,
            becomingNoisyFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            screenStateFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        observePlaybackSnapshot()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private fun buildServiceNotification(): android.app.Notification {
        val snap = latestSnapshot
        val title = snap.title.ifBlank { getString(R.string.app_name) }
        val text = if (snap.isActive && snap.author.isNotBlank()) {
            snap.author
        } else {
            getString(R.string.notification_channel_playback)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_af_playback)
            .setContentTitle(title)
            .setContentText(text)
            .setSilent(true)
            .setOngoing(snap.isPlaying)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlaybackAndService()
                return START_NOT_STICKY
            }
            ACTION_ENSURE_STARTED -> {
                (applicationContext as? ContainerProvider)?.container?.playbackSessionManager?.snapshotFlow?.value?.let {
                    latestSnapshot = it
                    syncWakeLockForSnapshot(it)
                }
                startForeground(NOTIFICATION_ID, buildServiceNotification())
                webPlayer?.notifyStateChanged()
            }
            Intent.ACTION_MEDIA_BUTTON -> {
                if (!PlaybackManager.hasActiveController() || !latestSnapshot.isActive) {
                    startForeground(NOTIFICATION_ID, buildServiceNotification())
                    stopPlaybackAndService()
                    return START_NOT_STICKY
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // WebView playback runs inside MainActivity; stop service on task swipe to prevent zombie notifications.
        stopPlaybackAndService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        releaseWakeLock()
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        runCatching { unregisterReceiver(screenStateReceiver) }
        artworkFetchJob?.cancel()
        sleepTimerJob?.cancel()
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        webPlayer = null
        super.onDestroy()
    }

    private fun observePlaybackSnapshot() {
        val provider = applicationContext as? ContainerProvider ?: return
        val sessionManager = provider.container.playbackSessionManager
        val artworkCache = provider.container.artworkCache

        serviceScope.launch {
            var lastNotificationSignature = ""
            var lastNotifiedPositionMs = 0L
            var lastNotifiedElapsedMs = 0L
            sessionManager.snapshotFlow.collectLatest { snap ->
                latestSnapshot = snap
                syncWakeLockForSnapshot(snap)
                scheduleSleepTimerIfNeeded(snap)

                if (snap.videoId.isBlank()) {
                    artworkFetchJob?.cancel()
                    artworkFetchJob = null
                    currentVideoId = ""
                    currentArtworkBytes = null
                } else {
                    val videoChanged = snap.videoId != currentVideoId
                    if (videoChanged) {
                        currentVideoId = snap.videoId
                        currentArtworkBytes = artworkCache.getCached(snap.videoId)
                        artworkFetchJob?.cancel()
                    }
                    if (currentArtworkBytes == null && artworkFetchJob?.isActive != true) {
                        val targetId = snap.videoId
                        artworkFetchJob = serviceScope.launch {
                            val fetched = artworkCache.fetchArtworkBytes(targetId)
                            if (fetched != null && currentVideoId == targetId) {
                                currentArtworkBytes = fetched
                                webPlayer?.notifyStateChanged()
                            }
                        }
                    }
                }

                val nowElapsed = SystemClock.elapsedRealtime()
                val projectedPos = if (snap.isPlaying && lastNotifiedElapsedMs > 0L) {
                    lastNotifiedPositionMs + ((nowElapsed - lastNotifiedElapsedMs).coerceAtLeast(0L) * snap.playbackSpeed).toLong()
                } else {
                    lastNotifiedPositionMs
                }
                val positionJumped = kotlin.math.abs(snap.positionMs - projectedPos) > 2_000L

                val sig = "${snap.isActive}|${snap.isPlaying}|${snap.videoId}|${snap.title}|${snap.author}|${snap.durationMs}|${snap.playbackSpeed}"
                if (sig != lastNotificationSignature || positionJumped) {
                    lastNotificationSignature = sig
                    lastNotifiedPositionMs = snap.positionMs
                    lastNotifiedElapsedMs = nowElapsed
                    webPlayer?.notifyStateChanged()
                }
            }
        }
    }

    private fun scheduleSleepTimerIfNeeded(snap: PlaybackSnapshot) {
        sleepTimerJob?.cancel()
        val endEpoch = snap.sleepTimerEndEpochMs ?: return
        val remainingMs = (endEpoch - System.currentTimeMillis()).coerceAtLeast(0L)
        val provider = applicationContext as? ContainerProvider
        sleepTimerJob = serviceScope.launch {
            delay(remainingMs)
            PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
            provider?.container?.playbackSessionManager?.setSleepTimer(com.af.youtube.playback.SleepTimerOption.OFF)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_playback_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun syncWakeLockForSnapshot(snap: PlaybackSnapshot) {
        val isScreenOff = powerManager?.isInteractive == false
        val needsWakeLock = snap.isActive && snap.isPlaying && isScreenOff
        if (needsWakeLock) {
            try {
                // Non-refcounted acquire extends timeout cleanly for long (>3h) background playback sessions
                wakeLock?.acquire(3 * 60 * 60 * 1000L)
            } catch (_: Exception) { }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) { }
    }

    private fun stopPlaybackAndService() {
        releaseWakeLock()
        val provider = applicationContext as? ContainerProvider
        provider?.container?.playbackSessionManager?.clearSession()
        PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private inner class WebMediaPlayer(looper: Looper) : SimpleBasePlayer(looper) {

        fun notifyStateChanged() {
            invalidateState()
        }

        override fun getState(): State {
            val snap = latestSnapshot
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(snap.title.ifBlank { getString(R.string.app_full_name) })
                .setArtist(snap.author.ifBlank { getString(R.string.app_name) })
                .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)

            currentArtworkBytes?.let { bytes ->
                metadataBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }

            val mediaMetadata = metadataBuilder.build()
            val mediaItem = MediaItem.Builder()
                .setMediaId(snap.videoId.ifBlank { "af_active_stream" })
                .setMediaMetadata(mediaMetadata)
                .build()

            val durationUs = if (snap.durationMs > 0L) snap.durationMs * 1000L else C.TIME_UNSET
            val itemData = MediaItemData.Builder(snap.videoId.ifBlank { "af_active_stream" })
                .setMediaItem(mediaItem)
                .setMediaMetadata(mediaMetadata)
                .setDurationUs(durationUs)
                .setIsSeekable(snap.durationMs > 0L)
                .build()

            val commands = Player.Commands.Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_PREPARE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_BACK,
                    Player.COMMAND_SEEK_FORWARD,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SET_SPEED_AND_PITCH,
                    Player.COMMAND_SET_VOLUME,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_METADATA
                )
                .build()

            return State.Builder()
                .setAvailableCommands(commands)
                .setPlayWhenReady(snap.isPlaying, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(if (snap.isActive) Player.STATE_READY else Player.STATE_IDLE)
                .setPlaylist(listOf(itemData))
                .setCurrentMediaItemIndex(0)
                .setSeekBackIncrementMs(10_000L)
                .setSeekForwardIncrementMs(10_000L)
                .setContentPositionMs { latestSnapshot.estimatedPositionMs() }
                .setPlaybackParameters(PlaybackParameters(snap.playbackSpeed))
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            PlaybackManager.dispatchCommand(if (playWhenReady) PlaybackCommand.Play else PlaybackCommand.Pause)
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int
        ): ListenableFuture<*> {
            when (seekCommand) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                    PlaybackManager.dispatchCommand(PlaybackCommand.Next)
                }
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                    PlaybackManager.dispatchCommand(PlaybackCommand.Previous)
                }
                Player.COMMAND_SEEK_BACK -> {
                    PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(-10_000L))
                }
                Player.COMMAND_SEEK_FORWARD -> {
                    PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(10_000L))
                }
                else -> {
                    if (positionMs != C.TIME_UNSET) {
                        PlaybackManager.dispatchCommand(PlaybackCommand.SeekTo(positionMs))
                    }
                }
            }
            return Futures.immediateVoidFuture()
        }

        override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> {
            PlaybackManager.dispatchCommand(PlaybackCommand.SetSpeed(playbackParameters.speed))
            return Futures.immediateVoidFuture()
        }

        override fun handleSetVolume(volume: Float): ListenableFuture<*> {
            PlaybackManager.dispatchCommand(PlaybackCommand.SetVolumeMultiplier(volume))
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            stopPlaybackAndService()
            return Futures.immediateVoidFuture()
        }
    }

    companion object {
        const val CHANNEL_ID = "af_playback_channel"
        const val NOTIFICATION_ID = 2026
        const val ACTION_STOP = "com.af.youtube.service.ACTION_STOP"
        const val ACTION_ENSURE_STARTED = "com.af.youtube.service.ACTION_ENSURE_STARTED"
        const val CUSTOM_ACTION_REWIND_10 = "com.af.youtube.session.REWIND_10"
        const val CUSTOM_ACTION_FORWARD_10 = "com.af.youtube.session.FORWARD_10"
    }
}
