package com.af.youtube.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.ui.theme.AccentCrimson
import com.af.youtube.ui.theme.LightBorder
import com.af.youtube.ui.theme.ShieldEmerald
import com.af.youtube.ui.theme.ShieldEmeraldDeep
import com.af.youtube.ui.theme.SponsorAmber
import com.af.youtube.ui.theme.TrackerIndigo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShieldDetailsSheet(
    sheetState: SheetState,
    isShieldEnabled: Boolean,
    isDarkAppearance: Boolean = true,
    onToggleShield: (Boolean) -> Unit,
    adsBlockedCount: Long,
    trackersBlockedCount: Long,
    requestsEvaluatedCount: Long,
    sponsorsSkippedCount: Long = 0L,
    recentBlockedRequests: List<BlockedRequest>,
    filterLists: List<FilterListStatus>,
    isUpdatingFilters: Boolean,
    onUpdateFiltersClick: () -> Unit,
    onRefreshPageClick: () -> Unit,
    onShareClick: () -> Unit = {},
    onOpenSettingsClick: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetBg = if (isDarkAppearance) Color(0xFF0C0E15) else MaterialTheme.colorScheme.background
    val cardBg = if (isDarkAppearance) Color(0xFF141824) else MaterialTheme.colorScheme.surface
    val cardBorder = if (isDarkAppearance) Color.White.copy(alpha = 0.08f) else LightBorder
    val primaryInk = MaterialTheme.colorScheme.onSurface
    val secondaryInk = MaterialTheme.colorScheme.onSurfaceVariant
    val emeraldAccent = if (isDarkAppearance) ShieldEmerald else ShieldEmeraldDeep
    val sponsorAccent = if (isDarkAppearance) SponsorAmber else Color(0xFFC67C00)
    val trackerAccent = if (isDarkAppearance) TrackerIndigo else Color(0xFF5D3FD3)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = sheetBg,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isDarkAppearance) Color(0xFF2E3548) else LightBorder)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding()
        ) {
            // Hero Protection Banner
            val bannerBorder = if (isShieldEnabled) {
                emeraldAccent.copy(alpha = 0.36f)
            } else {
                cardBorder
            }
            val bannerGradient = if (isDarkAppearance) {
                if (isShieldEnabled) {
                    Brush.linearGradient(colors = listOf(Color(0xFF11231C), Color(0xFF121622)))
                } else {
                    Brush.linearGradient(colors = listOf(Color(0xFF1A1D29), Color(0xFF131620)))
                }
            } else {
                if (isShieldEnabled) {
                    Brush.linearGradient(colors = listOf(Color(0xFFEDF9F2), Color(0xFFFFFFFF)))
                } else {
                    Brush.linearGradient(colors = listOf(Color(0xFFF6F7FA), Color(0xFFFFFFFF)))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(bannerGradient)
                    .border(1.dp, bannerBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isShieldEnabled) emeraldAccent.copy(alpha = 0.16f)
                                else if (isDarkAppearance) Color(0xFF252A38) else Color(0xFFE9EDF5)
                            )
                            .border(
                                1.dp,
                                if (isShieldEnabled) emeraldAccent.copy(alpha = 0.4f) else cardBorder,
                                RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (isShieldEnabled) emeraldAccent else secondaryInk,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isShieldEnabled) "Shields Active" else "Shields Paused",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryInk
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isShieldEnabled) emeraldAccent else AccentCrimson)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isShieldEnabled) "On-device ad & tracker blocking active" else "Tap switch to resume protection",
                            fontSize = 11.5.sp,
                            color = secondaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Switch(
                    checked = isShieldEnabled,
                    onCheckedChange = onToggleShield,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = emeraldAccent,
                        uncheckedTrackColor = if (isDarkAppearance) Color(0xFF2A3040) else Color(0xFFD9DFEB),
                        uncheckedThumbColor = if (isDarkAppearance) Color(0xFFAEB6C8) else Color.White
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2x2 Bento Stat Cards Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard(
                    title = "Ads Blocked",
                    value = adsBlockedCount.toString(),
                    accentColor = AccentCrimson,
                    icon = Icons.Default.VisibilityOff,
                    cardBg = cardBg,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Trackers Stopped",
                    value = trackersBlockedCount.toString(),
                    accentColor = trackerAccent,
                    icon = Icons.Default.Radar,
                    cardBg = cardBg,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard(
                    title = "Sponsors Skipped",
                    value = sponsorsSkippedCount.toString(),
                    accentColor = sponsorAccent,
                    icon = Icons.Default.Bolt,
                    cardBg = cardBg,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Requests Inspected",
                    value = requestsEvaluatedCount.toString(),
                    accentColor = emeraldAccent,
                    icon = Icons.Default.VerifiedUser,
                    cardBg = cardBg,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tactile Quick Action Buttons (48dp accessible height)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetActionButton(
                    icon = Icons.Default.Refresh,
                    label = "Refresh",
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    inkColor = primaryInk,
                    onClick = onRefreshPageClick,
                    modifier = Modifier.weight(1f)
                )
                SheetActionButton(
                    icon = Icons.Default.Share,
                    label = "Share",
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    inkColor = primaryInk,
                    onClick = onShareClick,
                    modifier = Modifier.weight(1f)
                )
                SheetActionButton(
                    icon = Icons.Default.Settings,
                    label = "Settings",
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    inkColor = primaryInk,
                    onClick = onOpenSettingsClick,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Filter Lists Engine Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "FILTER ENGINE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = secondaryInk
                    )
                    if (isUpdatingFilters) {
                        Box(
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = emeraldAccent
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(onClick = onUpdateFiltersClick)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = emeraldAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, emeraldAccent.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "Update Rules",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = emeraldAccent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                filterLists.forEach { fl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (fl.ruleCount > 0) emeraldAccent else sponsorAccent)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = fl.name,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryInk
                            )
                        }
                        Text(
                            text = "${fl.ruleCount} rules",
                            style = TextStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = secondaryInk,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Live Intercept Log (with explicit calm empty state)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "LIVE INTERCEPT LOG",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = secondaryInk
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (recentBlockedRequests.isEmpty()) {
                    Text(
                        text = if (isShieldEnabled) {
                            "Quiet so far — blocked ad and telemetry requests will appear here live."
                        } else {
                            "Shields are paused. Resume protection above to intercept requests."
                        },
                        fontSize = 12.sp,
                        color = secondaryInk
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                    ) {
                        items(recentBlockedRequests) { req ->
                            BlockedRequestItem(req, primaryInk = primaryInk, secondaryInk = secondaryInk)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Made by Viswanathan Ashok",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = secondaryInk,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SheetActionButton(
    icon: ImageVector,
    label: String,
    cardBg: Color,
    cardBorder: Color,
    inkColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "action_scale"
    )
    val shape = RoundedCornerShape(12.dp)

    Surface(
        shape = shape,
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.shape = shape
                this.clip = true
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = inkColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    accentColor: Color,
    icon: ImageVector,
    cardBg: Color,
    secondaryInk: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = TextStyle(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    fontFeatureSettings = "tnum"
                )
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = secondaryInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BlockedRequestItem(
    item: BlockedRequest,
    primaryInk: Color,
    secondaryInk: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(AccentCrimson)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.domain,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.matchedRule,
                fontSize = 10.sp,
                color = secondaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
