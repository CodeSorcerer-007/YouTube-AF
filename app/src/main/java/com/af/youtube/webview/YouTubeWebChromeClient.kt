package com.af.youtube.webview

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ProgressBar

interface FullscreenListener {
    fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onExitFullscreen()
}

interface PageLoadListener {
    fun onProgressChanged(progress: Int)
    fun onTitleReceived(title: String)
}

class YouTubeWebChromeClient(
    private val context: Context,
    private val fullscreenListener: FullscreenListener,
    private val pageLoadListener: PageLoadListener? = null
) : WebChromeClient() {

    private var customView: View? = null
    private var customViewCallback: CustomViewCallback? = null

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        if (customView != null) {
            onHideCustomView()
        }

        // Cleanly detach from any prior parent before attaching to fullscreen container
        (view.parent as? ViewGroup)?.removeView(view)

        customView = view
        customViewCallback = callback
        fullscreenListener.onEnterFullscreen(view, callback)
    }

    override fun onHideCustomView() {
        forceHideCustomView()
    }

    fun forceHideCustomView() {
        val oldView = customView
        val oldCallback = customViewCallback
        if (oldView == null && oldCallback == null) {
            return
        }
        customView = null
        customViewCallback = null

        fullscreenListener.onExitFullscreen()
        oldView?.let { v ->
            (v.parent as? ViewGroup)?.removeView(v)
        }
        oldCallback?.onCustomViewHidden()
    }

    override fun onPermissionRequest(request: PermissionRequest) {
        // Automatically grant protected media & audio focus permissions for video playback
        val requestedResources = request.resources
        val grantedList = mutableListOf<String>()
        for (resource in requestedResources) {
            if (resource == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID) {
                grantedList.add(resource)
            }
        }
        if (grantedList.isNotEmpty()) {
            request.grant(grantedList.toTypedArray())
        } else {
            request.deny()
        }
    }

    override fun getDefaultVideoPoster(): Bitmap {
        // Return 1x1 transparent bitmap to prevent default grey box flicker on HTML5 video
        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    override fun getVideoLoadingProgressView(): View {
        val frameLayout = FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val progressBar = ProgressBar(context).apply {
            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            layoutParams = params
        }
        frameLayout.addView(progressBar)
        return frameLayout
    }

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        pageLoadListener?.onProgressChanged(newProgress)
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        if (!title.isNullOrEmpty()) {
            pageLoadListener?.onTitleReceived(title)
        }
    }

    override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
        if (com.af.youtube.BuildConfig.DEBUG && consoleMessage != null) {
            android.util.Log.d(
                "AFConsole",
                "[${consoleMessage.messageLevel()}] ${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
            )
        }
        return true
    }
}
