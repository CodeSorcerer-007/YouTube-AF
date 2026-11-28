package com.af.youtube.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.af.youtube.R
import com.af.youtube.ui.theme.LocalAFSemanticColors

@Composable
fun PrivacyClearDialog(
    onConfirm: (clearCookies: Boolean, clearStorage: Boolean, clearCache: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var clearCookies by remember { mutableStateOf(false) }
    var clearStorage by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }
    val semanticColors = LocalAFSemanticColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = stringResource(R.string.privacy_clear_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.privacy_clear_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                PrivacyOptionTile(
                    title = stringResource(R.string.privacy_clear_cache_title),
                    subtitle = stringResource(R.string.privacy_clear_cache_subtitle),
                    checked = clearCache,
                    onCheckedChange = { clearCache = it }
                )

                Spacer(modifier = Modifier.height(8.dp))

                PrivacyOptionTile(
                    title = stringResource(R.string.privacy_clear_storage_title),
                    subtitle = stringResource(R.string.privacy_clear_storage_subtitle),
                    checked = clearStorage,
                    onCheckedChange = { clearStorage = it }
                )

                Spacer(modifier = Modifier.height(8.dp))

                PrivacyOptionTile(
                    title = stringResource(R.string.privacy_clear_cookies_title),
                    subtitle = stringResource(R.string.privacy_clear_cookies_subtitle),
                    isWarning = true,
                    checked = clearCookies,
                    onCheckedChange = { clearCookies = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(clearCookies, clearStorage, clearCache) },
                enabled = clearCache || clearStorage || clearCookies,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = semanticColors.crimson,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = stringResource(R.string.privacy_clear_confirm),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    )
}

@Composable
private fun PrivacyOptionTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    isWarning: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val semanticColors = LocalAFSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val tileShape = RoundedCornerShape(12.dp)
    val borderColor = if (checked) {
        semanticColors.crimson.copy(alpha = 0.45f)
    } else {
        semanticColors.hairline
    }
    val bgColor = if (checked) {
        semanticColors.crimson.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(
        shape = tileShape,
        color = bgColor,
        border = BorderStroke(0.8.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(tileShape)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = { next ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = semanticColors.crimson,
                    checkmarkColor = Color.White
                )
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isWarning) semanticColors.crimson else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
