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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.af.youtube.R
import com.af.youtube.ui.theme.LocalAFSemanticColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

fun computeMiniplayerAlpha(offsetX: Float, offsetY: Float, dismissXPx: Float, dismissYPx: Float): Float {
    return (1f -
        (abs(offsetX) / (dismissXPx * 1.4f)).coerceIn(0f, 0.55f) -
        (offsetY.coerceAtLeast(0f) / (dismissYPx * 1.5f)).coerceIn(0f, 0.55f)
        ).coerceIn(0.35f, 1f)
}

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
    var dragHorizontal: Boolean? = null
    detectDragGestures(
        onDragStart = { dragHorizontal = null },
        onDrag = { change, dragAmount ->
            change.consume()
            if (dragHorizontal == null && (abs(dragAmount.x) > 4f || abs(dragAmount.y) > 4f)) {
                dragHorizontal = abs(dragAmount.x) > abs(dragAmount.y)
            }
            scope.launch {
                if (dragHorizontal == true) {
                    offsetX.snapTo(offsetX.value + dragAmount.x)
                } else {
                    offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(-expandThresholdPx * 1.6f, dismissYPx * 1.5f))
                }
            }
        },
        onDragEnd = {
            dragHorizontal = null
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
                        launch { offsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) }
                        launch { offsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) }
                    }
                }
            }
        },
        onDragCancel = {
            dragHorizontal = null
            scope.launch {
                launch { offsetX.animateTo(0f) }
                launch { offsetY.animateTo(0f) }
            }
        }
    )
}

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
    bottomDockPadding: Dp,
    onCutoutPositioned: (IntOffset) -> Unit,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val semanticColors = LocalAFSemanticColors.current
    val haptic = LocalHapticFeedback.current

    val cardBg = MaterialTheme.colorScheme.surfaceVariant
    val cardBorder = semanticColors.hairline
    val progressFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val expandThresholdPx = with(density) { 44.dp.toPx() }
    val dismissYPx = with(density) { 54.dp.toPx() }
    val dismissXPx = with(density) { 96.dp.toPx() }
    val fadeAlpha = computeMiniplayerAlpha(offsetX.value, offsetY.value, dismissXPx, dismissYPx)

    val expandCd = stringResource(
        R.string.miniplayer_expand_title_cd,
        title.ifBlank { stringResource(R.string.miniplayer_now_playing) }
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(0.8.dp, cardBorder),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp)
            .padding(bottom = bottomDockPadding)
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

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = expandCd
                        }
                        .clickable(
                            onClickLabel = stringResource(R.string.miniplayer_expand_cd),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExpand()
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = title.ifBlank { stringResource(R.string.miniplayer_now_playing) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = author.ifBlank { stringResource(R.string.miniplayer_expand_hint) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePlayPause()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.miniplayer_pause_cd else R.string.miniplayer_play_cd
                        ),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDismiss()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.miniplayer_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))
            }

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
                        .background(semanticColors.crimson)
                )
            }
        }
    }
}

@Composable
fun InAppMiniplayerThumbnailOverlay(
    dragKey: Any?,
    offsetX: Animatable<Float, AnimationVector1D>,
    offsetY: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    title: String,
    bottomCutoutPadding: Dp,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val expandThresholdPx = with(density) { 44.dp.toPx() }
    val dismissYPx = with(density) { 54.dp.toPx() }
    val dismissXPx = with(density) { 96.dp.toPx() }
    val fadeAlpha = computeMiniplayerAlpha(offsetX.value, offsetY.value, dismissXPx, dismissYPx)
    val expandCd = stringResource(R.string.miniplayer_expand_title_cd, title)

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 10.dp, bottom = bottomCutoutPadding)
            .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
            .size(width = 128.dp, height = 72.dp)
            .clip(RoundedCornerShape(topStart = 13.dp))
            .graphicsLayer { alpha = fadeAlpha }
            .clearAndSetSemantics {}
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
                onClickLabel = stringResource(R.string.miniplayer_expand_cd),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpand()
                }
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
