package com.af.youtube.adblock.engine

import com.af.youtube.adblock.filter.FilterListParser
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdBlockEngineTest {

    private lateinit var statsRepository: AdBlockStatsRepository
    private lateinit var engine: AdBlockEngine

    @Before
    fun setup() {
        statsRepository = AdBlockStatsRepository()
        engine = AdBlockEngine(statsRepository)
    }

    @Test
    fun essentialVideoAndImageDomains_areAllowedUnlessExplicitAdPath() {
        val streamUrl = "https://rr3---sn-4g5e6nsz.googlevideo.com/videoplayback?id=abc123&itag=22"
        assertFalse(engine.evaluate(streamUrl, emptyMap(), isForMainFrame = false).isBlocked)

        val thumbUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"
        assertFalse(engine.evaluate(thumbUrl, emptyMap(), isForMainFrame = false).isBlocked)

        val explicitAdStat = "https://www.youtube.com/api/stats/ads?adformat=1"
        FilterListParser.parseLine("/api/stats/ads")?.let(engine::addRule)
        assertTrue(engine.evaluate(explicitAdStat, emptyMap(), isForMainFrame = false).isBlocked)
    }

    @Test
    fun mainFrameNavigationAndDisabledEngine_alwaysAllowRequests() {
        FilterListParser.parseLine("||doubleclick.net^")?.let(engine::addRule)

        val mainFrameResult = engine.evaluate(
            url = "https://doubleclick.net/landing",
            headers = emptyMap(),
            isForMainFrame = true
        )
        assertFalse(mainFrameResult.isBlocked)

        engine.isEnabled = false
        val disabledResult = engine.evaluate(
            url = "https://doubleclick.net/pagead/adview.js",
            headers = emptyMap(),
            isForMainFrame = false
        )
        assertFalse(disabledResult.isBlocked)
    }

    @Test
    fun partyScopeAndDomainBoundaryMatchAccurately() {
        FilterListParser.parseLine("||tracker.thirdparty.net^\$third-party")?.let(engine::addRule)
        FilterListParser.parseLine("||m.youtube.com/ad_ping^\$1p")?.let(engine::addRule)

        // Third-party tracker blocked from m.youtube.com origin
        val thirdPartyBlocked = engine.evaluate(
            url = "https://tracker.thirdparty.net/collect",
            headers = mapOf("Referer" to "https://m.youtube.com/watch?v=123"),
            isForMainFrame = false
        )
        assertTrue(thirdPartyBlocked.isBlocked)

        // Same-site origin must NOT trigger $third-party rule
        val sameSiteAllowed = engine.evaluate(
            url = "https://tracker.thirdparty.net/collect",
            headers = mapOf("Referer" to "https://sub.thirdparty.net/page"),
            isForMainFrame = false
        )
        assertFalse(sameSiteAllowed.isBlocked)

        // First-party $1p blocks when origin is same-site youtube.com, not foreign site
        val firstPartyBlocked = engine.evaluate(
            url = "https://m.youtube.com/ad_ping?x=1",
            headers = null,
            isForMainFrame = false,
            pageOriginHost = "www.youtube.com"
        )
        assertTrue(firstPartyBlocked.isBlocked)

        val crossSiteNotFirstParty = engine.evaluate(
            url = "https://m.youtube.com/ad_ping?x=1",
            headers = null,
            isForMainFrame = false,
            pageOriginHost = "notyoutube.com"
        )
        assertFalse(crossSiteNotFirstParty.isBlocked)
    }

    @Test
    fun badfilterCancelsPriorRuleAndRemoveParamDoesNotAbortRequest() {
        FilterListParser.parseLine("||ads.example.com^")?.let(engine::addRule)
        assertTrue(engine.evaluate("https://ads.example.com/ad.js", null, false).isBlocked)

        FilterListParser.parseLine("||ads.example.com^\$badfilter")?.let(engine::addRule)
        assertFalse(engine.evaluate("https://ads.example.com/ad.js", null, false).isBlocked)

        FilterListParser.parseLine("||youtube.com/watch^\$removeparam=si")?.let(engine::addRule)
        assertFalse(engine.evaluate("https://m.youtube.com/watch?v=123&si=abc", null, false).isBlocked)
        assertEquals(
            "https://m.youtube.com/watch?v=123",
            engine.sanitizeUrl("https://m.youtube.com/watch?v=123&si=abc")
        )

        FilterListParser.parseLine("||youtube.com/watch^\$removeparam=si,badfilter")?.let(engine::addRule)
        assertEquals(
            "https://m.youtube.com/watch?v=123&si=abc",
            engine.sanitizeUrl("https://m.youtube.com/watch?v=123&si=abc")
        )
    }

    @Test
    fun cosmeticExceptionsExcludeSelectorsForMatchingDomainOnly() {
        FilterListParser.parseLine("youtube.com##.promo-banner")?.let(engine::addRule)
        FilterListParser.parseLine("youtube.com##.kept-ad-card")?.let(engine::addRule)
        FilterListParser.parseLine("youtube.com#@#.promo-banner")?.let(engine::addRule)

        val css = engine.cosmeticManager.generateStylesheetForDomain("m.youtube.com")
        assertFalse(css.contains(".promo-banner"))
        assertTrue(css.contains(".kept-ad-card"))
        assertEquals("", engine.cosmeticManager.generateStylesheetForDomain("notyoutube.com"))
    }

    @Test
    fun blockedTelemetryRequestUpdatesTelemetryStats() {
        FilterListParser.parseLine("||google-analytics.com^")?.let(engine::addRule)
        val result = engine.evaluate("https://www.google-analytics.com/collect", null, false)
        assertTrue(result.isBlocked)
        assertEquals(BlockCategory.TRACKER_TELEMETRY, result.category)
        assertEquals(1L, statsRepository.trackersBlockedFlow.value)
        assertEquals(1L, statsRepository.requestsEvaluatedFlow.value)
    }

    @Test
    fun adAndTrackerSubdomainsOfGoogleApisCanBeBlockedWithoutBlockingPlayerApis() {
        FilterListParser.parseLine("||imasdk.googleapis.com^")?.let(engine::addRule)
        FilterListParser.parseLine("||firebaseinstallations.googleapis.com^")?.let(engine::addRule)

        assertTrue(engine.evaluate("https://imasdk.googleapis.com/js/sdkloader/ima3.js", null, false).isBlocked)
        assertTrue(engine.evaluate("https://firebaseinstallations.googleapis.com/v1/installations", null, false).isBlocked)
        assertFalse(engine.evaluate("https://youtubei.googleapis.com/youtubei/v1/player", null, false).isBlocked)
        assertFalse(engine.evaluate("https://fonts.googleapis.com/css2?family=Roboto", null, false).isBlocked)
    }
}
