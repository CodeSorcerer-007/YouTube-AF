package com.af.youtube.webview

import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * Single authoritative URL and intent sanitizer shared across [MainActivity] deep links
 * and [YouTubeWebViewClient] navigation interception.
 */
object YouTubeUrlSanitizer {

    sealed interface AppRedirectResult {
        data class LoadInWebView(val url: String) : AppRedirectResult
        data class OpenExternal(val uri: Uri) : AppRedirectResult
        data object Block : AppRedirectResult
    }

    private val TRACKING_QUERY_PARAMS = setOf("si")

    private val PERMITTED_WEBVIEW_SUFFIXES = listOf(
        "youtube.com",
        "youtube-nocookie.com",
        "youtu.be",
        "googlevideo.com",
        "google.com",
        "gstatic.com",
        "googleusercontent.com",
        "ytimg.com"
    )

    private val TRUSTED_INTENT_YOUTUBE_SUFFIXES = listOf(
        "youtube.com",
        "youtube-nocookie.com",
        "youtu.be"
    )

    private val ALLOWED_EXTERNAL_BROWSER_HOSTS = listOf(
        "accounts.google.com",
        "myaccount.google.com",
        "support.google.com",
        "policies.google.com"
    )

    private val ACCOUNTS_GOOGLE_HOST_REGEX =
        Regex("""^accounts\.google\.(?:com|[a-z]{2}|co\.[a-z]{2}|com\.[a-z]{2})$""")

    fun isPermittedWebViewHost(host: String): Boolean {
        val normalized = host.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return false
        if (PERMITTED_WEBVIEW_SUFFIXES.any { normalized == it || normalized.endsWith(".$it") }) {
            return true
        }
        return ACCOUNTS_GOOGLE_HOST_REGEX.matches(normalized)
    }

    fun isTrustedYouTubeHost(host: String): Boolean {
        val normalized = host.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return false
        return TRUSTED_INTENT_YOUTUBE_SUFFIXES.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun isAllowedExternalBrowserHost(host: String): Boolean {
        val normalized = host.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return false
        return ALLOWED_EXTERNAL_BROWSER_HOSTS.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun hasTrackingParams(uri: Uri): Boolean =
        TRACKING_QUERY_PARAMS.any { uri.queryParameterNames.contains(it) }

    fun stripTrackingParams(uri: Uri, forceHttps: Boolean = false): String {
        val builder = uri.buildUpon().clearQuery()
        if (forceHttps) {
            builder.scheme("https")
        }
        for (name in uri.queryParameterNames) {
            if (name !in TRACKING_QUERY_PARAMS) {
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
        }
        return builder.build().toString()
    }

    fun resolveVndYouTubeUrl(uri: Uri): String {
        val ssp = uri.schemeSpecificPart?.removePrefix("//")?.trim() ?: ""
        val paramV = uri.getQueryParameter("v")?.trim().orEmpty()
        val pathBeforeQuery = ssp.substringBefore('?').trim('/')
        val cleanQuery = uri.queryParameterNames
            .filterNot { it in TRACKING_QUERY_PARAMS }
            .flatMap { name ->
                uri.getQueryParameters(name).map { value ->
                    "${Uri.encode(name)}=${Uri.encode(value)}"
                }
            }
            .joinToString("&")
        val queryWithQuestion = cleanQuery.takeIf { it.isNotEmpty() }?.let { "?$it" } ?: ""
        val rawUrl = when {
            paramV.isNotEmpty() -> "https://m.youtube.com/watch$queryWithQuestion"
            pathBeforeQuery.isNotEmpty() && !pathBeforeQuery.contains('/') &&
                !pathBeforeQuery.equals("watch", ignoreCase = true) && !pathBeforeQuery.contains('.') ->
                "https://m.youtube.com/watch?v=${Uri.encode(pathBeforeQuery)}" +
                    (cleanQuery.takeIf { it.isNotEmpty() }?.let { "&$it" } ?: "")
            pathBeforeQuery.isNotEmpty() -> "https://m.youtube.com/$pathBeforeQuery$queryWithQuestion"
            else -> "https://m.youtube.com/"
        }
        return rawUrl
    }

    fun normalizeExternalIntentUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme == "vnd.youtube") {
            return resolveVndYouTubeUrl(parsed)
        }
        if (scheme != "https" && scheme != "http") return null
        val host = parsed.host?.lowercase(Locale.ROOT) ?: return null
        if (!isTrustedYouTubeHost(host)) return null
        return stripTrackingParams(parsed, forceHttps = true)
    }

    fun resolveAppRedirect(urlString: String, parseUriFn: (String) -> Intent = {
        Intent.parseUri(it, Intent.URI_INTENT_SCHEME)
    }): AppRedirectResult {
        val uri = runCatching { Uri.parse(urlString) }.getOrNull() ?: return AppRedirectResult.Block
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return AppRedirectResult.Block

        if (scheme == "vnd.youtube") {
            return AppRedirectResult.LoadInWebView(resolveVndYouTubeUrl(uri))
        }
        if (scheme != "intent") {
            return AppRedirectResult.Block
        }

        val parsedIntent = runCatching { parseUriFn(urlString) }.getOrNull() ?: return AppRedirectResult.Block
        val fallbackUrl = parsedIntent.getStringExtra("browser_fallback_url")?.trim()
        if (!fallbackUrl.isNullOrEmpty()) {
            val fallbackUri = runCatching { Uri.parse(fallbackUrl) }.getOrNull() ?: return AppRedirectResult.Block
            val fallbackScheme = fallbackUri.scheme?.lowercase(Locale.ROOT) ?: ""
            if (fallbackScheme != "https" && fallbackScheme != "http") {
                return AppRedirectResult.Block
            }
            val fallbackHost = fallbackUri.host?.lowercase(Locale.ROOT) ?: ""
            return when {
                isPermittedWebViewHost(fallbackHost) -> {
                    val sanitized = stripTrackingParams(fallbackUri, forceHttps = true)
                    AppRedirectResult.LoadInWebView(sanitized)
                }
                isAllowedExternalBrowserHost(fallbackHost) -> {
                    AppRedirectResult.OpenExternal(fallbackUri.buildUpon().scheme("https").build())
                }
                else -> AppRedirectResult.Block
            }
        }

        val rawHost = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (rawHost.isNotEmpty() && !isPermittedWebViewHost(rawHost)) {
            return AppRedirectResult.Block
        }
        val targetHost = if (isPermittedWebViewHost(rawHost)) rawHost else "m.youtube.com"
        val reconstructed = uri.buildUpon()
            .scheme("https")
            .authority(targetHost)
            .build()
        return AppRedirectResult.LoadInWebView(stripTrackingParams(reconstructed, forceHttps = true))
    }
}
