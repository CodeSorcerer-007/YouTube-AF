package com.af.youtube

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.af.youtube.service.MediaPlaybackService
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Integration test for MediaPlaybackService coordination with PlaybackManager.
 * Tests Media3 MediaController connection, available commands, and lifecycle reconnection.
 */
@RunWith(AndroidJUnit4::class)
class MediaServiceIntegrationTest {

    private lateinit var context: Context
    private var mediaController: MediaController? = null

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun teardown() {
        val controller = mediaController ?: return
        mediaController = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            controller.release()
        }
    }

    private fun connectController(): MediaController? {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaPlaybackService::class.java)
        )
        val latch = CountDownLatch(1)
        var connected: MediaController? = null
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                connected = try {
                    future.get()
                } catch (_: Exception) {
                    null
                }
                latch.countDown()
            },
            context.mainExecutor
        )
        latch.await(10, TimeUnit.SECONDS)
        return connected
    }

    @Test
    fun testMediaServiceConnection() {
        mediaController = connectController()
        assertNotNull("MediaController should connect to MediaPlaybackService", mediaController)
    }

    @Test
    fun testMediaControllerMetadata() {
        val mc = connectController()
        mediaController = mc
        assertNotNull("MediaController should connect before reading commands", mc)
        mc!!
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            assertNotNull("MediaController should expose available commands", mc.availableCommands)
            assertTrue(
                "MediaController should be IDLE or READY",
                mc.playbackState == Player.STATE_IDLE || mc.playbackState == Player.STATE_READY
            )
        }
    }

    @Test
    fun testMediaServiceLifecycle() {
        val firstController = connectController()
        assertNotNull("First MediaController should connect", firstController)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            firstController!!.release()
        }

        val secondController = connectController()
        mediaController = secondController
        assertNotNull("Should be able to reconnect to MediaPlaybackService", secondController)
    }
}
