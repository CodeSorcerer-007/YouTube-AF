package com.af.youtube.ui.components

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.af.youtube.R
import com.af.youtube.ui.theme.LocalAFSemanticColors
import com.af.youtube.webview.FullscreenEdgeGestureHelper

/**
 * Coordinates the native HTML5 fullscreen video container, edge brightness/volume HUD,
 * and floating Fit/Fill aspect-ratio pill above the WebView slots.
 */
@Composable
fun BoxScope.FullscreenVideoOverlay(
    fullscreenCustomView: View?,
    isAnyFullscreen: Boolean,
    isInPipMode: Boolean,
    gestureControlsEnabled: Boolean,
    isGestureEdgeActive: () -> Boolean,
    onEdgeHapticTick: () -> Unit,
    gestureHudIsBrightness: Boolean,
    gestureHudPercent: Int,
    gestureHudNonce: Int,
    onEdgeGestureUpdate: (isBrightness: Boolean, percent: Int) -> Unit,
    showFullscreenPill: Boolean,
    fullscreenExtendedMode: Boolean,
    onToggleFullscreenExtendedMode: () -> Unit
) {
    val semanticColors = LocalAFSemanticColors.current

    fullscreenCustomView?.let { customView ->
        AndroidView(
            modifier = Modifier
                .zIndex(8f)
                .fillMaxSize()
                .background(Color.Black),
            factory = { ctx ->
                object : FrameLayout(ctx) {
                    private val edgeHelper = FullscreenEdgeGestureHelper(
                        hostView = this,
                        isEnabled = isGestureEdgeActive,
                        onHapticTick = onEdgeHapticTick,
                        onGestureUpdate = onEdgeGestureUpdate
                    )

                    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                        return edgeHelper.dispatchTouchEvent(ev) { forwarded ->
                            super.dispatchTouchEvent(forwarded)
                        }
                    }
                }.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    (customView.parent as? ViewGroup)?.removeView(customView)
                    addView(customView)
                }
            },
            update = { frameLayout ->
                if (customView.parent != frameLayout) {
                    (customView.parent as? ViewGroup)?.removeView(customView)
                    frameLayout.removeAllViews()
                    frameLayout.addView(customView)
                }
            }
        )
    }

    if (isAnyFullscreen && !isInPipMode) {
        NativePlayerGestureOverlay(
            visible = gestureControlsEnabled && gestureHudNonce > 0,
            isBrightness = gestureHudIsBrightness,
            percent = gestureHudPercent,
            triggerNonce = gestureHudNonce,
            modifier = Modifier.zIndex(8.5f)
        )
    }

    AnimatedVisibility(
        visible = isAnyFullscreen && !isInPipMode && showFullscreenPill,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .zIndex(9f)
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 8.dp)
    ) {
        val aspectCd = stringResource(
            if (fullscreenExtendedMode) R.string.fullscreen_mode_extended_cd
            else R.string.fullscreen_mode_fit_cd
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = aspectCd
                }
                .clickable(onClick = onToggleFullscreenExtendedMode)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xD90E0E12),
                border = BorderStroke(
                    0.8.dp,
                    if (fullscreenExtendedMode) semanticColors.shieldGreen.copy(alpha = 0.55f)
                    else Color.White.copy(alpha = 0.22f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = if (fullscreenExtendedMode) Icons.Default.ZoomOutMap else Icons.Default.AspectRatio,
                        contentDescription = null,
                        tint = if (fullscreenExtendedMode) semanticColors.shieldGreen else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (fullscreenExtendedMode) R.string.fullscreen_mode_extended
                            else R.string.fullscreen_mode_fit
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}
