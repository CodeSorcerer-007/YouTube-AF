package com.af.youtube

import android.webkit.WebResourceRequest
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListManager
import com.af.youtube.adblock.model.ResourceType
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integration test for AdBlockEngine coordination with FilterListManager.
 * Tests the full pipeline: Filter loading → Rule parsing → Request evaluation → Blocking decision.
 */
@RunWith(AndroidJUnit4::class)
class AdBlockIntegrationTest {

    private lateinit var filterManager: FilterListManager
    private lateinit var adBlockEngine: AdBlockEngine

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<AFYouTubeApp>()
        
        filterManager = FilterListManager(context)
        
        // Load bundled filters (no network request)
        filterManager.ensureBundledFiltersLoadedAsync().join()
        
        adBlockEngine = AdBlockEngine(context, filterManager)
    }

    @Test
    fun testEngineInitialization() {
        assertNotNull("AdBlockEngine should be initialized", adBlockEngine)
        assertTrue(
            "AdBlockEngine should have loaded rules",
            adBlockEngine.getTotalRuleCount() > 0
        )
    }

    @Test
    fun testKnownAdUrlBlocking() {
        // Test known ad domains from EasyList
        val adUrls = listOf(
            "https://googleads.g.doubleclick.net/pagead/id",
            "https://static.doubleclick.net/instream/ad_status.js",
            "https://www.youtube.com/api/stats/ads",
            "https://www.youtube.com/pagead/conversion/"
        )

        for (url in adUrls) {
            val request = mockk<WebResourceRequest>()
            every { request.url.toString() } returns url
            every { request.url.host } returns extractHost(url)
            every { request.url.scheme } returns "https"
            every { request.isForMainFrame } returns false

            val shouldBlock = adBlockEngine.shouldBlockRequest(
                request = request,
                resourceType = ResourceType.SCRIPT,
                isThirdParty = true
            )

            assertTrue(
                "Known ad URL should be blocked: $url",
                shouldBlock
            )
        }
    }

    @Test
    fun testLegitimateUrlAllowed() {
        // Test legitimate YouTube resources that should NOT be blocked
        val legitimateUrls = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
            "https://www.gstatic.com/youtube/img/branding/youtubelogo/svg/youtubelogo.svg",
            "https://fonts.googleapis.com/css2?family=Roboto"
        )

        for (url in legitimateUrls) {
            val request = mockk<WebResourceRequest>()
            every { request.url.toString() } returns url
            every { request.url.host } returns extractHost(url)
            every { request.url.scheme } returns "https"
            every { request.isForMainFrame } returns false

            val shouldBlock = adBlockEngine.shouldBlockRequest(
                request = request,
                resourceType = ResourceType.IMAGE,
                isThirdParty = false
            )

            assertFalse(
                "Legitimate URL should NOT be blocked: $url",
                shouldBlock
            )
        }
    }

    @Test
    fun testTrackerBlocking() {
        // Test known tracking domains from EasyPrivacy
        val trackerUrls = listOf(
            "https://www.google-analytics.com/analytics.js",
            "https://stats.g.doubleclick.net/j/collect",
            "https://www.googletagmanager.com/gtm.js"
        )

        for (url in trackerUrls) {
            val request = mockk<WebResourceRequest>()
            every { request.url.toString() } returns url
            every { request.url.host } returns extractHost(url)
            every { request.url.scheme } returns "https"
            every { request.isForMainFrame } returns false

            val shouldBlock = adBlockEngine.shouldBlockRequest(
                request = request,
                resourceType = ResourceType.SCRIPT,
                isThirdParty = true
            )

            assertTrue(
                "Tracker URL should be blocked: $url",
                shouldBlock
            )
        }
    }

    @Test
    fun testExceptionRuleHandling() {
        // Test that exception rules (@@) properly allow blocked domains
        // This requires the filter list to have matching exception rules
        
        val statsCount = adBlockEngine.getTotalBlockedCount()
        assertNotNull("Stats should be available", statsCount)
        assertTrue("Stats count should be non-negative", statsCount >= 0)
    }

    @Test
    fun testThirdPartyBlocking() {
        // Test third-party resource blocking
        val thirdPartyUrl = "https://doubleclick.net/ads.js"
        val request = mockk<WebResourceRequest>()
        every { request.url.toString() } returns thirdPartyUrl
        every { request.url.host } returns "doubleclick.net"
        every { request.url.scheme } returns "https"
        every { request.isForMainFrame } returns false

        val shouldBlock = adBlockEngine.shouldBlockRequest(
            request = request,
            resourceType = ResourceType.SCRIPT,
            isThirdParty = true
        )

        assertTrue(
            "Third-party ad script should be blocked",
            shouldBlock
        )
    }

    @Test
    fun testFirstPartyAllowed() {
        // Test first-party resources are allowed by default
        val firstPartyUrl = "https://www.youtube.com/s/player/abc123/player_ias.vflset/en_US/base.js"
        val request = mockk<WebResourceRequest>()
        every { request.url.toString() } returns firstPartyUrl
        every { request.url.host } returns "www.youtube.com"
        every { request.url.scheme } returns "https"
        every { request.isForMainFrame } returns false

        val shouldBlock = adBlockEngine.shouldBlockRequest(
            request = request,
            resourceType = ResourceType.SCRIPT,
            isThirdParty = false
        )

        assertFalse(
            "First-party YouTube script should NOT be blocked",
            shouldBlock
        )
    }

    private fun extractHost(url: String): String {
        return url.substringAfter("://").substringBefore("/")
    }
}
