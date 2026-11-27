package com.af.youtube.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.af.youtube.ui.theme.ShieldEmerald
import kotlinx.coroutines.delay

@Composable
fun SubtleShieldPill(
    blockedCount: Long,
    isShieldEnabled: Boolean,
    isPlayerFullscreen: Boolean,
    isDocked: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isPlayerFullscreen) return

    var prevCount by remember { mutableLongStateOf(blockedCount) }
    var isPulsing by remember { mutableStateOf(false) }
    var isDimmed by remember { mutableStateOf(false) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(blockedCount) {
        if (blockedCount > prevCount && prevCount != 0L) {
            isPulsing = true
            isDimmed = false
            delay(1200)
            isPulsing = false
        }
        prevCount = blockedCount
    }

    LaunchedEffect(isDimmed, isPulsing) {
        if (!isDimmed && !isPulsing) {
            delay(5000)
            isDimmed = true
        }
    }

    val targetScale = when {
        isPressed -> 0.94f
        isPulsing -> 1.06f
        else -> 1f
    }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pill_scale"
    )

    val alpha by animateFloatAsState(
        targetValue = if (isDimmed && !isPressed) 0.56f else 0.97f,
        animationSpec = tween(350),
        label = "pill_alpha"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isPulsing -> ShieldEmerald
            isShieldEnabled -> Color(0x5E00E676)
            else -> Color(0xFF3E4558)
        },
        animationSpec = tween(220),
        label = "pill_border"
    )

    val pillShape = RoundedCornerShape(24.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Shield Protection, $blockedCount blocked"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    isDimmed = false
                    onClick()
                }
            )
    ) {
        Surface(
            shape = pillShape,
            color = Color(0xEB0E1118),
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 0.dp,
            modifier = Modifier
                .graphicsLayer {
                    this.alpha = alpha
                    this.scaleX = scale
                    this.scaleY = scale
                    this.shape = pillShape
                    this.clip = true
                }
        ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = if (isDocked) 10.dp else 12.dp,
                vertical = if (isDocked) 5.dp else 6.dp
            )
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "Shield Protection",
                modifier = Modifier.size(if (isDocked) 13.dp else 15.dp),
                tint = if (isShieldEnabled) ShieldEmerald else Color(0xFF8A90A0)
            )

            Spacer(modifier = Modifier.width(if (isDocked) 5.dp else 6.dp))

            Text(
                text = "$blockedCount",
                style = TextStyle(
                    fontSize = if (isDocked) 11.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isShieldEnabled) ShieldEmerald else Color(0xFFB0B6C4),
                    fontFeatureSettings = "tnum"
                )
            )

            AnimatedVisibility(
                visible = isPulsing,
                enter = fadeIn(tween(150)) + expandHorizontally(tween(200)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(200))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "BLOCKED",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp,
                        color = Color.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ShieldEmerald)
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
            }
        }
    }
    }
}
