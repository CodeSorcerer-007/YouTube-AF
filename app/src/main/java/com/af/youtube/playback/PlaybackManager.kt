package com.af.youtube.playback

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

sealed interface PlaybackCommand {
    data object Play : PlaybackCommand
    data object Pause : PlaybackCommand
    data object TogglePlay : PlaybackCommand
    data object Next : PlaybackCommand
    data object Previous : PlaybackCommand
    data class SeekTo(val positionMs: Long) : PlaybackCommand
    data class SeekRelative(val deltaMs: Long) : PlaybackCommand
    data class SetSpeed(val speed: Float) : PlaybackCommand
    data class SetVolumeMultiplier(val volume: Float) : PlaybackCommand
}

interface PlaybackController {
    fun executeCommand(command: PlaybackCommand)
    fun trimMemory(level: Int)
}

enum class SleepTimerOption(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MINUTES_15("15 min", 15),
    MINUTES_30("30 min", 30),
    MINUTES_45("45 min", 45),
    MINUTES_60("60 min", 60),
    END_OF_VIDEO("End of video", -1)
}

data class PlaybackSnapshot(
    val isActive: Boolean = false,
    val videoId: String = "",
    val title: String = "",
    val author: String = "",
    val videoUrl: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isVerticalVideo: Boolean = false,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerEndEpochMs: Long? = null,
    val updatedAtElapsedMs: Long = 0L
) {
    fun estimatedPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying || updatedAtElapsedMs <= 0L) return positionMs.coerceAtLeast(0L)
        val delta = ((nowElapsedMs - updatedAtElapsedMs).coerceAtLeast(0L) * playbackSpeed).toLong()
        val raw = positionMs + delta
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }
}

class PlaybackSessionManager(
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val _snapshotFlow = MutableStateFlow(PlaybackSnapshot())
    val snapshotFlow: StateFlow<PlaybackSnapshot> = _snapshotFlow.asStateFlow()

    fun updateMediaState(
        videoId: String,
        title: String,
        author: String,
        videoUrl: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float,
        isVertical: Boolean
    ) {
        _snapshotFlow.update { current ->
            val cleanTitle = title.trim().takeUnless { it.equals("YouTube", ignoreCase = true) }.orEmpty()
            val resolvedTitle = cleanTitle.ifBlank { current.title.ifBlank { "Ad-Free YouTube" } }
            val resolvedAuthor = author.ifBlank { current.author.ifBlank { "A/F YouTube" } }
            val resolvedId = videoId.ifBlank {
                if (current.videoUrl == videoUrl) current.videoId else ""
            }
            val nowElapsed = elapsedRealtimeProvider()
            // Auto-clear end-of-video sleep timer once stream advances near completion and stops
            current.copy(
                isActive = true,
                videoId = resolvedId,
                title = resolvedTitle,
                author = resolvedAuthor,
                videoUrl = videoUrl.ifBlank { current.videoUrl },
                isPlaying = isPlaying,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                playbackSpeed = playbackSpeed.coerceIn(0.25f, 3.0f),
                isVerticalVideo = isVertical,
                updatedAtElapsedMs = nowElapsed
            )
        }
    }

    fun updatePlayingFlag(isPlaying: Boolean, isVertical: Boolean) {
        _snapshotFlow.update { current ->
            val nowElapsed = elapsedRealtimeProvider()
            current.copy(
                isPlaying = isPlaying,
                isVerticalVideo = isVertical,
                positionMs = current.estimatedPositionMs(nowElapsed),
                updatedAtElapsedMs = nowElapsed
            )
        }
    }

    fun setSleepTimer(option: SleepTimerOption, nowEpochMs: Long = System.currentTimeMillis()) {
        val endEpoch = when {
            option.minutes > 0 -> nowEpochMs + option.minutes * 60_000L
            else -> null
        }
        _snapshotFlow.update {
            it.copy(
                sleepTimerOption = option,
                sleepTimerEndEpochMs = endEpoch
            )
        }
    }

    fun clearSession() {
        _snapshotFlow.value = PlaybackSnapshot()
    }
}

object PlaybackManager {
    @Volatile
    private var activeControllerRef: WeakReference<PlaybackController>? = null

    fun registerController(controller: PlaybackController) {
        activeControllerRef = WeakReference(controller)
    }

    fun unregisterController(controller: PlaybackController) {
        if (activeControllerRef?.get() === controller) {
            activeControllerRef = null
        }
    }

    fun dispatchCommand(command: PlaybackCommand) {
        activeControllerRef?.get()?.executeCommand(command)
    }

    fun trimMemory(level: Int) {
        activeControllerRef?.get()?.trimMemory(level)
    }

    fun hasActiveController(): Boolean = activeControllerRef?.get() != null
}
