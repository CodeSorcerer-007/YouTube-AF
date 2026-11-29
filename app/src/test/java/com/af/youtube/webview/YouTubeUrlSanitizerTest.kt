package com.af.youtube.webview

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class YouTubeUrlSanitizerTest {

    @Test
    fun isPermittedWebViewHost_rejectsSpoofedSubstringsAndAcceptsValidHosts() {
        assertTrue(YouTubeUrlSanitizer.isPermittedWebViewHost("m.youtube.com"))
        assertTrue(YouTubeUrlSanitizer.isPermittedWebViewHost("www.youtube-nocookie.com"))
        assertTrue(YouTubeUrlSanitizer.isPermittedWebViewHost("accounts.google.co.in"))
        assertFalse(YouTubeUrlSanitizer.isPermittedWebViewHost("evil-youtube.com"))
        assertFalse(YouTubeUrlSanitizer.isPermittedWebViewHost("youtube.com.attacker.tld"))
        assertFalse(YouTubeUrlSanitizer.isPermittedWebViewHost(""))
    }

    @Test
    fun resolveAppRedirect_blocksDangerousOrExternalFallbackUrls() {
        val evilIntent =
            "intent://watch?v=aqz-KE-bpKQ#Intent;scheme=https;package=com.google.android.youtube;S.browser_fallback_url=https%3A%2F%2Fevil.example.com%2Fphish;end"
        assertEquals(YouTubeUrlSanitizer.AppRedirectResult.Block, YouTubeUrlSanitizer.resolveAppRedirect(evilIntent))

        val jsFallbackIntent =
            "intent://watch?v=1#Intent;scheme=https;S.browser_fallback_url=javascript%3Aalert(1);end"
        assertEquals(YouTubeUrlSanitizer.AppRedirectResult.Block, YouTubeUrlSanitizer.resolveAppRedirect(jsFallbackIntent))

        val fileFallbackIntent =
            "intent://watch?v=1#Intent;scheme=https;S.browser_fallback_url=file%3A%2F%2F%2Fetc%2Fpasswd;end"
        assertEquals(YouTubeUrlSanitizer.AppRedirectResult.Block, YouTubeUrlSanitizer.resolveAppRedirect(fileFallbackIntent))
    }

    @Test
    fun resolveAppRedirect_sanitizesValidYouTubeFallbackAndVndSchemes() {
        val ytIntent =
            "intent://m.youtube.com/watch?v=aqz-KE-bpKQ&si=TRACK123#Intent;scheme=https;package=com.google.android.youtube;S.browser_fallback_url=http%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3Daqz-KE-bpKQ%26si%3DTRACK123;end"
        val resolved = YouTubeUrlSanitizer.resolveAppRedirect(ytIntent)
        assertTrue(resolved is YouTubeUrlSanitizer.AppRedirectResult.LoadInWebView)
        assertEquals(
            "https://m.youtube.com/watch?v=aqz-KE-bpKQ",
            (resolved as YouTubeUrlSanitizer.AppRedirectResult.LoadInWebView).url
        )

        val accountIntent =
            "intent://accounts.google.com/ServiceLogin#Intent;scheme=https;S.browser_fallback_url=https%3A%2F%2Faccounts.google.com%2FServiceLogin;end"
        assertTrue(
            YouTubeUrlSanitizer.resolveAppRedirect(accountIntent) is YouTubeUrlSanitizer.AppRedirectResult.LoadInWebView
        )

        assertEquals(
            "https://m.youtube.com/watch?v=aqz-KE-bpKQ",
            YouTubeUrlSanitizer.normalizeExternalIntentUrl("vnd.youtube://aqz-KE-bpKQ?si=stripme")
        )
        assertEquals(
            "https://youtu.be/aqz-KE-bpKQ",
            YouTubeUrlSanitizer.normalizeExternalIntentUrl("http://youtu.be/aqz-KE-bpKQ?si=stripme")
        )
        assertNull(YouTubeUrlSanitizer.normalizeExternalIntentUrl("https://evil.example.com/watch?v=123"))
    }
}
