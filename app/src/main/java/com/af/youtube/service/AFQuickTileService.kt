package com.af.youtube.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import com.af.youtube.MainActivity
import com.af.youtube.R
import com.af.youtube.di.ContainerProvider
import com.af.youtube.playback.PlaybackCommand
import com.af.youtube.playback.PlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AFQuickTileService : TileService() {

    private var scope: CoroutineScope? = null
    private var collectJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        scope?.cancel()
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s

        val provider = applicationContext as? ContainerProvider
        if (provider == null) {
            updateTile(isPlaying = false, hasActive = false, shieldsEnabled = true, blocked = 0L)
            return
        }

        collectJob = s.launch {
            provider.container.playbackSessionManager.snapshotFlow.collect { snap ->
                val engine = provider.container.adBlockEngine
                val stats = provider.container.statsRepository
                val blocked = stats.adsBlockedFlow.value + stats.trackersBlockedFlow.value
                updateTile(
                    isPlaying = snap.isPlaying,
                    hasActive = snap.isActive,
                    shieldsEnabled = engine.isEnabled,
                    blocked = blocked,
                    title = snap.title
                )
            }
        }
    }

    override fun onStopListening() {
        collectJob?.cancel()
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val provider = applicationContext as? ContainerProvider
        val snap = provider?.container?.playbackSessionManager?.snapshotFlow?.value
        if (snap != null && snap.isActive && PlaybackManager.hasActiveController()) {
            PlaybackManager.dispatchCommand(PlaybackCommand.TogglePlay)
            return
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val wrapper = PendingIntentActivityWrapper(
            this,
            900,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            false
        )
        TileServiceCompat.startActivityAndCollapse(this, wrapper)
    }

    private fun updateTile(
        isPlaying: Boolean,
        hasActive: Boolean,
        shieldsEnabled: Boolean,
        blocked: Long,
        title: String = ""
    ) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.app_name)
        if (hasActive) {
            tile.state = if (isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (isPlaying) title.ifBlank { getString(R.string.tile_playing) }
                else getString(R.string.tile_paused)
            }
        } else {
            tile.state = if (shieldsEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (shieldsEnabled) {
                    getString(R.string.tile_shields_active, blocked)
                } else {
                    getString(R.string.tile_shields_paused)
                }
            }
        }
        tile.updateTile()
    }
}
