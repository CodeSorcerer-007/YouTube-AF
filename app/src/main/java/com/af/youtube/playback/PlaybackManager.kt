package com.af.youtube.playback

import android.media.session.MediaSession
import java.lang.ref.WeakReference

sealed interface PlaybackCommand {
    data object Play : PlaybackCommand
    data object Pause : PlaybackCommand
    data object TogglePlay : PlaybackCommand
    data object Next : PlaybackCommand
    data object Previous : PlaybackCommand
    data class SeekTo(val positionMs: Long) : PlaybackCommand
}

interface PlaybackController {
    fun executeCommand(command: PlaybackCommand)
    fun getMediaSessionToken(): MediaSession.Token?
    fun trimMemory(level: Int)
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

    fun getMediaSessionToken(): MediaSession.Token? =
        activeControllerRef?.get()?.getMediaSessionToken()

    fun trimMemory(level: Int) {
        activeControllerRef?.get()?.trimMemory(level)
    }

    fun hasActiveController(): Boolean = activeControllerRef?.get() != null
}
