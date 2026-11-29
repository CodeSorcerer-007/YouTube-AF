package com.af.youtube.ui.components

import android.content.Context
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.af.youtube.IncomingActionEvent
import com.af.youtube.webview.YouTubeWebView
import kotlin.math.roundToInt

/**
 * Computes the layout and transform modifier for a WebView slot depending on its active role
 * (foreground player/feed, docked in-app miniplayer cutout, or parked hidden background slot).
 */
@Composable
fun BoxScope.WebViewSlotHost(
    slotIdx: Int,
    slotRole: String,
    isFullscreenOrPip: Boolean,
    isForeground: Boolean,
    dragPx: Float,
    dragFraction: Float,
    miniCutoutBaseOffset: IntOffset?,
    miniOffsetX: Float,
    miniOffsetY: Float,
    miniCardAlpha: Float,
    dynamicDockBottomDp: Dp,
    minimizedSlot: Int?,
    isInPipMode: Boolean,
    incomingActionEvent: IncomingActionEvent?,
    onObtainWebView: (Context, Int) -> YouTubeWebView,
    onConsumePendingRecoveryUrl: (Int) -> String?,
    onMarkActionHandled: (Long) -> Unit,
    onOpenShieldsSheet: () -> Unit,
    onConsumeIncomingAction: (Long) -> Unit,
    onAttachAudioWebView: (YouTubeWebView) -> Unit,
    hapticFeedbackEnabled: Boolean
) {
    val slotModifier = when (slotRole) {
        "FG" -> {
            val baseMod = if (isFullscreenOrPip) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
            }
            baseMod
                .zIndex(0f)
                .graphicsLayer {
                    if (!isFullscreenOrPip && dragPx > 0f) {
                        translationY = dragPx * 0.58f
                        val s = 1f - 0.14f * dragFraction
                        scaleX = s
                        scaleY = s
                    }
                }
        }
        "MINI" -> {
            val anchorMod = miniCutoutBaseOffset?.let { base ->
                Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            base.x + miniOffsetX.roundToInt(),
                            base.y + miniOffsetY.roundToInt()
                        )
                    }
            } ?: Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 10.dp, bottom = dynamicDockBottomDp + 2.5.dp)
                .offset { IntOffset(miniOffsetX.roundToInt(), miniOffsetY.roundToInt()) }

            anchorMod
                .size(width = 128.dp, height = 72.dp)
                .clip(RoundedCornerShape(topStart = 13.dp))
                .zIndex(3f)
                .graphicsLayer { alpha = miniCardAlpha }
        }
        else -> {
            Modifier
                .align(Alignment.TopStart)
                .size(1.dp)
                .zIndex(-1f)
                .graphicsLayer { alpha = 0f }
        }
    }

    AndroidView(
        modifier = slotModifier,
        factory = { ctx ->
            val wv = onObtainWebView(ctx, slotIdx)
            val isPipTarget = isInPipMode && minimizedSlot != null && slotIdx == minimizedSlot
            if (!isPipTarget && slotRole == "FG") {
                wv.isMiniPlayerTouchLocked = false
                wv.setInAppMiniPlayer(false)
            }
            val recoverUrl = onConsumePendingRecoveryUrl(slotIdx)
            if (!recoverUrl.isNullOrBlank()) {
                wv.loadUrl(recoverUrl)
            } else if (wv.url.isNullOrEmpty() && slotIdx == 0 && minimizedSlot == null) {
                val ev = incomingActionEvent
                if (ev != null) {
                    onMarkActionHandled(ev.nonce)
                    when (ev) {
                        is IncomingActionEvent.OpenUrl -> wv.loadUrl(ev.url)
                        is IncomingActionEvent.OpenSearch -> wv.openYouTubeSearch()
                        is IncomingActionEvent.OpenShields -> {
                            wv.openYouTubeHome()
                            onOpenShieldsSheet()
                        }
                    }
                    onConsumeIncomingAction(ev.nonce)
                } else {
                    wv.openYouTubeHome()
                }
            }
            onAttachAudioWebView(wv)
            wv
        },
        update = { webView ->
            webView.isCustomHapticFeedbackEnabled = hapticFeedbackEnabled
            webView.isMiniPlayerTouchLocked = !isForeground
            if (webView.lastVisualRole != slotRole) {
                webView.lastVisualRole = slotRole
                if (slotRole != "PARKED") {
                    webView.forceViewportRelayout()
                }
            }
        }
    )
}
