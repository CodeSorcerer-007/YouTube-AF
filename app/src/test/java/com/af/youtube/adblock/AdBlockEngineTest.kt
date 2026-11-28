package com.af.youtube.adblock

import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListParser
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

class AdBlockEngineTest {

    private lateinit var statsRepository: AdBlockStatsRepository
    private lateinit var engine: AdBlockEngine

    @Before
    fun setUp() {
        statsRepository = AdBlockStatsRepository()
        engine = AdBlockEngine(statsRepository)
    }

    @Test
    fun testBlocksKnownAdNetworks() {
        val rule1 = FilterListParser.parseLine("||googleads.g.doubleclick.net^")!!
        val rule2 = FilterListParser.parseLine("||pagead2.googlesyndication.com^")!!
        val rule3 = FilterListParser.parseLine("||www.youtube.com/api/stats/ads*")!!

        engine.addRule(rule1)
        engine.addRule(rule2)
        engine.addRule(rule3)

        val res1 = engine.evaluate("https://googleads.g.doubleclick.net/pagead/ads?client=ca-pub", null, false)
        assertTrue(res1.isBlocked)
        assertEquals(BlockCategory.ADVERTISEMENT, res1.category)

        val res2 = engine.evaluate("https://www.youtube.com/api/stats/ads?ns=yt", null, false)
        assertTrue(res2.isBlocked)

        assertEquals(2L, statsRepository.adsBlockedFlow.value)
    }

    @Test
    fun testEssentialVideoPlaybackNeverBlocked() {
        val videoUrl = "https://rr3---sn-4g5ednkk.googlevideo.com/videoplayback?expire=1710000000&ei=xyz"
        val res = engine.evaluate(videoUrl, null, false)
        assertFalse(res.isBlocked)

        val imgUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"
        val resImg = engine.evaluate(imgUrl, null, false)
        assertFalse(resImg.isBlocked)
    }

    @Test
    fun testAuthenticationDomainsNeverBlocked() {
        val authUrl = "https://accounts.google.com/ServiceLogin?service=youtube"
        val res = engine.evaluate(authUrl, null, false)
        assertFalse(res.isBlocked)
    }

    @Test
    fun testWhitelistRulePrecedence() {
        val blockRule = FilterListParser.parseLine("||example.com^")!!
        val allowRule = FilterListParser.parseLine("@@||good.example.com^")!!

        engine.addRule(blockRule)
        engine.addRule(allowRule)

        val blockedRes = engine.evaluate("https://bad.example.com/ad.js", null, false)
        assertTrue(blockedRes.isBlocked)

        val allowedRes = engine.evaluate("https://good.example.com/asset.js", null, false)
        assertFalse(allowedRes.isBlocked)
    }

    @Test
    fun testDisabledEngineAllowsAll() {
        val rule = FilterListParser.parseLine("||doubleclick.net^")!!
        engine.addRule(rule)

        engine.isEnabled = false
        val res = engine.evaluate("https://ad.doubleclick.net/test", null, false)
        assertFalse(res.isBlocked)
    }

    @Test
    fun testCosmeticRuleGeneration() {
        val cosRule = FilterListParser.parseLine("m.youtube.com##.ad-container")!!
        engine.addRule(cosRule)

        val css = engine.cosmeticManager.generateStylesheetForDomain("m.youtube.com")
        assertTrue(css.contains(".ad-container"))
        assertTrue(css.contains("display: none !important"))
    }

    @Test
    fun testTokenBucketIndexFastPatternMatching() {
        val rule1 = FilterListParser.parseLine("||m.youtube.com/ptracking*")!!
        val rule2 = FilterListParser.parseLine("||youtube.com/get_midroll_info*")!!
        engine.addRule(rule1)
        engine.addRule(rule2)

        val res1 = engine.evaluate("https://m.youtube.com/ptracking?video_id=123", null, false)
        assertTrue(res1.isBlocked)

        val res2 = engine.evaluate("https://youtube.com/get_midroll_info?ad_format=2", null, false)
        assertTrue(res2.isBlocked)

        val resSafe = engine.evaluate("https://m.youtube.com/channel/something", null, false)
        assertFalse(resSafe.isBlocked)
    }

    @Test
    fun testUniversalRuleMatchingFallback() {
        // Pattern with short token (< 3 chars) that falls into universal rules
        val rule = FilterListParser.parseLine("||bad.com/*")!!
        engine.addRule(rule)

        val res = engine.evaluate("https://bad.com/a", null, false)
        assertTrue(res.isBlocked)
    }

    @Test
    fun testReactiveShieldAndCosmeticTogglesAndScripts() {
        assertTrue(engine.isEnabledFlow.value)
        assertTrue(engine.isCosmeticEnabledFlow.value)

        engine.isEnabled = false
        assertFalse(engine.isEnabledFlow.value)
        engine.isEnabled = true
        assertTrue(engine.isEnabledFlow.value)

        engine.isCosmeticEnabled = false
        assertFalse(engine.isCosmeticEnabledFlow.value)
        engine.isCosmeticEnabled = true
        assertTrue(engine.isCosmeticEnabledFlow.value)

        engine.addRule(FilterListParser.parseLine("m.youtube.com##.ytd-ad-slot")!!)
        val injectJs = engine.cosmeticManager.generateInjectionJs("m.youtube.com")
        assertTrue(injectJs.contains("__af_cosmetic_enabled === false"))
        assertTrue(injectJs.contains(".ytd-ad-slot"))

        val removeJs = engine.cosmeticManager.generateRemovalJs()
        assertTrue(removeJs.contains("__af_youtube_cosmetic_style__"))
        assertTrue(removeJs.contains("remove()"))
    }

    @Test
    fun testExplicitAdParamsOnWhitelistedHostAreBlocked() {
        val rule = FilterListParser.parseLine("||googlevideo.com/videoplayback*adformat=*")!!
        engine.addRule(rule)

        // Standard videoplayback is allowed
        val cleanVideo = "https://rr3---sn-4g5ednkk.googlevideo.com/videoplayback?expire=1710000000"
        val resClean = engine.evaluate(cleanVideo, null, false)
        assertFalse(resClean.isBlocked)

        // Ad videoplayback with explicit adformat parameter is evaluated and blocked
        val adVideo = "https://rr3---sn-4g5ednkk.googlevideo.com/videoplayback?expire=1710000000&adformat=1_2"
        val resAd = engine.evaluate(adVideo, null, false)
        assertTrue(resAd.isBlocked)
    }
}
