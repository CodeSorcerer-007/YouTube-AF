package com.af.youtube.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.af.youtube.ui.theme.AccentCrimson
import com.af.youtube.ui.theme.DarkBorder
import com.af.youtube.ui.theme.LightBorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Computes coordinated drag-fade opacity for the docked miniplayer card and its live video slot.
 */
fun computeMiniplayerAlpha(offsetX: Float, offsetY: Float, dismissXPx: Float, dismissYPx: Float): Float {
    return (1f -
        (abs(offsetX) / (dismissXPx * 1.4f)).coerceIn(0f, 0.55f) -
        (offsetY.coerceAtLeast(0f) / (dismissYPx * 1.5f)).coerceIn(0f, 0.55f)
        ).coerceIn(0.35f, 1f)
}

/**
 * Shared vertical/horizontal swipe gesture modifier allowing swipe-up expand and swipe-away dismiss
 * across both the live video thumbnail overlay and the miniplayer card body.
 */
fun Modifier.miniplayerDragGesture(
    key: Any?,
    offsetX: Animatable<Float, AnimationVector1D>,
    offsetY: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    expandThresholdPx: Float,
    dismissXPx: Float,
    dismissYPx: Float,
    onExpand: () -> Unit,
    onDismiss: () -> Unit
): Modifier = pointerInput(key) {
    detectDragGestures(
        onDrag = { change, dragAmount ->
            change.consume()
            scope.launch {
                if (abs(dragAmount.x) > abs(dragAmount.y) || abs(offsetX.value) > 12f) {
                    offsetX.snapTo(offsetX.value + dragAmount.x)
                } else {
                    offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(-expandThresholdPx * 1.6f, dismissYPx * 1.5f))
                }
            }
        },
        onDragEnd = {
            scope.launch {
                when {
                    offsetY.value <= -expandThresholdPx -> {
                        offsetX.snapTo(0f)
                        offsetY.snapTo(0f)
                        onExpand()
                    }
                    offsetY.value >= dismissYPx || abs(offsetX.value) >= dismissXPx -> {
                        offsetX.snapTo(0f)
                        offsetY.snapTo(0f)
                        onDismiss()
                    }
                    else -> {
                        launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                        launch { offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                    }
                }
            }
        },
        onDragCancel = {
            scope.launch {
                launch { offsetX.animateTo(0f) }
                launch { offsetY.animateTo(0f) }
            }
        }
    )
}

/**
 * YouTube-style in-app docked miniplayer shell paired with a zero-reparenting live WebView viewport.
 * Supports tap or upward swipe to expand, and horizontal/downward swipe or Close button to dismiss.
 */
@Composable
fun InAppMiniplayerBar(
    dragKey: Any?,
    offsetX: Animatable<Float, AnimationVector1D>,
    offsetY: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    title: String,
    author: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isDarkAppearance: Boolean,
    onCutoutPositioned: (IntOffset) -> Unit,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cardBg = if (isDarkAppearance) Color(0xFF141824) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkAppearance) DarkBorder else LightBorder
    val progressFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val expandThresholdPx = with(density) { 44.dp.toPx() }
    val dismissYPx = with(density) { 54.dp.toPx() }
    val dismissXPx = with(density) { 96.dp.toPx() }
    val fadeAlpha = computeMiniplayerAlpha(offsetX.value, offsetY.value, dismissXPx, dismissYPx)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp)
            .padding(bottom = 58.dp)
            .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
            .graphicsLayer { alpha = fadeAlpha }
            .miniplayerDragGesture(
                key = dragKey,
                offsetX = offsetX,
                offsetY = offsetY,
                scope = scope,
                expandThresholdPx = expandThresholdPx,
                dismissXPx = dismissXPx,
                dismissYPx = dismissYPx,
                onExpand = onExpand,
                onDismiss = onDismiss
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
            ) {
                // Dark video backing slot beneath the live zero-reparenting WebView overlay
                Box(
                    modifier = Modifier
                        .size(width = 128.dp, height = 72.dp)
                        .clip(RoundedCornerShape(topStart = 13.dp))
                        .background(Color.Black)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            val base = IntOffset(
                                (pos.x - offsetX.value).roundToInt(),
                                (pos.y - offsetY.value).roundToInt()
                            )
                            onCutoutPositioned(base)
                        }
                )

                // Video Title + Channel Metadata (tap anywhere to expand)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { contentDescription = "Expand miniplayer" }
                        .clickable(
                            onClickLabel = "Expand miniplayer",
                            onClick = onExpand
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = title.ifBlank { "Now Playing" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = author.ifBlank { "Swipe up or tap to expand" },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Accessible 48dp Play/Pause & Close IconButtons
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause miniplayer" else "Play miniplayer",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close miniplayer",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))
            }

            // Live Playback Progress Track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .height(2.5.dp)
                        .background(AccentCrimson)
                )
            }
        }
    }
}

/**
 * Interactive top overlay sitting directly above the live 16:9 WebView thumbnail cutout so taps
 * and swipe-up/swipe-away gestures work identically across the video area and card body.
 */
@Composable
fun InAppMiniplayerThumbnailOverlay(
    dragKey: Any?,
    offsetX: Animatable<Float, AnimationVector1D>,
    offsetY: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    title: String,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val expandThresholdPx = with(density) { 44.dp.toPx() }
    val dismissYPx = with(density) { 54.dp.toPx() }
    val dismissXPx = with(density) { 96.dp.toPx() }
    val fadeAlpha = computeMiniplayerAlpha(offsetX.value, offsetY.value, dismissXPx, dismissYPx)

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 10.dp, bottom = 60.5.dp)
            .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
            .size(width = 128.dp, height = 72.dp)
            .clip(RoundedCornerShape(topStart = 13.dp))
            .graphicsLayer { alpha = fadeAlpha }
            .semantics { contentDescription = "Expand miniplayer for $title" }
            .miniplayerDragGesture(
                key = dragKey,
                offsetX = offsetX,
                offsetY = offsetY,
                scope = scope,
                expandThresholdPx = expandThresholdPx,
                dismissXPx = dismissXPx,
                dismissYPx = dismissYPx,
                onExpand = onExpand,
                onDismiss = onDismiss
            )
            .clickable(
                onClickLabel = "Expand miniplayer",
                onClick = onExpand
            )
    ) {
        Box(
            modifier = Modifier
                .padding(4.dp)
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x99000000)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ExpandLess,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
