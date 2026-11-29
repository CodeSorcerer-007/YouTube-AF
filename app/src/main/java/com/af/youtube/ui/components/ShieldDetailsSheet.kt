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
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.af.youtube.R
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.ui.theme.LocalAFSemanticColors
import com.af.youtube.ui.theme.TabularNumericStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShieldDetailsSheet(
    sheetState: SheetState,
    isShieldEnabled: Boolean,
    onToggleShield: (Boolean) -> Unit,
    adsBlockedCount: Long,
    trackersBlockedCount: Long,
    requestsEvaluatedCount: Long,
    sponsorsSkippedCount: Long,
    sponsorSecondsSaved: Long,
    recentBlockedRequests: List<BlockedRequest>,
    filterLists: List<FilterListStatus>,
    isUpdatingFilters: Boolean,
    onUpdateFiltersClick: () -> Unit,
    onRefreshPageClick: () -> Unit,
    onShareClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onDismissRequest: () -> Unit,
    filterUpdateMessage: String? = null
) {
    val semanticColors = LocalAFSemanticColors.current
    val haptic = LocalHapticFeedback.current

    val sheetBg = MaterialTheme.colorScheme.surface
    val cardBg = MaterialTheme.colorScheme.surfaceVariant
    val cardBorder = semanticColors.hairline
    val primaryInk = MaterialTheme.colorScheme.onSurface
    val secondaryInk = MaterialTheme.colorScheme.onSurfaceVariant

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
                    .background(cardBorder)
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
            val bannerBg = if (isShieldEnabled) {
                semanticColors.shieldGreenContainer
            } else {
                cardBg
            }
            val bannerBorder = if (isShieldEnabled) {
                semanticColors.shieldGreen.copy(alpha = 0.42f)
            } else {
                cardBorder
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(bannerBg)
                    .border(1.dp, bannerBorder, RoundedCornerShape(18.dp))
                    .toggleable(
                        value = isShieldEnabled,
                        role = Role.Switch,
                        onValueChange = { next ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleShield(next)
                        }
                    )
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isShieldEnabled) semanticColors.shieldGreen.copy(alpha = 0.16f)
                                else cardBorder.copy(alpha = 0.35f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (isShieldEnabled) semanticColors.shieldGreen else secondaryInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(
                                if (isShieldEnabled) R.string.shields_active_title else R.string.shields_paused_title
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = primaryInk,
                            modifier = Modifier.semantics { heading() }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                if (isShieldEnabled) R.string.shields_active_subtitle else R.string.shields_paused_subtitle
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Switch(
                    checked = isShieldEnabled,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = semanticColors.shieldGreen,
                        uncheckedTrackColor = cardBorder,
                        uncheckedThumbColor = Color.White
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard(
                    title = stringResource(R.string.stat_ads_blocked),
                    value = adsBlockedCount.toString(),
                    accentColor = semanticColors.crimson,
                    icon = Icons.Default.VisibilityOff,
                    cardBg = cardBg,
                    hairline = cardBorder,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = stringResource(R.string.stat_trackers_stopped),
                    value = trackersBlockedCount.toString(),
                    accentColor = semanticColors.trackerInfo,
                    icon = Icons.Default.Radar,
                    cardBg = cardBg,
                    hairline = cardBorder,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val sponsorLabel = if (sponsorSecondsSaved > 0L) {
                    stringResource(R.string.stat_time_saved, formatSavedTime(sponsorSecondsSaved))
                } else {
                    stringResource(R.string.stat_sponsors_skipped)
                }
                StatCard(
                    title = sponsorLabel,
                    value = sponsorsSkippedCount.toString(),
                    accentColor = semanticColors.sponsorAmber,
                    icon = Icons.Default.Bolt,
                    cardBg = cardBg,
                    hairline = cardBorder,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = stringResource(R.string.stat_requests_checked),
                    value = requestsEvaluatedCount.toString(),
                    accentColor = semanticColors.shieldGreen,
                    icon = Icons.Default.VerifiedUser,
                    cardBg = cardBg,
                    hairline = cardBorder,
                    secondaryInk = secondaryInk,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetActionButton(
                    icon = Icons.Default.Refresh,
                    label = stringResource(R.string.action_refresh),
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    inkColor = primaryInk,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefreshPageClick()
                    },
                    modifier = Modifier.weight(1f)
                )
                SheetActionButton(
                    icon = Icons.Default.Share,
                    label = stringResource(R.string.action_share),
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    inkColor = primaryInk,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onShareClick()
                    },
                    modifier = Modifier.weight(1f)
                )
                SheetActionButton(
                    icon = Icons.Default.Settings,
                    label = stringResource(R.string.action_settings),
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    inkColor = primaryInk,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettingsClick()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(0.8.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.section_filter_lists),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryInk,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (isUpdatingFilters) {
                        Box(
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 40.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = semanticColors.shieldGreen
                            )
                        }
                    } else {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateFiltersClick()
                            },
                            shape = RoundedCornerShape(50),
                            color = semanticColors.shieldGreen.copy(alpha = 0.14f),
                            border = BorderStroke(0.8.dp, semanticColors.shieldGreen.copy(alpha = 0.38f)),
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(
                                    text = stringResource(R.string.action_update_rules),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semanticColors.shieldGreen
                                )
                            }
                        }
                    }
                }

                if (!filterUpdateMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = filterUpdateMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = semanticColors.shieldGreen
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                filterLists.forEach { fl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (fl.ruleCount > 0) semanticColors.shieldGreen else semanticColors.sponsorAmber)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = fl.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = primaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = pluralStringResource(R.plurals.filter_rules_count, fl.ruleCount, fl.ruleCount),
                            style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                            color = secondaryInk
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(0.8.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.section_recent_blocks),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryInk,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (recentBlockedRequests.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (isShieldEnabled) R.string.log_empty_active else R.string.log_empty_paused
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryInk
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                    ) {
                        items(recentBlockedRequests, key = { it.id }) { req ->
                            BlockedRequestItem(req, primaryInk = primaryInk, secondaryInk = secondaryInk)
                        }
                    }
                }
            }
        }
    }
}

private fun formatSavedTime(seconds: Long): String {
    return if (seconds >= 60L) {
        val m = seconds / 60L
        val s = seconds % 60L
        if (s > 0L) "${m}m ${s}s" else "${m}m"
    } else {
        "${seconds}s"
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
        onClick = onClick,
        interactionSource = interactionSource,
        shape = shape,
        color = cardBg,
        border = BorderStroke(0.8.dp, cardBorder),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
                style = MaterialTheme.typography.labelLarge,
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
    hairline: Color,
    secondaryInk: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(0.8.dp, hairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.merge(TabularNumericStyle),
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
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
            style = MaterialTheme.typography.labelMedium,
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
    val semanticColors = LocalAFSemanticColors.current
    val (dotColor, tagLabel) = when (item.category) {
        BlockCategory.ADVERTISEMENT -> semanticColors.crimson to stringResource(R.string.category_ad)
        BlockCategory.TRACKER_TELEMETRY -> semanticColors.trackerInfo to stringResource(R.string.category_tracker)
        BlockCategory.MALICIOUS_SCRIPT -> semanticColors.sponsorAmber to stringResource(R.string.category_script)
        BlockCategory.COSMETIC_ELEMENT -> semanticColors.shieldGreen to stringResource(R.string.category_ad)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.domain,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (item.hitCount > 1) "$tagLabel · ×${item.hitCount}" else tagLabel,
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                    color = dotColor,
                    maxLines = 1
                )
            }
            Text(
                text = item.matchedRule,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
