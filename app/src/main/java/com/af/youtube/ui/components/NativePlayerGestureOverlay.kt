package com.af.youtube.ui.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.af.youtube.R
import com.af.youtube.ui.theme.TabularNumericStyle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Fullscreen edge-zone vertical drag handler for Display Brightness (left edge)
 * and Media Volume (right edge) with transient pill HUD feedback.
 */
@Composable
fun NativePlayerGestureOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    var activeHudLabel by remember { mutableStateOf<String?>(null) }
    var activeHudPercent by remember { mutableIntStateOf(0) }
    var isBrightnessHud by remember { mutableStateOf(true) }
    var hudNonce by remember { mutableIntStateOf(0) }

    var currentBrightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
        )
    }

    LaunchedEffect(hudNonce) {
        if (hudNonce > 0) {
            delay(1300)
            activeHudLabel = null
        }
    }

    val brightnessTitle = stringResource(R.string.hud_brightness)
    val volumeTitle = stringResource(R.string.hud_volume)

    Box(modifier = modifier.fillMaxSize()) {
        // Left edge swipe zone: Brightness
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight(0.75f)
                .width(68.dp)
                .pointerInput(enabled) {
                    var lastHapticBucket = -1
                    detectVerticalDragGestures(
                        onDragStart = {
                            val win = activity?.window
                            val existing = win?.attributes?.screenBrightness ?: -1f
                            if (existing >= 0f) currentBrightness = existing
                            lastHapticBucket = (currentBrightness * 10f).roundToInt()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val delta = -dragAmount / (size.height.coerceAtLeast(1).toFloat() * 0.85f)
                            currentBrightness = (currentBrightness + delta).coerceIn(0.02f, 1.0f)
                            activity?.window?.let { win ->
                                val lp: WindowManager.LayoutParams = win.attributes
                                lp.screenBrightness = currentBrightness
                                win.attributes = lp
                            }
                            val pct = (currentBrightness * 100f).roundToInt()
                            val bucket = pct / 10
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            isBrightnessHud = true
                            activeHudLabel = brightnessTitle
                            activeHudPercent = pct
                            hudNonce++
                        }
                    )
                }
        )

        // Right edge swipe zone: Media Volume
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.75f)
                .width(68.dp)
                .pointerInput(enabled) {
                    var accumVol = 0f
                    var lastStep = -1
                    detectVerticalDragGestures(
                        onDragStart = {
                            val mgr = audioManager ?: return@detectVerticalDragGestures
                            val maxVol = mgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = mgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                            accumVol = curVol.toFloat() / maxVol.toFloat()
                            lastStep = curVol
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val mgr = audioManager ?: return@detectVerticalDragGestures
                            val maxVol = mgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val delta = -dragAmount / (size.height.coerceAtLeast(1).toFloat() * 0.85f)
                            accumVol = (accumVol + delta).coerceIn(0f, 1f)
                            val targetStep = (accumVol * maxVol).roundToInt().coerceIn(0, maxVol)
                            if (targetStep != lastStep) {
                                lastStep = targetStep
                                mgr.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            isBrightnessHud = false
                            activeHudLabel = volumeTitle
                            activeHudPercent = (accumVol * 100f).roundToInt()
                            hudNonce++
                        }
                    )
                }
        )

        AnimatedVisibility(
            visible = activeHudLabel != null,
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
                        imageVector = if (isBrightnessHud) {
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
                        text = "${activeHudLabel.orEmpty()} $activeHudPercent%",
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                        color = Color.White
                    )
                }
            }
        }
    }
}
