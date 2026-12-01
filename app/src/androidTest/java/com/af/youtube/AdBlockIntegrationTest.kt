package com.af.youtube

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListManager
import com.af.youtube.adblock.filter.FilterListParser
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integration test for [AdBlockEngine] coordination with [FilterListManager].
 * Tests the full pipeline: bundled filter loading -> rule parsing -> request evaluation -> stats recording.
 */
@RunWith(AndroidJUnit4::class)
class AdBlockIntegrationTest {

    private lateinit var statsRepository: AdBlockStatsRepository
    private lateinit var adBlockEngine: AdBlockEngine
    private lateinit var filterManager: FilterListManager

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<AFYouTubeApp>()
        statsRepository = AdBlockStatsRepository()
        adBlockEngine = AdBlockEngine(statsRepository)
        filterManager = FilterListManager(context, adBlockEngine)
        filterManager.loadAllFilters()
    }

    @Test
    fun testEngineInitialization() {
        val statuses = filterManager.statusFlow.value
        assertTrue("Bundled filter lists should be loaded", statuses.isNotEmpty())
        assertTrue("Bundled rule count should be positive", statuses.sumOf { it.ruleCount } > 0)
    }

    @Test
    fun testKnownAdUrlBlocking() {
        val adUrls = listOf(
            "https://googleads.g.doubleclick.net/pagead/id",
            "https://static.doubleclick.net/instream/ad_status.js",
            "https://www.youtube.com/api/stats/ads?adformat=1",
            "https://www.youtube.com/pagead/conversion/"
        )

        for (url in adUrls) {
            val result = adBlockEngine.evaluate(
                url = url,
                headers = null,
                isForMainFrame = false,
                pageOriginHost = "m.youtube.com"
            )
            assertTrue("Known ad URL should be blocked: $url", result.isBlocked)
        }
    }

    @Test
    fun testLegitimateUrlAllowed() {
        val legitimateUrls = listOf(
            "https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1&id=test",
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
            "https://www.gstatic.com/youtube/img/branding/youtubelogo/svg/youtubelogo.svg",
            "https://fonts.googleapis.com/css2?family=Roboto",
            "https://sponsor.ajay.app/api/skipSegments?videoID=dQw4w9WgXcQ"
        )

        for (url in legitimateUrls) {
            val result = adBlockEngine.evaluate(
                url = url,
                headers = null,
                isForMainFrame = false,
                pageOriginHost = "m.youtube.com"
            )
            assertFalse("Legitimate URL should NOT be blocked: $url", result.isBlocked)
        }
    }

    @Test
    fun testTrackerBlocking() {
        val trackerUrls = listOf(
            "https://www.google-analytics.com/analytics.js",
            "https://stats.g.doubleclick.net/j/collect",
            "https://www.googletagmanager.com/gtm.js"
        )

        for (url in trackerUrls) {
            val result = adBlockEngine.evaluate(
                url = url,
                headers = null,
                isForMainFrame = false,
                pageOriginHost = "m.youtube.com"
            )
            assertTrue("Tracker URL should be blocked: $url", result.isBlocked)
        }
        assertTrue(
            "Blocked telemetry should increment stats",
            statsRepository.adsBlockedFlow.value + statsRepository.trackersBlockedFlow.value > 0L
        )
    }

    @Test
    fun testExceptionRuleHandling() {
        FilterListParser.parseLine("||allowed.example.com^")?.let(adBlockEngine::addRule)
        assertTrue(
            adBlockEngine.evaluate("https://allowed.example.com/script.js", null, false).isBlocked
        )

        FilterListParser.parseLine("@@||allowed.example.com^")?.let(adBlockEngine::addRule)
        assertFalse(
            adBlockEngine.evaluate("https://allowed.example.com/script.js", null, false).isBlocked
        )
    }

    @Test
    fun testThirdPartyBlocking() {
        FilterListParser.parseLine("||thirdparty-ad.example.com^\$3p")?.let(adBlockEngine::addRule)

        val blocked = adBlockEngine.evaluate(
            url = "https://thirdparty-ad.example.com/ads.js",
            headers = mapOf("Referer" to "https://m.youtube.com/watch?v=123"),
            isForMainFrame = false,
            pageOriginHost = "m.youtube.com"
        )
        assertTrue("Third-party ad script should be blocked", blocked.isBlocked)
        assertEquals(BlockCategory.MALICIOUS_SCRIPT, blocked.category)
    }

    @Test
    fun testFirstPartyAllowed() {
        val firstPartyUrl = "https://www.youtube.com/s/player/abc123/player_ias.vflset/en_US/base.js"
        val result = adBlockEngine.evaluate(
            url = firstPartyUrl,
            headers = mapOf("Referer" to "https://www.youtube.com/watch?v=123"),
            isForMainFrame = false,
            pageOriginHost = "www.youtube.com"
        )
        assertFalse("First-party YouTube player script should NOT be blocked", result.isBlocked)
    }
}
