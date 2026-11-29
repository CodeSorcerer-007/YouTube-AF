package com.af.youtube.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.af.youtube.R
import com.af.youtube.download.AudioQualityPreset
import com.af.youtube.download.DownloadFormatSelector
import com.af.youtube.download.DownloadJobStatus
import com.af.youtube.download.DownloadMediaType
import com.af.youtube.download.DownloadTaskState
import com.af.youtube.download.StreamProbeUiState
import com.af.youtube.download.VideoQualityOption
import com.af.youtube.download.VideoQualityPreset
import com.af.youtube.ui.theme.LocalAFSemanticColors
import com.af.youtube.ui.theme.TabularNumericStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(
    canPickMediaFromCurrentPage: Boolean,
    targetTitle: String,
    targetAuthor: String,
    probeState: StreamProbeUiState,
    tasks: List<DownloadTaskState>,
    engineVersion: String?,
    isUpdatingEngine: Boolean,
    engineUpdateMessage: String?,
    onRetryProbe: () -> Unit,
    onSelectVideoQuality: (height: Int, qualityLabel: String) -> Unit,
    onSelectAudioPreset: (AudioQualityPreset) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (DownloadTaskState) -> Unit,
    onOpenTask: (DownloadTaskState) -> Unit,
    onDeleteTask: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onUpdateEngine: () -> Unit,
    onDismiss: () -> Unit
) {
    val semanticColors = LocalAFSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeSection by remember(canPickMediaFromCurrentPage) {
        mutableIntStateOf(if (canPickMediaFromCurrentPage) 0 else 1)
    }
    var selectedMediaType by remember { mutableStateOf(DownloadMediaType.VIDEO_MP4) }

    val activeCount = tasks.count { it.status.isActive }
    val readyResult = (probeState as? StreamProbeUiState.Ready)?.result
    val displayTitle = readyResult?.title ?: targetTitle.ifBlank { stringResource(R.string.download_default_title) }
    val displayAuthor = readyResult?.author?.takeIf { it.isNotBlank() } ?: targetAuthor
    val durationLabel = readyResult?.let { DownloadFormatSelector.formatDuration(it.durationSeconds) }.orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(semanticColors.crimson.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = semanticColors.crimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.download_sheet_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.download_sheet_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (canPickMediaFromCurrentPage) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(0.8.dp, semanticColors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (displayAuthor.isNotBlank() || durationLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            val meta = buildString {
                                if (displayAuthor.isNotBlank()) append(displayAuthor)
                                if (displayAuthor.isNotBlank() && durationLabel.isNotBlank()) append(" · ")
                                if (durationLabel.isNotBlank()) append(durationLabel)
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                SegmentedTabRow(
                    leftLabel = stringResource(R.string.download_tab_formats),
                    rightLabel = if (activeCount > 0) {
                        stringResource(R.string.download_tab_library_active, activeCount)
                    } else {
                        stringResource(R.string.download_tab_library_count, tasks.size)
                    },
                    selectedIndex = activeSection,
                    onSelectIndex = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activeSection = idx
                    }
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (activeSection == 0 && canPickMediaFromCurrentPage) {
                SegmentedTabRow(
                    leftLabel = stringResource(R.string.download_mode_video),
                    rightLabel = stringResource(R.string.download_mode_mp3),
                    selectedIndex = if (selectedMediaType == DownloadMediaType.VIDEO_MP4) 0 else 1,
                    onSelectIndex = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedMediaType = if (idx == 0) DownloadMediaType.VIDEO_MP4 else DownloadMediaType.AUDIO_MP3
                    },
                    accentColor = semanticColors.crimson
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 340.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 18.dp)
                ) {
                    if (selectedMediaType == DownloadMediaType.VIDEO_MP4) {
                        item(key = "video_best_auto") {
                            FormatChoiceCard(
                                title = stringResource(R.string.download_best_auto_title),
                                subtitle = stringResource(R.string.download_best_auto_subtitle),
                                trailingLabel = "MP4",
                                highlight = true,
                                icon = Icons.Default.HighQuality,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSelectVideoQuality(-1, "Best MP4")
                                    activeSection = 1
                                }
                            )
                        }

                        when (probeState) {
                            is StreamProbeUiState.Ready -> {
                                items(
                                    items = probeState.result.videoOptions,
                                    key = { "q_${it.height}" }
                                ) { option: VideoQualityOption ->
                                    FormatChoiceCard(
                                        title = option.label,
                                        subtitle = option.detailLine,
                                        trailingLabel = "${option.displayResolution}p",
                                        highlight = option.displayResolution >= 1080,
                                        icon = Icons.Default.VideoFile,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSelectVideoQuality(option.height, "${option.displayResolution}p")
                                            activeSection = 1
                                        }
                                    )
                                }
                            }
                            is StreamProbeUiState.Loading, StreamProbeUiState.Idle -> {
                                item(key = "probe_loading") {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(0.8.dp, semanticColors.hairline),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(14.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = semanticColors.crimson
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = stringResource(R.string.download_probing_qualities),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                items(
                                    items = VideoQualityPreset.entries,
                                    key = { "preset_${it.height}" }
                                ) { preset ->
                                    FormatChoiceCard(
                                        title = preset.title,
                                        subtitle = preset.subtitle,
                                        trailingLabel = "${preset.height}p",
                                        highlight = preset.isHd,
                                        icon = Icons.Default.VideoFile,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSelectVideoQuality(preset.height, "${preset.height}p")
                                            activeSection = 1
                                        }
                                    )
                                }
                            }
                            is StreamProbeUiState.Error -> {
                                item(key = "probe_error") {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(0.8.dp, semanticColors.crimson.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.download_probe_failed),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = probeState.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            OutlinedButton(
                                                onClick = onRetryProbe,
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Text(stringResource(R.string.action_retry))
                                            }
                                        }
                                    }
                                }
                                items(
                                    items = VideoQualityPreset.entries,
                                    key = { "preset_err_${it.height}" }
                                ) { preset ->
                                    FormatChoiceCard(
                                        title = preset.title,
                                        subtitle = preset.subtitle,
                                        trailingLabel = "${preset.height}p",
                                        highlight = preset.isHd,
                                        icon = Icons.Default.VideoFile,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSelectVideoQuality(preset.height, "${preset.height}p")
                                            activeSection = 1
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = AudioQualityPreset.entries,
                            key = { "mp3_${it.kbps}" }
                        ) { preset ->
                            FormatChoiceCard(
                                title = preset.title,
                                subtitle = preset.subtitle,
                                trailingLabel = "MP3",
                                highlight = preset == AudioQualityPreset.STUDIO_320,
                                icon = Icons.Default.MusicNote,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSelectAudioPreset(preset)
                                    activeSection = 1
                                }
                            )
                        }
                    }
                }
            } else {
                // Saved library & active downloads first, with extractor engine card neatly anchored at bottom
                if (tasks.any { it.status.isTerminal }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = onClearCompleted)
                                .padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.download_clear_done),
                                style = MaterialTheme.typography.labelLarge,
                                color = semanticColors.crimson
                            )
                        }
                    }
                }

                if (tasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 270.dp)
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.download_empty_library),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 270.dp, max = 310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(items = tasks, key = { it.id }) { task ->
                            DownloadTaskCard(
                                task = task,
                                onCancel = { onCancelTask(task.id) },
                                onRetry = { onRetryTask(task) },
                                onOpen = { onOpenTask(task) },
                                onDelete = { onDeleteTask(task.id) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(0.8.dp, semanticColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = engineVersion?.let {
                                    stringResource(R.string.download_engine_version, it)
                                } ?: stringResource(R.string.download_engine_ready),
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!engineUpdateMessage.isNullOrBlank()) {
                                Text(
                                    text = engineUpdateMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semanticColors.shieldGreen,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.download_engine_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (isUpdatingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = semanticColors.shieldGreen
                            )
                        } else {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateEngine()
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, semanticColors.hairline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_update),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentedTabRow(
    leftLabel: String,
    rightLabel: String,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val semanticColors = LocalAFSemanticColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, semanticColors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(leftLabel, rightLabel).forEachIndexed { idx, label ->
                val selected = selectedIndex == idx
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) accentColor.copy(alpha = 0.16f) else Color.Transparent,
                    border = if (selected) BorderStroke(0.8.dp, accentColor.copy(alpha = 0.55f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(role = Role.Tab) { onSelectIndex(idx) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatChoiceCard(
    title: String,
    subtitle: String,
    trailingLabel: String,
    highlight: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val semanticColors = LocalAFSemanticColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            0.8.dp,
            if (highlight) semanticColors.crimson.copy(alpha = 0.45f) else semanticColors.hairline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlight) semanticColors.crimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (highlight) semanticColors.crimson else MaterialTheme.colorScheme.surface,
                border = if (highlight) null else BorderStroke(0.8.dp, semanticColors.hairline)
            ) {
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                    fontWeight = FontWeight.Bold,
                    color = if (highlight) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val semanticColors = LocalAFSemanticColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, semanticColors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    val statusIcon = when (task.status) {
                        DownloadJobStatus.COMPLETED -> Icons.Default.CheckCircle
                        DownloadJobStatus.FAILED, DownloadJobStatus.CANCELLED -> Icons.Default.ErrorOutline
                        else -> if (task.mediaType == DownloadMediaType.AUDIO_MP3) Icons.Default.AudioFile else Icons.Default.VideoFile
                    }
                    val iconTint = when (task.status) {
                        DownloadJobStatus.COMPLETED -> semanticColors.shieldGreen
                        DownloadJobStatus.FAILED -> semanticColors.crimson
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = task.fileName ?: task.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val infoText = buildString {
                            append(task.qualityLabel)
                            if (task.fileSizeBytes > 0L) {
                                append(" · ").append(DownloadFormatSelector.formatByteSize(task.fileSizeBytes))
                            }
                            if (task.statusDetail.isNotBlank()) {
                                append(" · ").append(task.statusDetail)
                            }
                        }
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when (task.status) {
                    DownloadJobStatus.QUEUED,
                    DownloadJobStatus.FETCHING,
                    DownloadJobStatus.DOWNLOADING,
                    DownloadJobStatus.PROCESSING -> {
                        val cancelCd = stringResource(R.string.cd_cancel_download)
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = cancelCd }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DownloadJobStatus.COMPLETED -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = onOpen,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = semanticColors.shieldGreen,
                                    contentColor = if (semanticColors.isDark) Color.Black else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_open),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            val delCd = stringResource(R.string.cd_remove_download)
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = delCd }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    DownloadJobStatus.FAILED, DownloadJobStatus.CANCELLED -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val retryCd = stringResource(R.string.action_retry)
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = retryCd }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = semanticColors.crimson,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            val delCd = stringResource(R.string.cd_remove_download)
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = delCd }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (task.status.isActive) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(thickness = 0.5.dp, color = semanticColors.hairline.copy(alpha = 0.45f))
                Spacer(modifier = Modifier.height(6.dp))
                if (task.progressPercent > 0 && task.status != DownloadJobStatus.PROCESSING) {
                    LinearProgressIndicator(
                        progress = { task.progressPercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = semanticColors.crimson,
                        trackColor = semanticColors.hairline
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = semanticColors.crimson,
                        trackColor = semanticColors.hairline
                    )
                }
            }
        }
    }
}
