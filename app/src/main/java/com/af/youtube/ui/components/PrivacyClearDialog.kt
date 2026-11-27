package com.af.youtube.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.af.youtube.ui.theme.AccentCrimson

@Composable
fun PrivacyClearDialog(
    onConfirm: (clearCookies: Boolean, clearStorage: Boolean, clearCache: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var clearCookies by remember { mutableStateOf(false) }
    var clearStorage by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Clear Browsing Data",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = "Select WebView data to erase locally from this device:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                PrivacyOptionTile(
                    title = "Cached Images & Files",
                    subtitle = "Frees space and reloads fresh scripts next visit",
                    checked = clearCache,
                    onToggle = { clearCache = !clearCache }
                )

                Spacer(modifier = Modifier.height(8.dp))

                PrivacyOptionTile(
                    title = "Site Storage & WebSQL",
                    subtitle = "Clears offline client data and player state",
                    checked = clearStorage,
                    onToggle = { clearStorage = !clearStorage }
                )

                Spacer(modifier = Modifier.height(8.dp))

                PrivacyOptionTile(
                    title = "Cookies & Account Session",
                    subtitle = "Warning: signs you out of your YouTube account",
                    isWarning = true,
                    checked = clearCookies,
                    onToggle = { clearCookies = !clearCookies }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(clearCookies, clearStorage, clearCache) },
                enabled = clearCache || clearStorage || clearCookies,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentCrimson,
                    contentColor = Color.White
                )
            ) {
                Text(text = "Clear Data", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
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
    onToggle: () -> Unit
) {
    val tileShape = RoundedCornerShape(12.dp)
    val borderColor = if (checked) {
        AccentCrimson.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }
    val bgColor = if (checked) {
        AccentCrimson.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }

    Surface(
        shape = tileShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(tileShape)
            .clickable(onClick = onToggle)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AccentCrimson,
                    checkmarkColor = Color.White
                )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = if (isWarning) AccentCrimson.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
