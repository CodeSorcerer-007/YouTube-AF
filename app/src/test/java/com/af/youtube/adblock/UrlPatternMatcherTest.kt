package com.af.youtube.adblock

import com.af.youtube.adblock.engine.UrlPatternMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlPatternMatcherTest {

    @Test
    fun testDomainExtraction() {
        assertEquals("m.youtube.com", UrlPatternMatcher.extractDomainFromUrl("https://m.youtube.com/watch?v=123"))
        assertEquals("youtube.com", UrlPatternMatcher.extractDomainFromUrl("http://youtube.com/channel/abc"))
        assertEquals("googlevideo.com", UrlPatternMatcher.extractDomainFromUrl("//googlevideo.com/videoplayback"))
        assertEquals("example.com", UrlPatternMatcher.extractDomainFromUrl("example.com:8080/path?q=1"))
        assertEquals("sub.domain.org", UrlPatternMatcher.extractDomainFromUrl("https://sub.domain.org/"))
    }

    @Test
    fun testCompileDomainAnchorPattern() {
        val pattern = UrlPatternMatcher.compileAbpPattern("||doubleclick.net^")
        assertNotNull(pattern)
        assertTrue(pattern!!.matcher("https://ad.doubleclick.net/pagead").find())
        assertTrue(pattern.matcher("http://doubleclick.net/ad").find())
        assertFalse(pattern.matcher("https://notdoubleclick.net/").find())
    }

    @Test
    fun testCompileExactStartAnchorPattern() {
        val pattern = UrlPatternMatcher.compileAbpPattern("|http://example.com/ad")
        assertNotNull(pattern)
        assertTrue(pattern!!.matcher("http://example.com/ad").find())
        assertFalse(pattern.matcher("https://example.com/ad").find())
        assertFalse(pattern.matcher("http://other.com/ad").find())
    }

    @Test
    fun testCompileExactEndAnchorPattern() {
        val pattern = UrlPatternMatcher.compileAbpPattern("||example.com/ad.js|")
        assertNotNull(pattern)
        assertTrue(pattern!!.matcher("https://example.com/ad.js").find())
        assertFalse(pattern.matcher("https://example.com/ad.js?tracking=1").find())
    }

    @Test
    fun testCompileWildcardPattern() {
        val pattern = UrlPatternMatcher.compileAbpPattern("||youtube.com/api/stats/ads*")
        assertNotNull(pattern)
        assertTrue(pattern!!.matcher("https://www.youtube.com/api/stats/ads?ns=yt").find())
        assertTrue(pattern.matcher("https://m.youtube.com/api/stats/ads").find())
        assertFalse(pattern.matcher("https://www.youtube.com/watch").find())
    }

    @Test
    fun testCompileRegexLiteralPattern() {
        val pattern = UrlPatternMatcher.compileAbpPattern("/ad[0-9]+\\.js/")
        assertNotNull(pattern)
        assertTrue(pattern!!.matcher("https://example.com/ad123.js").find())
        assertFalse(pattern.matcher("https://example.com/ad.js").find())
    }

    @Test
    fun testCompileEmptyPatternReturnsNull() {
        assertNull(UrlPatternMatcher.compileAbpPattern(""))
        assertNull(UrlPatternMatcher.compileAbpPattern("   "))
    }
}
