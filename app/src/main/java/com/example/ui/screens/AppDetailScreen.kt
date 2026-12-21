package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.CheckStatus
import com.example.data.model.CompatibilityCheck
import com.example.data.model.OptimizerSupportStatus
import com.example.data.model.RiskLevel
import com.example.data.model.SymptomType
import com.example.data.preferences.CommandPrefixMode
import com.example.ui.components.AppIconBadge
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.ReasonTagChip
import com.example.ui.components.RiskBadgePill
import com.example.ui.components.statusColor
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.util.ExternalActionResult
import com.example.ui.util.ExternalActions
import com.example.ui.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDetailScreen(
    app: AppDiagnostic,
    deviceSdk: Int,
    incidents: List<StabilityIncidentEntity>,
    loadIcon: suspend (String) -> ImageBitmap?,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onLogIssueForApp: (AppDiagnostic) -> Unit,
    onToggleMute: (AppDiagnostic) -> Unit,
    onToggleResolveIncident: (StabilityIncidentEntity) -> Unit,
    onFeedbackMessage: (String) -> Unit,
    optimizerSupport: OptimizerSupportStatus? = null,
    onClearOwnCache: () -> Unit = {},
    onFindTrustedSources: (AppDiagnostic) -> Unit = {},
    onAiTroubleshoot: (AppDiagnostic) -> Unit = {},
    commandPrefixMode: CommandPrefixMode = CommandPrefixMode.RISH,
    onCommandPrefixModeChange: (CommandPrefixMode) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    var showAllPermissions by remember(app.packageName) { mutableStateOf(false) }

    val noStoreMsg = stringResource(R.string.no_play_store_found)
    val cannotOpenMsg = stringResource(R.string.cannot_open_link)
    val cannotLaunchMsg = stringResource(R.string.cannot_launch_app)

    Column(modifier = modifier.fillMaxSize()) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.detail_back_desc),
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(12.dp))
            }
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { onToggleMute(app) },
                modifier = Modifier.testTag("detail_mute_button"),
            ) {
                Icon(
                    imageVector = if (app.isMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                    contentDescription = if (app.isMuted) {
                        stringResource(R.string.action_unmute_alert)
                    } else {
                        stringResource(R.string.action_mute_alert)
                    },
                    tint = if (app.isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = { ExternalActions.shareCompatibilityReport(context, app, deviceSdk) },
                modifier = Modifier.testTag("detail_share_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.detail_share_desc),
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero Identity & Score Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                AppIconBadge(
                                    packageName = app.packageName,
                                    appName = app.appName,
                                    loadIcon = loadIcon,
                                    size = 56.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "v${app.versionName} (${app.versionCode}) · ${app.categoryLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                HealthScoreGauge(
                                    score = app.healthScore,
                                    size = 92.dp,
                                    strokeWidth = 8.dp,
                                    label = "HEALTH",
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    RiskBadgePill(riskLevel = app.riskLevel, isMuted = app.isMuted)
                                    Text(
                                        text = app.verdictTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        app.reasonTags.forEach { tag ->
                                            ReasonTagChip(
                                                text = tag,
                                                accent = when {
                                                    app.isMuted -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    app.riskLevel == RiskLevel.CRITICAL -> diag.critical
                                                    app.riskLevel == RiskLevel.WATCH -> diag.watch
                                                    else -> diag.stable
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // Primary Update & System Actions
                            Button(
                                onClick = {
                                    when (ExternalActions.openPlayStoreUpdate(context, app.packageName)) {
                                        ExternalActionResult.OPENED_BROWSER_FALLBACK -> onFeedbackMessage(noStoreMsg)
                                        ExternalActionResult.FAILED -> onFeedbackMessage(cannotOpenMsg)
                                        ExternalActionResult.OPENED_STORE -> Unit
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (app.riskLevel == RiskLevel.CRITICAL && !app.isMuted) {
                                        diag.critical
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_update_play_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_update_play))
                            }

                            OutlinedButton(
                                onClick = { onFindTrustedSources(app) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_find_trusted_sources_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_find_trusted_sources))
                            }

                            OutlinedButton(
                                onClick = { onAiTroubleshoot(app) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_ai_troubleshoot_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_ai_troubleshoot),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            if (app.isHeavyForLowRam) {
                                OutlinedButton(
                                    onClick = {
                                        when (ExternalActions.searchLiteAlternativeInStore(context, app.appName)) {
                                            ExternalActionResult.OPENED_BROWSER_FALLBACK -> onFeedbackMessage(noStoreMsg)
                                            ExternalActionResult.FAILED -> onFeedbackMessage(cannotOpenMsg)
                                            ExternalActionResult.OPENED_STORE -> Unit
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("detail_find_lite_button"),
                                ) {
                                    Text(stringResource(R.string.action_find_lite_version))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (!ExternalActions.openSystemAppSettings(context, app.packageName)) {
                                            onFeedbackMessage(cannotOpenMsg)
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_app_info_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_app_info), maxLines = 1)
                                }

                                if (app.isLaunchable && app.packageName != context.packageName) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!ExternalActions.launchApp(context, app.packageName)) {
                                                onFeedbackMessage(cannotLaunchMsg)
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("detail_launch_app_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_launch_app), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Diagnostic Checks
                item {
                    Text(
                        text = stringResource(R.string.section_diagnostic_checks),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            app.checks.forEachIndexed { idx, check ->
                                CheckRow(check = check)
                                if (idx < app.checks.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
                }

                // Stability Incidents for This App
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.section_app_incidents),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        TextButton(
                            onClick = { onLogIssueForApp(app) },
                            modifier = Modifier.testTag("detail_log_issue_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BugReport,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Log")
                        }
                    }
                }

                if (incidents.isEmpty()) {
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
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = diag.stable,
                                )
                                Text(
                                    text = stringResource(R.string.no_app_incidents),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(incidents, key = { "detail_inc_${it.id}" }) { incident ->
                        val symptom = runCatching { SymptomType.valueOf(incident.symptomType) }.getOrNull()
                        val updatedSince = !incident.isResolved && incident.versionCodeAtLog < app.versionCode
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (incident.isResolved) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (incident.isResolved) diag.stable else diag.watch,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = "${symptom?.label ?: incident.symptomType} · ${incident.severity}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Logged on v${incident.versionNameAtLog} · ${Formatters.formatDate(incident.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (incident.note.isNotBlank()) {
                                        Text(
                                            text = incident.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (updatedSince) {
                                        ReasonTagChip(
                                            text = stringResource(R.string.updated_since_issue),
                                            accent = diag.info,
                                        )
                                    }
                                }
                                TextButton(onClick = { onToggleResolveIncident(incident) }) {
                                    Text(
                                        if (incident.isResolved) {
                                            stringResource(R.string.reopen_issue)
                                        } else {
                                            stringResource(R.string.mark_resolved)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Package Metadata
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
                            Text(
                                text = stringResource(R.string.section_package_meta),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            MetadataRow("First Installed", Formatters.formatDate(app.firstInstallTime))
                            MetadataRow("Last Updated", "${Formatters.formatDate(app.lastUpdateTime)} (${Formatters.formatRelativeAge(app.daysSinceUpdate)})")
                            MetadataRow("Target / Min SDK", "API ${app.targetSdk} / Min ${app.minSdk}")
                            app.compileSdk?.let { MetadataRow("Compile SDK", "API $it") }
                            MetadataRow("Install Source", app.installerLabel)
                            MetadataRow("Install Size", Formatters.formatBytes(app.apkSizeBytes))
                            MetadataRow("Split APKs", if (app.splitCount > 0) "${app.splitCount} splits" else "Single APK")
                            MetadataRow("Native Libraries", if (app.hasNativeLibs) "Present" else "None")
                        }
                    }
                }

                // Permissions Snapshot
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
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.section_permissions_snapshot),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${app.requestedPermissions.size} total",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (app.flaggedPermissions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    app.flaggedPermissions.forEach { flagged ->
                                        ReasonTagChip(
                                            text = flagged.substringBefore(" ("),
                                            accent = diag.watch,
                                        )
                                    }
                                }
                            }

                            val displayed = if (showAllPermissions) {
                                app.requestedPermissions
                            } else {
                                app.requestedPermissions.take(6)
                            }
                            if (displayed.isEmpty()) {
                                Text(
                                    text = "No permissions declared in manifest.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                displayed.forEach { perm ->
                                    Text(
                                        text = perm.removePrefix("android.permission."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (app.requestedPermissions.size > 6) {
                                    TextButton(
                                        onClick = { showAllPermissions = !showAllPermissions },
                                        contentPadding = PaddingValues(0.dp),
                                    ) {
                                        Text(
                                            if (showAllPermissions) {
                                                "Show fewer permissions"
                                            } else {
                                                "Show all ${app.requestedPermissions.size} permissions"
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Non-root Shizuku Optimizations & Cache Clear
                item {
                    TerminalCommandsCard(
                        app = app,
                        optimizerSupport = optimizerSupport,
                        commandPrefixMode = commandPrefixMode,
                        onCommandPrefixModeChange = onCommandPrefixModeChange,
                        onClearOwnCache = onClearOwnCache,
                        onCopied = onFeedbackMessage,
                    )
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

private data class OptimizerCommand(
    val title: String,
    val command: String,
    val note: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TerminalCommandsCard(
    app: AppDiagnostic,
    optimizerSupport: OptimizerSupportStatus?,
    commandPrefixMode: CommandPrefixMode,
    onCommandPrefixModeChange: (CommandPrefixMode) -> Unit,
    onClearOwnCache: () -> Unit,
    onCopied: (String) -> Unit,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    val isOwnApp = app.packageName == context.packageName
    val copiedOneMsg = stringResource(R.string.command_copied_toast)
    val copiedAllMsg = stringResource(R.string.all_commands_copied_toast, app.appName)
    val cannotOpenMsg = stringResource(R.string.cannot_open_link)

    val commands = remember(app.packageName) {
        listOf(
            OptimizerCommand(
                title = "Optimize app code (ART speed-profile)",
                command = "cmd package compile -m speed-profile -f ${app.packageName}",
                note = "Speeds up app startup and reduces frame jank on your device without root.",
            ),
            OptimizerCommand(
                title = "Trim app caches safely",
                command = "pm trim-caches 2G",
                note = "Asks Android to clear cached files (never app data) through Shizuku.",
            ),
            OptimizerCommand(
                title = "Force-stop stuck background process",
                command = "am force-stop ${app.packageName}",
                note = "Safely stops a frozen or battery-draining instance without clearing data.",
            ),
            OptimizerCommand(
                title = "Inspect live memory footprint",
                command = "dumpsys meminfo ${app.packageName}",
                note = "Check RAM usage to spot bloat or memory leaks before/after an update.",
            ),
        )
    }

    fun copyToClipboard(label: String, text: String, toastMessage: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        onCopied(toastMessage)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("terminal_commands_card"),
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
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.section_terminal_commands),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = {
                        val combined = commands.joinToString("\n") { commandPrefixMode.formatCommand(it.command) }
                        copyToClipboard("AppGuard Commands", combined, copiedAllMsg)
                    },
                    modifier = Modifier.testTag("copy_all_commands_button"),
                ) {
                    Text(stringResource(R.string.copy_all_commands))
                }
            }

            // Live Support Detection Badges
            if (optimizerSupport != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReasonTagChip(
                        text = "${stringResource(R.string.support_shizuku)}: ${
                            if (optimizerSupport.isShizukuInstalled) {
                                optimizerSupport.shizukuVersion?.let { "v$it" }
                                    ?: stringResource(R.string.status_detected)
                            } else {
                                stringResource(R.string.status_not_installed)
                            }
                        }",
                        accent = if (optimizerSupport.isShizukuInstalled) diag.stable else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ReasonTagChip(
                        text = "${stringResource(R.string.support_art_compile)}: ${
                            if (optimizerSupport.supportsArtCompile) {
                                stringResource(R.string.status_supported)
                            } else {
                                stringResource(R.string.status_not_installed)
                            }
                        }",
                        accent = if (optimizerSupport.supportsArtCompile) diag.stable else diag.watch,
                    )
                    if (optimizerSupport.isTermuxInstalled) {
                        ReasonTagChip(
                            text = "${stringResource(R.string.support_termux)}: ${
                                stringResource(R.string.status_detected)
                            }",
                            accent = diag.stable,
                        )
                    }
                }

                if (optimizerSupport.isShizukuInstalled || optimizerSupport.isTermuxInstalled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (optimizerSupport.isShizukuInstalled) {
                            OutlinedButton(
                                onClick = {
                                    if (!ExternalActions.launchApp(context, "moe.shizuku.privileged.api")) {
                                        onCopied(cannotOpenMsg)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_shizuku_button"),
                            ) {
                                Text(stringResource(R.string.open_shizuku), maxLines = 1)
                            }
                        }
                        if (optimizerSupport.isTermuxInstalled) {
                            OutlinedButton(
                                onClick = {
                                    if (!ExternalActions.launchApp(context, "com.termux")) {
                                        onCopied(cannotOpenMsg)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_termux_button"),
                            ) {
                                Text(stringResource(R.string.open_termux), maxLines = 1)
                            }
                        }
                    }
                }
                if (!optimizerSupport.isShizukuInstalled || !optimizerSupport.isTermuxInstalled) {
                    Text(
                        text = stringResource(R.string.setup_guide_redirect_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Cache Clearing Control
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.clear_cache_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (isOwnApp) {
                    var confirmClearOpen by remember { mutableStateOf(false) }
                    val cacheLabel = Formatters.formatBytes(optimizerSupport?.ownCacheSizeBytes ?: 0L)
                    OutlinedButton(
                        onClick = { confirmClearOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_clear_own_cache_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.clear_own_cache_button, cacheLabel))
                    }
                    Text(
                        text = stringResource(R.string.clear_own_cache_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (confirmClearOpen) {
                        AlertDialog(
                            onDismissRequest = { confirmClearOpen = false },
                            title = { Text(stringResource(R.string.clear_own_cache_dialog_title)) },
                            text = { Text(stringResource(R.string.clear_own_cache_dialog_body)) },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        confirmClearOpen = false
                                        onClearOwnCache()
                                    },
                                    modifier = Modifier.testTag("detail_confirm_clear_cache_button"),
                                ) {
                                    Text(stringResource(R.string.clear_own_cache_confirm))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmClearOpen = false }) {
                                    Text(stringResource(R.string.sheet_cancel))
                                }
                            },
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (!ExternalActions.openSystemAppSettings(context, app.packageName)) {
                                onCopied(cannotOpenMsg)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_open_cache_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.clear_other_cache_button))
                    }
                    Text(
                        text = stringResource(R.string.clear_other_cache_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Text(
                text = stringResource(R.string.terminal_commands_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CommandPrefixMode.entries.forEach { mode ->
                    FilterChip(
                        selected = commandPrefixMode == mode,
                        onClick = { onCommandPrefixModeChange(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("detail_prefix_chip_${mode.name.lowercase()}"),
                    )
                }
            }

            commands.forEachIndexed { idx, item ->
                val formatted = commandPrefixMode.formatCommand(item.command)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = formatted,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = item.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { copyToClipboard(item.title, formatted, copiedOneMsg) },
                            modifier = Modifier.testTag("copy_command_button_$idx"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.copy_command_desc),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(check: CompatibilityCheck) {
    val accent = statusColor(check.status)
    val icon = when (check.status) {
        CheckStatus.PASS -> Icons.Rounded.CheckCircle
        CheckStatus.WARN -> Icons.Rounded.WarningAmber
        CheckStatus.FAIL -> Icons.Rounded.ErrorOutline
        CheckStatus.INFO -> Icons.Rounded.Info
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = check.status.name,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = check.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = check.value,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
            Text(
                text = check.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
