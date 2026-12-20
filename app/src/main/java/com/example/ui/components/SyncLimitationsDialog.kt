package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalDiagnosticColors

@Composable
fun SyncLimitationsDialog(
    onDismiss: () -> Unit,
    onContinueDeviceOnly: () -> Unit,
    onEnableCloudSync: () -> Unit,
) {
    val diag = LocalDiagnosticColors.current
    val limitations = listOf(
        "No automatic backup — scan history, logged issues, and settings are lost if you uninstall or reset this device.",
        "No cross-device view — you cannot monitor or compare home launchers and stability scores across your other phones or tablets.",
        "No automatic incident history transfer when moving to a new Android device.",
        "Settings and muted-alert rules must be configured manually on each device.",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = diag.watch,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = "Limitations Without System Sync",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "AppGuard still scans this device, detects home launcher issues, checks trusted sources, and runs AI troubleshooting locally. Without optional cloud system sync:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                limitations.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RemoveCircleOutline,
                            contentDescription = null,
                            tint = diag.watch,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = "You can turn system sync on anytime from Settings.",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onEnableCloudSync,
                modifier = Modifier.testTag("limitations_enable_sync_button"),
            ) {
                Text("Enable Sync")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinueDeviceOnly,
                modifier = Modifier.testTag("limitations_continue_local_button"),
            ) {
                Spacer(modifier = Modifier.width(2.dp))
                Text("Continue Device-Only")
            }
        },
    )
}
