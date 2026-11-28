package com.af.youtube.playback

import android.media.session.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaybackManagerTest {

    private class TestPlaybackController : PlaybackController {
        val executedCommands = mutableListOf<PlaybackCommand>()
        var trimmedMemoryLevel: Int? = null

        override fun executeCommand(command: PlaybackCommand) {
            executedCommands.add(command)
        }

        override fun getMediaSessionToken(): MediaSession.Token? = null

        override fun trimMemory(level: Int) {
            trimmedMemoryLevel = level
        }
    }

    @Before
    fun setUp() {
        val dummy = TestPlaybackController()
        PlaybackManager.registerController(dummy)
        PlaybackManager.unregisterController(dummy)
    }

    @Test
    fun testRegisterAndDispatchCommands() {
        val controller = TestPlaybackController()
        PlaybackManager.registerController(controller)
        assertTrue(PlaybackManager.hasActiveController())

        PlaybackManager.dispatchCommand(PlaybackCommand.Play)
        PlaybackManager.dispatchCommand(PlaybackCommand.Pause)
        PlaybackManager.dispatchCommand(PlaybackCommand.Next)
        PlaybackManager.dispatchCommand(PlaybackCommand.Previous)
        PlaybackManager.dispatchCommand(PlaybackCommand.TogglePlay)
        PlaybackManager.dispatchCommand(PlaybackCommand.SeekTo(45000L))

        assertEquals(6, controller.executedCommands.size)
        assertEquals(PlaybackCommand.Play, controller.executedCommands[0])
        assertEquals(PlaybackCommand.Pause, controller.executedCommands[1])
        assertEquals(PlaybackCommand.Next, controller.executedCommands[2])
        assertEquals(PlaybackCommand.Previous, controller.executedCommands[3])
        assertEquals(PlaybackCommand.TogglePlay, controller.executedCommands[4])
        assertEquals(PlaybackCommand.SeekTo(45000L), controller.executedCommands[5])
    }

    @Test
    fun testUnregisterController() {
        val controller = TestPlaybackController()
        PlaybackManager.registerController(controller)
        assertTrue(PlaybackManager.hasActiveController())

        PlaybackManager.unregisterController(controller)
        assertFalse(PlaybackManager.hasActiveController())

        PlaybackManager.dispatchCommand(PlaybackCommand.Play)
        assertEquals(0, controller.executedCommands.size)
    }

    @Test
    fun testTrimMemoryDelegation() {
        val controller = TestPlaybackController()
        PlaybackManager.registerController(controller)

        PlaybackManager.trimMemory(80)
        assertEquals(80, controller.trimmedMemoryLevel)
    }

    @Test
    fun testNullSessionTokenWhenNoController() {
        assertNull(PlaybackManager.getMediaSessionToken())
    }
}
