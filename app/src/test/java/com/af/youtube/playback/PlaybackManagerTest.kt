package com.af.youtube.playback

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackManagerTest {

    private var registeredController: PlaybackController? = null

    @After
    fun tearDown() {
        registeredController?.let { PlaybackManager.unregisterController(it) }
        registeredController = null
    }

    @Test
    fun dispatchCommand_forwardsAllMediaCommandsToRegisteredController() {
        val received = mutableListOf<PlaybackCommand>()
        val controller = object : PlaybackController {
            override fun executeCommand(command: PlaybackCommand) {
                received.add(command)
            }

            override fun trimMemory(level: Int) = Unit
        }
        registeredController = controller
        PlaybackManager.registerController(controller)
        assertTrue(PlaybackManager.hasActiveController())

        PlaybackManager.dispatchCommand(PlaybackCommand.Play)
        PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
        PlaybackManager.dispatchCommand(PlaybackCommand.TogglePlay)
        PlaybackManager.dispatchCommand(PlaybackCommand.Next)
        PlaybackManager.dispatchCommand(PlaybackCommand.Previous)
        PlaybackManager.dispatchCommand(PlaybackCommand.SeekTo(42_000L))
        PlaybackManager.dispatchCommand(PlaybackCommand.SeekRelative(-10_000L))
        PlaybackManager.dispatchCommand(PlaybackCommand.SetSpeed(1.5f))
        PlaybackManager.dispatchCommand(PlaybackCommand.SetVolumeMultiplier(0.35f))

        assertEquals(
            listOf(
                PlaybackCommand.Play,
                PlaybackCommand.Pause,
                PlaybackCommand.TogglePlay,
                PlaybackCommand.Next,
                PlaybackCommand.Previous,
                PlaybackCommand.SeekTo(42_000L),
                PlaybackCommand.SeekRelative(-10_000L),
                PlaybackCommand.SetSpeed(1.5f),
                PlaybackCommand.SetVolumeMultiplier(0.35f)
            ),
            received
        )
    }

    @Test
    fun unregisterController_onlyClearsMatchingInstanceAndForwardsTrimMemory() {
        var trimmedLevel = -1
        val primary = object : PlaybackController {
            override fun executeCommand(command: PlaybackCommand) = Unit
            override fun trimMemory(level: Int) {
                trimmedLevel = level
            }
        }
        val stale = object : PlaybackController {
            override fun executeCommand(command: PlaybackCommand) = Unit
            override fun trimMemory(level: Int) = Unit
        }
        registeredController = primary
        PlaybackManager.registerController(primary)

        PlaybackManager.unregisterController(stale)
        assertTrue(PlaybackManager.hasActiveController())

        PlaybackManager.trimMemory(80)
        assertEquals(80, trimmedLevel)

        PlaybackManager.unregisterController(primary)
        assertFalse(PlaybackManager.hasActiveController())
    }

    @Test
    fun playbackSessionManager_tracksMediaStateElapsedPositionAndSleepTimer() {
        var fakeElapsedMs = 10_000L
        val session = PlaybackSessionManager { fakeElapsedMs }

        session.updateMediaState(
            videoId = "dQw4w9WgXcQ",
            title = "Sample Track",
            author = "Artist",
            videoUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            isPlaying = true,
            positionMs = 20_000L,
            durationMs = 100_000L,
            playbackSpeed = 1.5f,
            isVertical = false
        )

        fakeElapsedMs = 14_000L
        val estimated = session.snapshotFlow.value.estimatedPositionMs(fakeElapsedMs)
        assertEquals(26_000L, estimated)

        session.updatePlayingFlag(isPlaying = false, isVertical = true)
        val afterPause = session.snapshotFlow.value
        assertFalse(afterPause.isPlaying)
        assertTrue(afterPause.isVerticalVideo)
        assertEquals(26_000L, afterPause.positionMs)

        // Blank updates preserve existing non-blank title/author
        session.updateMediaState(
            videoId = "",
            title = "",
            author = "",
            videoUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            isPlaying = true,
            positionMs = 26_000L,
            durationMs = 100_000L,
            playbackSpeed = 1.0f,
            isVertical = false
        )
        assertEquals("Sample Track", session.snapshotFlow.value.title)
        assertEquals("Artist", session.snapshotFlow.value.author)
        assertEquals("dQw4w9WgXcQ", session.snapshotFlow.value.videoId)

        session.setSleepTimer(SleepTimerOption.MINUTES_15, nowEpochMs = 5_000L)
        assertEquals(SleepTimerOption.MINUTES_15, session.snapshotFlow.value.sleepTimerOption)
        assertEquals(5_000L + 15 * 60_000L, session.snapshotFlow.value.sleepTimerEndEpochMs)

        session.setSleepTimer(SleepTimerOption.END_OF_VIDEO, nowEpochMs = 5_000L)
        assertNull(session.snapshotFlow.value.sleepTimerEndEpochMs)

        session.clearSession()
        assertFalse(session.snapshotFlow.value.isActive)
        assertEquals(SleepTimerOption.OFF, session.snapshotFlow.value.sleepTimerOption)
    }
}
