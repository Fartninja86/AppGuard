package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppFilter
import com.example.data.model.CheckStatus
import com.example.data.model.CoreComponentStatus
import com.example.data.model.DeviceBaseline
import com.example.data.model.OptimizerSupportStatus
import com.example.data.preferences.CommandPrefixMode
import com.example.ui.components.AppDiagnosticRowCard
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.HomeLauncherHealthCard
import com.example.ui.components.LibraryUpdatesCard
import com.example.ui.components.ReasonTagChip
import com.example.ui.components.SetupGuideCard
import com.example.ui.components.SystemRecommendationsCard
import com.example.ui.components.statusColor
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalMint
import com.example.ui.theme.SignalMintDark
import com.example.ui.util.Formatters
import com.example.ui.viewmodel.AppGuardUiState

@Composable
fun OverviewScreen(
    uiState: AppGuardUiState,
    loadIcon: suspend (String) -> ImageBitmap?,
    onScanNow: () -> Unit,
    onOpenAppsWithFilter: (AppFilter) -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onOpenIssues: () -> Unit,
    onAiTroubleshoot: (String) -> Unit = {},
    onFeedbackMessage: (String) -> Unit = {},
    syncedDeviceCount: Int = 0,
    isCloudSignedIn: Boolean = false,
    isCloudSigningIn: Boolean = false,
    onEnableCloudSync: () -> Unit = {},
    onDeclineCloudSync: () -> Unit = {},
    onCheckLibraryUpdates: () -> Unit = {},
    onDismissLibraryEvent: (Long) -> Unit = {},
    onDismissAllLibraryEvents: () -> Unit = {},
    onCommandPrefixModeChange: (CommandPrefixMode) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val diag = LocalDiagnosticColors.current

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val formFactorLabel = when {
            maxWidth >= 840.dp -> "Tablet"
            maxWidth >= 600.dp -> "Compact Tablet"
            else -> "Phone"
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.overview_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.clickable(onClick = onOpenIssues),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (uiState.activeIssueCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${uiState.activeIssueCount} logged",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            // Hero Compatibility Score Banner with Radar Backdrop
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hero_health_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, Color(0xFF263344)),
                    tonalElevation = 2.dp,
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_health_radar),
                            contentDescription = "Diagnostic radar artwork",
                            contentScale = ContentScale.Crop,
                            alpha = 0.72f,
                            modifier = Modifier.matchParentSize(),
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            ObsidianBg.copy(alpha = 0.94f),
                                            ObsidianBg.copy(alpha = 0.76f),
                                            ObsidianBg.copy(alpha = 0.48f),
                                        ),
                                    ),
                                ),
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                HealthScoreGauge(
                                    score = uiState.overallHealthScore,
                                    size = 114.dp,
                                    strokeWidth = 10.dp,
                                    label = "SCORE",
                                    lowRamMode = uiState.deviceBaseline?.isLiteProfile == true,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val verdict = when {
                                        uiState.isInitialLoading -> "Scanning device…"
                                        uiState.criticalCount > 0 -> "${uiState.criticalCount} urgent update(s)"
                                        uiState.watchCount > 0 -> "${uiState.watchCount} app(s) to watch"
                                        else -> "Apps look compatible"
                                    }
                                    Text(
                                        text = stringResource(R.string.overview_title),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SignalMint,
                                    )
                                    Text(
                                        text = verdict,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color(0xFFF1F5F9),
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = uiState.lastScanTimestamp?.let {
                                            stringResource(R.string.last_scan_prefix, Formatters.formatDateTime(it))
                                        } ?: stringResource(R.string.never_scanned),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFCBD5E1),
                                    )
                                    val cloudSuffix = if (syncedDeviceCount > 0) " · $syncedDeviceCount device(s) synced" else ""
                                    Text(
                                        text = "${uiState.apps.size} visible apps analyzed$cloudSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8),
                                    )
                                }
                            }

                            if (uiState.isScanning) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = SignalMint,
                                    trackColor = Color(0xFF1F2B3A),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onScanNow,
                                    enabled = !uiState.isScanning,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SignalMint,
                                        contentColor = SignalMintDark,
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scan_now_button"),
                                ) {
                                    if (uiState.isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = SignalMintDark,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.scanning_progress), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Radar,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.scan_now), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3 Interactive Status Breakdown Tiles
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusMetricTile(
                        label = stringResource(R.string.status_critical),
                        count = uiState.criticalCount,
                        accent = diag.critical,
                        container = diag.criticalContainer,
                        onAccent = diag.onCriticalContainer,
                        icon = Icons.Rounded.SystemUpdate,
                        onClick = { onOpenAppsWithFilter(AppFilter.CRITICAL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_critical_tile"),
                    )
                    StatusMetricTile(
                        label = stringResource(R.string.status_watch),
                        count = uiState.watchCount,
                        accent = diag.watch,
                        container = diag.watchContainer,
                        onAccent = diag.onWatchContainer,
                        icon = Icons.Rounded.WarningAmber,
                        onClick = { onOpenAppsWithFilter(AppFilter.WATCH) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_watch_tile"),
                    )
                    StatusMetricTile(
                        label = stringResource(R.string.status_stable),
                        count = uiState.stableCount,
                        accent = diag.stable,
                        container = diag.stableContainer,
                        onAccent = diag.onStableContainer,
                        icon = Icons.Rounded.CheckCircle,
                        onClick = { onOpenAppsWithFilter(AppFilter.STABLE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_stable_tile"),
                    )
                }
            }

            // Optional System Sync Prompt (non-blocking — launches directly from device)
            if (!isCloudSignedIn && !uiState.settings.localOnlyModeAcknowledged) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("optional_sync_banner_card"),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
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
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Running from This Device",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = "Optional: enable system sync to back up logged issues and compare home launcher health across your other phones and tablets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = onDeclineCloudSync,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("banner_use_device_only_button"),
                                ) {
                                    Text("Use Device Only", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = onEnableCloudSync,
                                    enabled = !isCloudSigningIn,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("banner_enable_sync_button"),
                                ) {
                                    Text(if (isCloudSigningIn) "Connecting…" else "Enable Sync", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Getting Started & Shizuku/Termux Setup Guide
            item {
                SetupGuideCard(
                    optimizerSupport = uiState.optimizerSupport,
                    commandPrefixMode = uiState.settings.commandPrefixMode,
                    onCommandPrefixModeChange = onCommandPrefixModeChange,
                    onFeedbackMessage = onFeedbackMessage,
                )
            }

            // Auto-Detected Personal Play & App Library Updates
            item {
                LibraryUpdatesCard(
                    summary = uiState.libraryCheckSummary,
                    events = uiState.libraryEvents,
                    autoCheckEnabled = uiState.settings.autoCheckLibraryUpdates,
                    onCheckNow = onCheckLibraryUpdates,
                    onDismissEvent = onDismissLibraryEvent,
                    onDismissAllEvents = onDismissAllLibraryEvents,
                    onOpenAppDetail = onOpenAppDetail,
                    onFeedbackMessage = onFeedbackMessage,
                )
            }

            // Home Launcher & System Health + Ranked Optimization Options
            uiState.systemReport?.let { sysReport ->
                item {
                    HomeLauncherHealthCard(
                        report = sysReport,
                        loadIcon = loadIcon,
                        onOpenLauncherDetail = onOpenAppDetail,
                        onFeedbackMessage = onFeedbackMessage,
                    )
                }
                if (sysReport.recommendations.isNotEmpty()) {
                    item {
                        SystemRecommendationsCard(
                            recommendations = sysReport.recommendations,
                            onAiTroubleshoot = onAiTroubleshoot,
                            onFeedbackMessage = onFeedbackMessage,
                            commandPrefixMode = uiState.settings.commandPrefixMode,
                        )
                    }
                }
            }

            // Priority Update Alerts Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.priority_updates_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    TextButton(
                        onClick = { onOpenAppsWithFilter(AppFilter.ALL) },
                        modifier = Modifier.testTag("view_all_apps_button"),
                    ) {
                        Text(stringResource(R.string.view_all_apps))
                    }
                }
            }

            if (uiState.priorityAlerts.isEmpty() && !uiState.isInitialLoading) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(diag.stableContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = diag.stable,
                                )
                            }
                            Text(
                                text = stringResource(R.string.priority_updates_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.priorityAlerts,
                    key = { "priority_${it.packageName}" },
                ) { app ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically { it / 6 },
                    ) {
                        AppDiagnosticRowCard(
                            app = app,
                            loadIcon = loadIcon,
                            onClick = { onOpenAppDetail(app.packageName) },
                        )
                    }
                }
            }

            // Core System Runtime Components
            uiState.deviceBaseline?.let { baseline ->
                item {
                    CoreComponentsCard(
                        components = baseline.coreComponents,
                        onOpenComponent = onOpenAppDetail,
                    )
                }

                // Device Runtime Baseline
                item {
                    DeviceBaselineCard(
                        baseline = baseline,
                        formFactorLabel = formFactorLabel,
                        optimizerSupport = uiState.optimizerSupport,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatusMetricTile(
    label: String,
    count: Int,
    accent: Color,
    container: Color,
    onAccent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = onAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CoreComponentsCard(
    components: List<CoreComponentStatus>,
    onOpenComponent: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(vertical = 14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.core_components_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            components.forEachIndexed { index, component ->
                val accent = statusColor(component.status)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = component.isInstalled) {
                            onOpenComponent(component.packageName)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = component.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val detailLine = if (component.isInstalled) {
                            val sdkText = component.targetSdk?.let { " · API $it" } ?: ""
                            val ageText = component.daysSinceUpdate?.let { " · ${Formatters.formatRelativeAge(it)}" } ?: ""
                            "v${component.versionName}$sdkText$ageText"
                        } else {
                            component.versionName
                        }
                        Text(
                            text = detailLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (component.isInstalled) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (index < components.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceBaselineCard(
    baseline: DeviceBaseline,
    formFactorLabel: String,
    optimizerSupport: OptimizerSupportStatus? = null,
) {
    val diag = LocalDiagnosticColors.current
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
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.device_baseline_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = formFactorLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = "${baseline.manufacturer} ${baseline.model}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BaselineSpec(
                    label = stringResource(R.string.os_version_label),
                    value = "Android ${baseline.androidRelease} (API ${baseline.sdkInt})",
                    modifier = Modifier.weight(1f),
                )
                BaselineSpec(
                    label = stringResource(R.string.security_patch_label),
                    value = baseline.securityPatch,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BaselineSpec(
                    label = stringResource(R.string.memory_label),
                    value = "${baseline.availableMemoryMb} / ${baseline.totalMemoryMb} MB",
                    modifier = Modifier.weight(1f),
                )
                BaselineSpec(
                    label = stringResource(R.string.abi_label),
                    value = baseline.primaryAbis.take(2).joinToString(", ").ifBlank { "—" },
                    modifier = Modifier.weight(1f),
                )
            }

            if (optimizerSupport != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReasonTagChip(
                        text = if (optimizerSupport.isShizukuInstalled) "Shizuku: Detected" else "Shizuku: Not installed",
                        accent = if (optimizerSupport.isShizukuInstalled) diag.stable else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (optimizerSupport.supportsArtCompile) {
                        ReasonTagChip(
                            text = "ART Optimize: Ready",
                            accent = diag.info,
                        )
                    }
                    if (optimizerSupport.isTermuxInstalled) {
                        ReasonTagChip(
                            text = "Termux: Detected",
                            accent = diag.stable,
                        )
                    }
                }
            }

            if (baseline.isLegacyOs) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = diag.info,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.legacy_os_mode_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (baseline.isLiteProfile) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = diag.watch,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.lite_mode_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BaselineSpec(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
