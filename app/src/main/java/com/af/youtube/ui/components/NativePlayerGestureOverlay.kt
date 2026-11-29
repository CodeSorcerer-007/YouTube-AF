package com.af.youtube.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.af.youtube.R
import com.af.youtube.ui.theme.TabularNumericStyle
import kotlinx.coroutines.delay

/**
 * Pure non-intercepting transient HUD pill for fullscreen edge brightness & volume adjustments.
 * Touch detection runs natively inside YouTubeWebView so system edge-back gestures and taps work unimpeded.
 */
@Composable
fun NativePlayerGestureOverlay(
    visible: Boolean,
    isBrightness: Boolean,
    percent: Int,
    triggerNonce: Int,
    modifier: Modifier = Modifier
) {
    var showHud by remember { mutableStateOf(false) }

    LaunchedEffect(visible, triggerNonce) {
        if (visible && triggerNonce > 0) {
            showHud = true
            delay(2200)
            showHud = false
        } else {
            showHud = false
        }
    }

    val title = stringResource(if (isBrightness) R.string.hud_brightness else R.string.hud_volume)

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xD90E0E12),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isBrightness) {
                            Icons.Default.BrightnessHigh
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$title ${percent.coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                        color = Color.White,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
}
