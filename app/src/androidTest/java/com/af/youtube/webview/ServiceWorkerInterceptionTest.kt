package com.af.youtube.webview

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListParser
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented test verifying that [AdBlockEngine] correctly blocks known ad/tracker
 * domains (the interception path used by both [YouTubeWebViewClient] and the
 * ServiceWorkerController) and allows legitimate YouTube CDN URLs.
 *
 * Run on a connected device or emulator via `connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class ServiceWorkerInterceptionTest {

    private lateinit var engine: AdBlockEngine

    /** Representative ad / tracker endpoints that must always be blocked. */
    private val adUrls = listOf(
        "https://ads.youtube.com/pagead/id",
        "https://googleads.g.doubleclick.net/pagead/viewthroughconversion/",
        "https://www.googleadservices.com/pagead/aclk",
        "https://static.doubleclick.net/instream/ad_status.js",
        "https://imasdk.googleapis.com/js/sdkloader/ima3.js",
        "https://ad.doubleclick.net/ddm/trackimp"
    )

    private val safeUrls = listOf(
        "https://rr1---sn-ab5sznl7.googlevideo.com/videoplayback?expire=1&id=test",
        "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
        "https://m.youtube.com/api/timedtext?lang=en"
    )

    @Before
    fun setUp() {
        engine = AdBlockEngine(AdBlockStatsRepository())
        engine.isEnabled = true
        listOf(
            "||ads.youtube.com^",
            "||doubleclick.net^",
            "||googleadservices.com^",
            "||imasdk.googleapis.com^"
        ).forEach { rule ->
            FilterListParser.parseLine(rule)?.let(engine::addRule)
        }
    }

    @Test
    fun engineIsEnabledAfterSetup() {
        assertTrue("AdBlock engine must be enabled after setUp()", engine.isEnabled)
    }

    @Test
    fun adUrlsAreBlockedWhenRulesLoaded() {
        for (url in adUrls) {
            val result = engine.evaluate(
                url = url,
                headers = null,
                isForMainFrame = false,
                pageOriginHost = "m.youtube.com"
            )
            assertTrue(
                "Expected '$url' to be BLOCKED by AdBlockEngine",
                result.isBlocked
            )
        }
    }

    @Test
    fun youtubeCdnUrlsAreNeverBlocked() {
        // Safe YouTube CDN and API URLs must never be blocked regardless of rule set.
        for (url in safeUrls) {
            val result = engine.evaluate(
                url = url,
                headers = null,
                isForMainFrame = false,
                pageOriginHost = "m.youtube.com"
            )
            assertFalse(
                "Expected '$url' to be ALLOWED by AdBlockEngine",
                result.isBlocked
            )
        }
    }
}
