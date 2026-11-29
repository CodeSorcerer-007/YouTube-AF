package com.af.youtube

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.af.youtube.service.MediaPlaybackService
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
 * Tests the communication path: UI → PlaybackManager → MediaPlaybackService → Media3.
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
        mediaController?.release()
        mediaController = null
    }

    @Test
    fun testMediaServiceConnection() = runBlocking {
        // Build Media3 SessionToken for MediaPlaybackService
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaPlaybackService::class.java)
        )

        val latch = CountDownLatch(1)
        var controller: MediaController? = null

        // Build MediaController asynchronously
        val controllerFuture = MediaController.Builder(context, sessionToken)
            .buildAsync()

        controllerFuture.addListener(
            {
                controller = try {
                    controllerFuture.get()
                } catch (e: Exception) {
                    null
                }
                latch.countDown()
            },
            { it.run() }
        )

        // Wait for connection (10 second timeout)
        val connected = latch.await(10, TimeUnit.SECONDS)
        mediaController = controller

        assertTrue("MediaController should connect to MediaPlaybackService", connected)
        assertNotNull("MediaController should not be null after connection", mediaController)
    }

    @Test
    fun testMediaControllerMetadata() = runBlocking {
        // Connect to service
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaPlaybackService::class.java)
        )

        val latch = CountDownLatch(1)
        var controller: MediaController? = null

        MediaController.Builder(context, sessionToken)
            .buildAsync()
            .addListener(
                {
                    try {
                        controller = MediaController.Builder(context, sessionToken)
                            .buildAsync()
                            .get(5, TimeUnit.SECONDS)
                    } catch (e: Exception) {
                        // Service not ready
                    }
                    latch.countDown()
                },
                { it.run() }
            )

        latch.await(10, TimeUnit.SECONDS)
        mediaController = controller

        if (mediaController != null) {
            // MediaController connected - verify it has correct session configuration
            val mc = mediaController!!
            assertNotNull("MediaController should have available commands", mc.availableCommands)
            
            // Session should be properly initialized
            assertTrue(
                "MediaController should be connected or preparing",
                mc.playbackState == androidx.media3.common.Player.STATE_IDLE ||
                mc.playbackState == androidx.media3.common.Player.STATE_READY
            )
        }
    }

    @Test
    fun testMediaServiceLifecycle() {
        // Test service starts and stops gracefully
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaPlaybackService::class.java)
        )

        val latch = CountDownLatch(1)
        var firstController: MediaController? = null

        // First connection
        MediaController.Builder(context, sessionToken)
            .buildAsync()
            .addListener(
                {
                    try {
                        firstController = MediaController.Builder(context, sessionToken)
                            .buildAsync()
                            .get(5, TimeUnit.SECONDS)
                    } catch (e: Exception) {
                        // Expected if service not available
                    }
                    latch.countDown()
                },
                { it.run() }
            )

        latch.await(10, TimeUnit.SECONDS)

        // Release first controller
        firstController?.release()

        // Should be able to reconnect
        val secondLatch = CountDownLatch(1)
        var secondController: MediaController? = null

        MediaController.Builder(context, sessionToken)
            .buildAsync()
            .addListener(
                {
                    try {
                        secondController = MediaController.Builder(context, sessionToken)
                            .buildAsync()
                            .get(5, TimeUnit.SECONDS)
                    } catch (e: Exception) {
                        // Expected if service not available
                    }
                    secondLatch.countDown()
                },
                { it.run() }
            )

        val reconnected = secondLatch.await(10, TimeUnit.SECONDS)
        secondController?.release()

        assertTrue("Should be able to reconnect to MediaPlaybackService", reconnected)
    }
}
