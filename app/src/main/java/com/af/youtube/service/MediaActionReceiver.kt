package com.af.youtube.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.af.youtube.MainActivity

class MediaActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        Log.d("AFMediaAction", "Broadcast action received: $action")
        val mainActivity = MainActivity.activeInstance

        when (action) {
            ACTION_PLAY -> mainActivity?.sendPlayCommand()
            ACTION_PAUSE -> mainActivity?.sendPauseCommand()
            ACTION_NEXT -> mainActivity?.sendNextCommand()
            ACTION_PREV -> mainActivity?.sendPreviousCommand()
            ACTION_TOGGLE_PLAY -> mainActivity?.sendTogglePlayCommand()
        }
    }

    companion object {
        const val ACTION_PLAY = "com.af.youtube.ACTION_PLAY"
        const val ACTION_PAUSE = "com.af.youtube.ACTION_PAUSE"
        const val ACTION_NEXT = "com.af.youtube.ACTION_NEXT"
        const val ACTION_PREV = "com.af.youtube.ACTION_PREV"
        const val ACTION_TOGGLE_PLAY = "com.af.youtube.ACTION_TOGGLE_PLAY"
    }
}
