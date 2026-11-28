package com.af.youtube.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.af.youtube.playback.PlaybackCommand
import com.af.youtube.playback.PlaybackManager

class MediaActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action ?: return) {
            ACTION_PLAY -> PlaybackManager.dispatchCommand(PlaybackCommand.Play)
            ACTION_PAUSE -> PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
            ACTION_NEXT -> PlaybackManager.dispatchCommand(PlaybackCommand.Next)
            ACTION_PREV -> PlaybackManager.dispatchCommand(PlaybackCommand.Previous)
            ACTION_TOGGLE_PLAY -> PlaybackManager.dispatchCommand(PlaybackCommand.TogglePlay)
            ACTION_REWIND_10 -> PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(-10_000L))
            ACTION_FORWARD_10 -> PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(10_000L))
        }
    }

    companion object {
        const val ACTION_PLAY = "com.af.youtube.ACTION_PLAY"
        const val ACTION_PAUSE = "com.af.youtube.ACTION_PAUSE"
        const val ACTION_NEXT = "com.af.youtube.ACTION_NEXT"
        const val ACTION_PREV = "com.af.youtube.ACTION_PREV"
        const val ACTION_TOGGLE_PLAY = "com.af.youtube.ACTION_TOGGLE_PLAY"
        const val ACTION_REWIND_10 = "com.af.youtube.ACTION_REWIND_10"
        const val ACTION_FORWARD_10 = "com.af.youtube.ACTION_FORWARD_10"
    }
}
