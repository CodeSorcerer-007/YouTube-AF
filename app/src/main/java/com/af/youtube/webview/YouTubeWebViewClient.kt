package com.af.youtube.webview

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.engine.UrlPatternMatcher
import java.io.ByteArrayInputStream
import java.util.Locale

class YouTubeWebViewClient(
    private val context: Context,
    private val engine: AdBlockEngine,
    private val onPageFinishedCallback: ((String) -> Unit)? = null,
    private val onUrlUpdatedCallback: ((String) -> Unit)? = null,
    private val onMainFrameErrorCallback: ((errorCode: Int, description: String, failingUrl: String) -> Unit)? = null,
    private val onMainFrameRecoveredCallback: (() -> Unit)? = null
) : WebViewClient() {

    private val tag = "AFShields"

    @Volatile
    var lastCommittedUrl: String = ""
        private set

    @Volatile
    private var hasMainFrameErrorThisLoad: Boolean = false

    private val cachedScriptlet: String by lazy {
        try {
            context.assets.open("filters/youtube_shields_scriptlet.js").use {
                it.bufferedReader(Charsets.UTF_8).readText()
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to load shields scriptlet: ${e.message}")
            ""
        }
    }

    init {
        setupServiceWorkerInterception()
    }

    private fun setupServiceWorkerInterception() {
        try {
            val swController = ServiceWorkerControllerCompat.getInstance()
            swController.setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                    return interceptRequest(request)
                }
            })
            Log.d(tag, "ServiceWorker interception enabled successfully")
        } catch (e: Throwable) {
            Log.w(tag, "ServiceWorker interception not supported or restricted: ${e.message}")
        }
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        if (request == null) return null
        return interceptRequest(request)
    }

    private fun interceptRequest(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url.toString()
        val headers = request.requestHeaders
        val isForMainFrame = request.isForMainFrame

        val result = engine.evaluate(
            url = url,
            headers = headers,
            isForMainFrame = isForMainFrame
        )

        if (result.isBlocked) {
            Log.i(tag, "[BLOCKED] (${result.category}) $url | Rule: ${result.matchedRule?.raw}")
            return WebResourceResponse(
                "text/plain",
                "UTF-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }

        return null
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return false
        val urlString = uri.toString()
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: ""

        // Handle YouTube intent:// and vnd.youtube: scheme redirects that try to open the native app
        if (scheme == "intent" || scheme == "vnd.youtube") {
            try {
                if (scheme == "vnd.youtube") {
                    val ssp = uri.schemeSpecificPart?.removePrefix("//")?.trim() ?: ""
                    val videoId = ssp.substringBefore('?').substringBefore('/').trim()
                    val query = uri.query?.let { "?$it" } ?: ""
                    val targetUrl = if (videoId.isNotEmpty() && !videoId.contains(".")) {
                        "https://m.youtube.com/watch?v=$videoId"
                    } else {
                        "https://m.youtube.com/${uri.path ?: ""}$query"
                    }
                    view?.post { view.loadUrl(targetUrl) }
                    return true
                }
                val parsedIntent = android.content.Intent.parseUri(urlString, android.content.Intent.URI_INTENT_SCHEME)
                val fallbackUrl = parsedIntent.getStringExtra("browser_fallback_url")
                if (!fallbackUrl.isNullOrEmpty()) {
                    view?.post { view.loadUrl(fallbackUrl) }
                    return true
                }
                val rawHost = uri.host ?: "m.youtube.com"
                val path = uri.path ?: ""
                val query = uri.query?.let { "?$it" } ?: ""
                val targetHost = if (rawHost.contains("youtube.com")) rawHost else "m.youtube.com"
                val httpsUrl = "https://$targetHost$path$query"
                view?.post { view.loadUrl(httpsUrl) }
                return true
            } catch (e: Exception) {
                Log.w(tag, "Failed to parse intent URI: ${e.message}")
            }
            return true // Prevent WebView from loading unknown scheme
        }

        val host = uri.host?.lowercase(Locale.ROOT) ?: ""

        // Strictly permit YouTube and Google authentication navigation inside the WebView
        if (isPermittedHost(host)) {
            return false // Allow WebView to load
        }

        // For external websites (e.g. links in video descriptions or creator comments),
        // cleanly open them in the device's default system browser.
        if (scheme == "http" || scheme == "https") {
            try {
                val browserIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                Log.d(tag, "Opened external link in system browser: $urlString")
            } catch (e: Exception) {
                Log.w(tag, "Failed to launch external browser for $urlString: ${e.message}")
            }
            return true
        }

        Log.w(tag, "Blocked unsupported scheme or tracking URL: $urlString")
        return true
    }

    private fun isPermittedHost(host: String): Boolean {
        if (host.isEmpty()) return false
        val allowedSuffixes = listOf(
            "youtube.com",
            "youtube-nocookie.com",
            "youtu.be",
            "googlevideo.com",
            "google.com",
            "gstatic.com",
            "googleusercontent.com",
            "ytimg.com"
        )
        if (allowedSuffixes.any { host == it || host.endsWith(".$it") }) return true
        // Permit regional Google Account sign-in domains (e.g., accounts.google.co.in / accounts.google.de)
        return host.startsWith("accounts.google.")
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        hasMainFrameErrorThisLoad = false
        if (!url.isNullOrEmpty() && !url.startsWith("about:")) {
            lastCommittedUrl = url
            onUrlUpdatedCallback?.invoke(url)
        }
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        super.onPageCommitVisible(view, url)
        if (view != null && url != null) {
            if (!url.startsWith("about:")) {
                lastCommittedUrl = url
                onUrlUpdatedCallback?.invoke(url)
            }
            if (!hasMainFrameErrorThisLoad) {
                onMainFrameRecoveredCallback?.invoke()
            }
            injectShields(view, url)
            onPageFinishedCallback?.invoke(url)
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        if (view != null && url != null) {
            if (!url.startsWith("about:")) {
                lastCommittedUrl = url
                onUrlUpdatedCallback?.invoke(url)
            }
            if (!hasMainFrameErrorThisLoad) {
                onMainFrameRecoveredCallback?.invoke()
            }
            injectShields(view, url)
            onPageFinishedCallback?.invoke(url)
        }
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        // YouTube is a Single Page App (SPA) that navigates via pushState;
        // re-inject shields on every in-app URL update.
        if (view != null && url != null) {
            if (!url.startsWith("about:")) {
                lastCommittedUrl = url
                onUrlUpdatedCallback?.invoke(url)
            }
            injectShields(view, url)
        }
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: android.webkit.WebResourceError?
    ) {
        super.onReceivedError(view, request, error)
        if (request?.isForMainFrame == true && error != null) {
            val code = error.errorCode
            val desc = error.description?.toString().orEmpty()
            // Ignore benign aborted requests caused by rapid SPA/redirect transitions
            if (desc.contains("ERR_ABORTED", ignoreCase = true) || code == ERROR_UNSUPPORTED_SCHEME) {
                return
            }
            hasMainFrameErrorThisLoad = true
            Log.e(tag, "MainFrame error ($code): $desc on ${request.url}")
            onMainFrameErrorCallback?.invoke(code, desc, request.url.toString())
        }
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        if (request?.isForMainFrame == true && errorResponse != null) {
            val status = errorResponse.statusCode
            Log.e(tag, "HTTP error $status on ${request.url}")
            if (status >= 500) {
                hasMainFrameErrorThisLoad = true
                onMainFrameErrorCallback?.invoke(status, "HTTP $status ${errorResponse.reasonPhrase}", request.url.toString())
            }
        }
    }

    override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
        val didCrash = detail?.didCrash() ?: false
        Log.e(tag, "Render process gone! didCrash = $didCrash, priorityAtExit = ${detail?.rendererPriorityAtExit()}")
        view?.post {
            try {
                view.loadUrl("https://m.youtube.com")
            } catch (e: Exception) {
                Log.e(tag, "Failed to reload after render process gone: ${e.message}")
            }
        }
        return true
    }

    private fun injectShields(view: WebView, url: String) {
        try {
            val shieldsOn = engine.isEnabled
            val cosmeticOn = engine.isCosmeticEnabled
            view.evaluateJavascript(
                "window.__af_shields_enabled = $shieldsOn; window.__af_cosmetic_enabled = $cosmeticOn;",
                null
            )

            val domain = UrlPatternMatcher.extractDomainFromUrl(url)
            if (shieldsOn && cosmeticOn) {
                val cosmeticJs = engine.cosmeticManager.generateInjectionJs(domain)
                if (cosmeticJs.isNotEmpty()) {
                    view.evaluateJavascript(cosmeticJs, null)
                }
            } else {
                view.evaluateJavascript(engine.cosmeticManager.generateRemovalJs(), null)
            }

            if (cachedScriptlet.isNotEmpty()) {
                view.evaluateJavascript(cachedScriptlet, null)
            }
        } catch (e: Exception) {
            Log.e(tag, "Error injecting shields: ${e.message}")
        }
    }
}
