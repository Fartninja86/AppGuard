package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.cloud.SyncedDeviceReport
import com.example.data.notifications.AlertNotifier
import com.example.ui.components.CloudSyncSettingsCard
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.theme.ThemePreference
import com.example.ui.util.Formatters
import com.example.ui.viewmodel.AppGuardUiState
import com.example.ui.viewmodel.CloudListState

@Composable
fun SettingsScreen(
    uiState: AppGuardUiState,
    onThemeChange: (ThemePreference) -> Unit,
    onStalenessDaysChange: (Int) -> Unit,
    onIncludeSystemAppsChange: (Boolean) -> Unit,
    onAutoCheckLibraryUpdatesChange: (Boolean) -> Unit = {},
    onLocalAlertsChange: (Boolean) -> Unit,
    onSendSummaryNow: () -> Unit,
    onResetMutedApps: () -> Unit,
    onClearScanHistory: () -> Unit,
    onClearOwnCache: () -> Unit = {},
    onPermissionDeniedMessage: (String) -> Unit,
    userDisplayName: String? = null,
    userEmail: String? = null,
    isCloudSignedIn: Boolean = false,
    isCloudSigningIn: Boolean = false,
    syncedDevicesState: CloudListState<List<SyncedDeviceReport>> = CloudListState.Success(emptyList()),
    isCloudSyncing: Boolean = false,
    lastCloudSyncStatus: String? = null,
    onEnableCloudSync: () -> Unit = {},
    onShowSyncLimitations: () -> Unit = {},
    onSyncDeviceNow: () -> Unit = {},
    onRemoveSyncedDevice: (String) -> Unit = {},
    onSignOut: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    val deniedMsg = stringResource(R.string.notification_permission_denied)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onLocalAlertsChange(true)
        } else {
            onLocalAlertsChange(false)
            onPermissionDeniedMessage(deniedMsg)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Google Account & Multi-Device Cloud Sync
            item {
                CloudSyncSettingsCard(
                    isSignedIn = isCloudSignedIn,
                    isSigningIn = isCloudSigningIn,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    currentDeviceId = uiState.systemReport?.deviceId,
                    devicesState = syncedDevicesState,
                    isSyncing = isCloudSyncing,
                    lastSyncStatus = lastCloudSyncStatus,
                    onEnableCloudSync = onEnableCloudSync,
                    onShowLimitations = onShowSyncLimitations,
                    onSyncNow = onSyncDeviceNow,
                    onRemoveDevice = onRemoveSyncedDevice,
                    onSignOut = onSignOut,
                )
            }

            // Appearance
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_appearance),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val options = listOf(
                                ThemePreference.DARK to stringResource(R.string.theme_dark),
                                ThemePreference.LIGHT to stringResource(R.string.theme_light),
                                ThemePreference.SYSTEM to stringResource(R.string.theme_system),
                            )
                            options.forEach { (pref, label) ->
                                FilterChip(
                                    selected = uiState.settings.themePreference == pref,
                                    onClick = { onThemeChange(pref) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("theme_chip_${pref.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            // Detection Rules
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_detection),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.staleness_threshold_label),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.staleness_threshold_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(90, 180, 365).forEach { days ->
                                    FilterChip(
                                        selected = uiState.settings.stalenessThresholdDays == days,
                                        onClick = { onStalenessDaysChange(days) },
                                        label = { Text("${days}d") },
                                        modifier = Modifier.testTag("stale_chip_$days"),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.include_system_apps_label),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.include_system_apps_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.settings.includeSystemApps,
                                onCheckedChange = onIncludeSystemAppsChange,
                                modifier = Modifier.testTag("include_system_switch"),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.auto_check_library_label),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.auto_check_library_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.settings.autoCheckLibraryUpdates,
                                onCheckedChange = onAutoCheckLibraryUpdatesChange,
                                modifier = Modifier.testTag("auto_check_library_switch"),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.local_alerts_label),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.local_alerts_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.settings.localAlertsEnabled,
                                onCheckedChange = { enable ->
                                    if (!enable) {
                                        onLocalAlertsChange(false)
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !AlertNotifier.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onLocalAlertsChange(true)
                                    }
                                },
                                modifier = Modifier.testTag("local_alerts_switch"),
                            )
                        }

                        if (uiState.settings.localAlertsEnabled) {
                            OutlinedButton(
                                onClick = onSendSummaryNow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("send_summary_notif_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.send_test_summary))
                            }
                        }
                    }
                }
            }

            // Recent Scan History
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.scan_history_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        if (uiState.scanSnapshots.isEmpty()) {
                            Text(
                                text = stringResource(R.string.scan_history_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            uiState.scanSnapshots.take(6).forEachIndexed { idx, snap ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = Formatters.formatDateTime(snap.timestamp),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = "${snap.totalApps} apps · ${snap.criticalCount} critical · ${snap.watchCount} watch",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "${snap.overallScore}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = when {
                                            snap.overallScore < 55 -> diag.critical
                                            snap.overallScore < 80 -> diag.watch
                                            else -> diag.stable
                                        },
                                    )
                                }
                                if (idx < uiState.scanSnapshots.take(6).lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }

            // Local Data Controls
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_data_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        var confirmClearCache by remember { mutableStateOf(false) }
                        val cacheLabel = Formatters.formatBytes(uiState.optimizerSupport?.ownCacheSizeBytes ?: 0L)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onResetMutedApps,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reset_muted_button"),
                            ) {
                                Text(stringResource(R.string.reset_muted_alerts), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onClearScanHistory,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_history_button"),
                            ) {
                                Text(stringResource(R.string.clear_scan_history), maxLines = 1)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text(
                            text = stringResource(R.string.clear_own_cache_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { confirmClearCache = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_clear_cache_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.clear_own_cache_button, cacheLabel))
                        }
                        if (confirmClearCache) {
                            AlertDialog(
                                onDismissRequest = { confirmClearCache = false },
                                title = { Text(stringResource(R.string.clear_own_cache_dialog_title)) },
                                text = { Text(stringResource(R.string.clear_own_cache_dialog_body)) },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            confirmClearCache = false
                                            onClearOwnCache()
                                        },
                                        modifier = Modifier.testTag("settings_confirm_clear_cache_button"),
                                    ) {
                                        Text(stringResource(R.string.clear_own_cache_confirm))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { confirmClearCache = false }) {
                                        Text(stringResource(R.string.sheet_cancel))
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Privacy & Play Policy Transparency
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PrivacyTip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_privacy_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_privacy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
