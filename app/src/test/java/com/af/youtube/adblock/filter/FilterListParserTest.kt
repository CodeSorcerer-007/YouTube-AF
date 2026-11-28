package com.af.youtube.adblock.filter

import com.af.youtube.adblock.model.AdBlockRule
import com.af.youtube.adblock.model.PartyScope
import com.af.youtube.adblock.model.ResourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterListParserTest {

    @Test
    fun parseLine_ignoresCommentsHeadersAndBlankLines() {
        assertNull(FilterListParser.parseLine(""))
        assertNull(FilterListParser.parseLine("   "))
        assertNull(FilterListParser.parseLine("! Title: EasyList YouTube"))
        assertNull(FilterListParser.parseLine("[Adblock Plus 2.0]"))
    }

    @Test
    fun parseLine_skipsUnsupportedProceduralAndScriptletSyntax() {
        assertNull(FilterListParser.parseLine("youtube.com#?#ytd-rich-item-renderer:has(.promo)"))
        assertNull(FilterListParser.parseLine("youtube.com#@?#ytd-rich-item-renderer:has(.promo)"))
        assertNull(FilterListParser.parseLine("youtube.com##+js(set-constant, ytInitialPlayerResponse.adPlacements, undefined)"))
        assertNull(FilterListParser.parseLine("youtube.com#@#+js(set-constant, foo, bar)"))
        assertNull(FilterListParser.parseLine("youtube.com#$#abort-on-property-read foo"))
        assertNull(FilterListParser.parseLine("youtube.com#\$?style"))
    }

    @Test
    fun parseLine_parsesCosmeticHideAndExceptionRulesWithBoundaryMatching() {
        val globalHide = FilterListParser.parseLine("##.ytp-ad-module") as AdBlockRule.CosmeticRule
        assertFalse(globalHide.isException)
        assertTrue(globalHide.domains.isEmpty())
        assertEquals(".ytp-ad-module", globalHide.selector)
        assertTrue(globalHide.appliesTo("m.youtube.com"))

        val domainHide = FilterListParser.parseLine("youtube.com,youtu.be##ytd-ad-slot-renderer") as AdBlockRule.CosmeticRule
        assertFalse(domainHide.isException)
        assertEquals(setOf("youtube.com", "youtu.be"), domainHide.domains)
        assertTrue(domainHide.appliesTo("m.youtube.com"))
        assertTrue(domainHide.appliesTo("youtube.com"))
        assertFalse(domainHide.appliesTo("notyoutube.com"))

        val exceptionRule = FilterListParser.parseLine("youtube.com#@#.ad-showing") as AdBlockRule.CosmeticRule
        assertTrue(exceptionRule.isException)
        assertEquals(".ad-showing", exceptionRule.selector)
        assertTrue(exceptionRule.appliesTo("m.youtube.com"))
    }

    @Test
    fun parseLine_parsesDomainAnchorAndExceptionNetworkRules() {
        val blockRule = FilterListParser.parseLine("||doubleclick.net^") as AdBlockRule.NetworkRule
        assertFalse(blockRule.isException)
        assertTrue(blockRule.isDomainAnchor)
        assertEquals("doubleclick.net", blockRule.domainTarget)
        assertEquals(PartyScope.ANY, blockRule.partyScope)

        val allowRule = FilterListParser.parseLine("@@||googlevideo.com^\$domain=youtube.com|m.youtube.com") as AdBlockRule.NetworkRule
        assertTrue(allowRule.isException)
        assertEquals("googlevideo.com", allowRule.domainTarget)
        assertEquals(setOf("youtube.com", "m.youtube.com"), allowRule.applicableDomains)
    }

    @Test
    fun parseLine_parsesPartyScopeResourceTypesBadFilterAndRemoveParam() {
        val thirdParty = FilterListParser.parseLine("||doubleclick.net^\$third-party,script") as AdBlockRule.NetworkRule
        assertEquals(PartyScope.THIRD_PARTY, thirdParty.partyScope)
        assertEquals(setOf(ResourceType.SCRIPT), thirdParty.allowedResourceTypes)

        val thirdPartyShort = FilterListParser.parseLine("||ads.example.com^\$3p") as AdBlockRule.NetworkRule
        assertEquals(PartyScope.THIRD_PARTY, thirdPartyShort.partyScope)

        val firstParty = FilterListParser.parseLine("||ytimg.com^\$~third-party") as AdBlockRule.NetworkRule
        assertEquals(PartyScope.FIRST_PARTY, firstParty.partyScope)

        val firstPartyShort = FilterListParser.parseLine("||ytimg.com^\$1p") as AdBlockRule.NetworkRule
        assertEquals(PartyScope.FIRST_PARTY, firstPartyShort.partyScope)

        val badFilter = FilterListParser.parseLine("||doubleclick.net^\$badfilter") as AdBlockRule.NetworkRule
        assertTrue(badFilter.isBadFilter)
        assertEquals("||doubleclick.net^", badFilter.badFilterKey())

        val removeParam = FilterListParser.parseLine("||youtube.com^\$removeparam=si") as AdBlockRule.NetworkRule
        assertEquals(setOf("si"), removeParam.removeParams)
    }

    @Test
    fun parseLine_ignoresUnsupportedNetworkModifiersSafely() {
        assertNull(FilterListParser.parseLine("||example.com^\$popup"))
        assertNull(FilterListParser.parseLine("||example.com^\$csp=script-src 'none'"))
        assertNull(FilterListParser.parseLine("||example.com^\$redirect=noopjs"))
        assertNull(FilterListParser.parseLine("||example.com^\$header=X-Test"))
        assertNull(FilterListParser.parseLine("||example.com^\$denyallow=sub.example.com"))
    }

    @Test
    fun parseStream_readsValidRulesAndSkipsComments() {
        val raw = """
            ! Comment header
            [Adblock Plus 2.0]
            ||pagead2.googlesyndication.com^
            youtube.com##.ytd-promoted-sparkles-web-renderer
            youtube.com#@#.ad-showing
            youtube.com##+js(ignored-scriptlet)
        """.trimIndent()

        val parsed = FilterListParser.parse(raw.byteInputStream())
        assertEquals(3, parsed.size)
        assertNotNull(parsed[0] as? AdBlockRule.NetworkRule)
        assertNotNull(parsed[1] as? AdBlockRule.CosmeticRule)
        assertTrue((parsed[2] as AdBlockRule.CosmeticRule).isException)
    }
}
