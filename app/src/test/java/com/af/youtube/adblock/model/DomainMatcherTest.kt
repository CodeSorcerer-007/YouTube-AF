package com.af.youtube.adblock.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainMatcherTest {

    @Test
    fun matchesBoundary_preventsFalseSubstringDomainMatches() {
        assertTrue(DomainMatcher.matchesBoundary("youtube.com", "youtube.com"))
        assertTrue(DomainMatcher.matchesBoundary("m.youtube.com", "youtube.com"))
        assertTrue(DomainMatcher.matchesBoundary("music.youtube.com", "youtube.com"))
        assertFalse(DomainMatcher.matchesBoundary("notyoutube.com", "youtube.com"))
        assertFalse(DomainMatcher.matchesBoundary("youtube.com.evil.org", "youtube.com"))
        assertFalse(DomainMatcher.matchesBoundary("", "youtube.com"))
    }

    @Test
    fun registrableDomainAndSameSite_handleMultiPartSldsCorrectly() {
        assertEquals("youtube.com", DomainMatcher.registrableDomain("m.youtube.com"))
        assertEquals("example.co.uk", DomainMatcher.registrableDomain("ads.sub.example.co.uk"))
        assertTrue(DomainMatcher.isSameSite("i.ytimg.com", "s.ytimg.com"))
        assertFalse(DomainMatcher.isSameSite("doubleclick.net", "m.youtube.com"))
    }
}
