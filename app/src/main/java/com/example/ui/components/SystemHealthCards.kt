package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CheckStatus
import com.example.data.model.RiskLevel
import com.example.data.model.SystemActionType
import com.example.data.model.SystemStabilityRecommendation
import com.example.data.model.SystemStabilityReport
import com.example.data.preferences.CommandPrefixMode
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.util.ExternalActionResult
import com.example.ui.util.ExternalActions
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeLauncherHealthCard(
    report: SystemStabilityReport,
    loadIcon: suspend (String) -> ImageBitmap?,
    onOpenLauncherDetail: (String) -> Unit,
    onFeedbackMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    var showAllLaunchers by remember { mutableStateOf(false) }

    val defaultLauncher = report.installedLaunchers.firstOrNull { it.isDefaultLauncher }
    val headerAccent = when {
        report.defaultLauncherPackage.isNullOrBlank() || report.defaultLauncherPackage == "android" -> diag.critical
        defaultLauncher?.status == CheckStatus.FAIL -> diag.critical
        defaultLauncher?.status == CheckStatus.WARN -> diag.watch
        else -> diag.stable
    }

    val freeStorageGb = String.format(Locale.getDefault(), "%.1f GB", report.freeStorageMb / 1024.0)
    val animLabel = report.windowAnimationScale?.let { String.format(Locale.US, "%.1fx", it) } ?: "—"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_launcher_health_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(headerAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        tint = headerAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Home Launcher & System Health",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "System Stability Score: ${report.overallSystemScore}/100",
                        style = MaterialTheme.typography.labelSmall,
                        color = headerAccent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_HOME_SETTINGS)) {
                            onFeedbackMessage("Unable to open Home launcher settings.")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_home_settings_button"),
                ) {
                    Text("Switch", maxLines = 1)
                }
            }

            // Active Default Launcher Row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = defaultLauncher != null) {
                        defaultLauncher?.let { onOpenLauncherDetail(it.packageName) }
                    }
                    .testTag("default_launcher_row"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (defaultLauncher != null) {
                        AppIconBadge(
                            packageName = defaultLauncher.packageName,
                            appName = defaultLauncher.appName,
                            loadIcon = loadIcon,
                            size = 40.dp,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(diag.criticalContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = null,
                                tint = diag.onCriticalContainer,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = report.defaultLauncherName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (defaultLauncher != null) {
                                "Default Home · v${defaultLauncher.versionName} · API ${defaultLauncher.targetSdk} · Score ${defaultLauncher.healthScore}"
                            } else {
                                "No default launcher locked — tap Switch above to fix prompt delays."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (defaultLauncher != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Live System Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniMetricTile(
                    icon = Icons.Rounded.Storage,
                    label = "Free Storage",
                    value = freeStorageGb,
                    accent = if (report.isLowStorage) diag.critical else diag.stable,
                    modifier = Modifier.weight(1f),
                )
                MiniMetricTile(
                    icon = Icons.Rounded.Speed,
                    label = "RAM Free",
                    value = "${report.availableMemoryPercent}%",
                    accent = if (report.isMemoryPressureHigh) diag.watch else diag.stable,
                    modifier = Modifier.weight(1f),
                )
                MiniMetricTile(
                    icon = Icons.Rounded.Bolt,
                    label = "Anim Scale",
                    value = animLabel,
                    accent = diag.info,
                    modifier = Modifier.weight(1f),
                )
            }

            if (report.issuesSummary.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    report.issuesSummary.take(4).forEach { issue ->
                        ReasonTagChip(text = issue, accent = diag.watch)
                    }
                }
            }

            // Installed Launchers Expandable List
            if (report.installedLaunchers.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAllLaunchers = !showAllLaunchers }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Detected Home Launchers (${report.installedLaunchers.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = if (showAllLaunchers) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                if (showAllLaunchers) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        report.installedLaunchers.forEach { launcher ->
                            val accent = statusColor(launcher.status)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenLauncherDetail(launcher.packageName) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
                                        text = if (launcher.isDefaultLauncher) "${launcher.appName} (Default)" else launcher.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (launcher.issues.isEmpty()) {
                                            "v${launcher.versionName} · API ${launcher.targetSdk} · Healthy"
                                        } else {
                                            launcher.issues.joinToString(" · ")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${launcher.healthScore}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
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
private fun MiniMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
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
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SystemRecommendationsCard(
    recommendations: List<SystemStabilityRecommendation>,
    onAiTroubleshoot: (String) -> Unit,
    onFeedbackMessage: (String) -> Unit,
    commandPrefixMode: CommandPrefixMode = CommandPrefixMode.RISH,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    if (recommendations.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("system_recommendations_card"),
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
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Stability & Responsiveness Options",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            recommendations.forEachIndexed { idx, rec ->
                val accent = when (rec.priority) {
                    RiskLevel.CRITICAL -> diag.critical
                    RiskLevel.WATCH -> diag.watch
                    RiskLevel.STABLE -> diag.info
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = rec.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = rec.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = {
                                when (rec.actionType) {
                                    SystemActionType.OPEN_HOME_SETTINGS -> {
                                        if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_HOME_SETTINGS)) {
                                            onFeedbackMessage("Unable to open Home launcher settings.")
                                        }
                                    }
                                    SystemActionType.OPEN_APP_DETAILS -> {
                                        if (!ExternalActions.openSystemAppSettings(context, rec.actionTarget)) {
                                            onFeedbackMessage("Unable to open App Info.")
                                        }
                                    }
                                    SystemActionType.OPEN_PLAY_STORE -> {
                                        when (ExternalActions.openPlayStoreUpdate(context, rec.actionTarget)) {
                                            ExternalActionResult.OPENED_BROWSER_FALLBACK -> onFeedbackMessage("Opened store link in browser.")
                                            ExternalActionResult.FAILED -> onFeedbackMessage("Unable to open Play Store.")
                                            ExternalActionResult.OPENED_STORE -> Unit
                                        }
                                    }
                                    SystemActionType.OPEN_STORAGE_SETTINGS -> {
                                        if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) {
                                            onFeedbackMessage("Unable to open Storage settings.")
                                        }
                                    }
                                    SystemActionType.OPEN_DISPLAY_SETTINGS -> {
                                        if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_DISPLAY_SETTINGS)) {
                                            onFeedbackMessage("Unable to open Display settings.")
                                        }
                                    }
                                    SystemActionType.OPEN_BATTERY_SETTINGS -> {
                                        if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) {
                                            onFeedbackMessage("Unable to open Battery settings.")
                                        }
                                    }
                                    SystemActionType.OPEN_DEV_OPTIONS -> {
                                        if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) {
                                            onFeedbackMessage("Enable Developer Options in Settings → About phone first.")
                                        }
                                    }
                                    SystemActionType.COPY_COMMAND -> {
                                        val formatted = commandPrefixMode.formatCommand(rec.actionTarget)
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("AppGuard Optimization", formatted))
                                        onFeedbackMessage("Copied: $formatted")
                                    }
                                    SystemActionType.AI_TROUBLESHOOT -> {
                                        onAiTroubleshoot(rec.actionTarget)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("rec_action_${rec.id}"),
                        ) {
                            val icon = when (rec.actionType) {
                                SystemActionType.COPY_COMMAND -> Icons.Rounded.ContentCopy
                                SystemActionType.AI_TROUBLESHOOT -> Icons.Rounded.AutoAwesome
                                SystemActionType.OPEN_PLAY_STORE -> Icons.Rounded.SystemUpdate
                                else -> null
                            }
                            if (icon != null) {
                                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(rec.actionLabel, maxLines = 1)
                        }
                    }
                }
                if (idx < recommendations.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }
        }
    }
}
