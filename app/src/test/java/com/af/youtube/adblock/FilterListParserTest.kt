package com.af.youtube.adblock

import com.af.youtube.adblock.filter.FilterListParser
import com.af.youtube.adblock.model.AdBlockRule
import com.af.youtube.adblock.model.ResourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class FilterListParserTest {

    @Test
    fun testParseDomainBlockRule() {
        val rule = FilterListParser.parseLine("||googleads.g.doubleclick.net^")
        assertNotNull(rule)
        assertTrue(rule is AdBlockRule.NetworkRule)
        val netRule = rule as AdBlockRule.NetworkRule
        assertFalse(netRule.isException)
        assertTrue(netRule.isDomainAnchor)
        assertEquals("googleads.g.doubleclick.net", netRule.domainTarget)
    }

    @Test
    fun testParseExceptionRule() {
        val rule = FilterListParser.parseLine("@@||googlevideo.com^")
        assertNotNull(rule)
        assertTrue(rule is AdBlockRule.NetworkRule)
        val netRule = rule as AdBlockRule.NetworkRule
        assertTrue(netRule.isException)
        assertEquals("googlevideo.com", netRule.domainTarget)
    }

    @Test
    fun testParseCosmeticRule() {
        val rule = FilterListParser.parseLine("m.youtube.com##.ad-container")
        assertNotNull(rule)
        assertTrue(rule is AdBlockRule.CosmeticRule)
        val cosRule = rule as AdBlockRule.CosmeticRule
        assertTrue(cosRule.appliesTo("m.youtube.com"))
        assertFalse(cosRule.appliesTo("vimeo.com"))
        assertEquals(".ad-container", cosRule.selector)
    }

    @Test
    fun testParseOptionsAndResourceTypes() {
        val rule = FilterListParser.parseLine("||adservice.google.com^\$script,image")
        assertNotNull(rule)
        assertTrue(rule is AdBlockRule.NetworkRule)
        val netRule = rule as AdBlockRule.NetworkRule
        assertNotNull(netRule.allowedResourceTypes)
        assertTrue(netRule.matchesResourceType(ResourceType.SCRIPT))
        assertTrue(netRule.matchesResourceType(ResourceType.IMAGE))
        assertFalse(netRule.matchesResourceType(ResourceType.MEDIA))
    }

    @Test
    fun testIgnoreCommentsAndEmptyLines() {
        assertNull(FilterListParser.parseLine("! This is a comment"))
        assertNull(FilterListParser.parseLine("[Adblock Plus 2.0]"))
        assertNull(FilterListParser.parseLine("   "))
    }

    @Test
    fun testParseStream() {
        val content = """
            ! Core test list
            ||doubleclick.net^
            @@||googlevideo.com^
            m.youtube.com##.ytp-ad-overlay
        """.trimIndent()
        val rules = FilterListParser.parse(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))
        assertEquals(3, rules.size)
    }

    @Test
    fun testUnsupportedCosmeticExceptionsAndScriptletsAreSkipped() {
        val content = """
            ! Supported rules
            ||ads.youtube.com^
            m.youtube.com##.ytp-ad-module
            ! Unsupported cosmetic exceptions, scriptlets, snippets (must be skipped)
            youtube.com#@#.ad-showing
            m.youtube.com#@?#.ytp-ad
            youtube.com##+js(json-prune, adPlacements)
            youtube.com#@#+js(set, ytInitialPlayerResponse, undefined)
            youtube.com#${'$'}#abort-on-property-read adPlacements
            youtube.com#${'$'}?hide-if-contains ads
        """.trimIndent()
        val rules = FilterListParser.parse(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))
        assertEquals(2, rules.size)
    }

    @Test
    fun testUnsupportedNetworkBlockingModifiersAreSkipped() {
        val content = """
            ! Supported network blocking rules
            ||doubleclick.net^
            ||adservice.google.com/ads^${'$'}script,xmlhttprequest
            ! Supported MAIN_FRAME-only rule (via ${'$'}document)
            ||blocked-doc.example^${'$'}document
            ! Unsupported blocking options must be skipped instead of widening into blanket blocks
            ||youtube.com^${'$'}popup
            ||googlevideo.com^${'$'}third-party
            ||ytimg.com^${'$'}~third-party
            ||youtube.com^${'$'}csp=script-src 'self'
            ||youtube.com/api^${'$'}redirect=noopjson
            ||youtube.com/x^${'$'}removeparam=si
            ! Exception rule
            @@||partner.example.com^
        """.trimIndent()
        val rules = FilterListParser.parse(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))
        assertEquals(4, rules.size)
        val docRule = rules[2] as com.af.youtube.adblock.model.AdBlockRule.NetworkRule
        assertEquals(setOf(com.af.youtube.adblock.model.ResourceType.MAIN_FRAME), docRule.allowedResourceTypes)
    }
}
