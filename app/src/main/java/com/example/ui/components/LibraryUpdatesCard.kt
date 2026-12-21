package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.LibraryUpdateEventEntity
import com.example.data.model.LibraryCheckSummary
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.util.ExternalActionResult
import com.example.ui.util.ExternalActions
import com.example.ui.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryUpdatesCard(
    summary: LibraryCheckSummary,
    events: List<LibraryUpdateEventEntity>,
    autoCheckEnabled: Boolean,
    onCheckNow: () -> Unit,
    onDismissEvent: (Long) -> Unit,
    onDismissAllEvents: () -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onFeedbackMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    val confirmedCount = summary.candidates.count { it.hasConfirmedNewerBuild }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("library_updates_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (confirmedCount > 0 || events.isNotEmpty()) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.library_updates_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleText = when {
                        summary.isChecking -> "Checking Play & F-Droid store listings…"
                        summary.lastCheckedAt != null ->
                            "${summary.playLibraryCount} Play library app(s) · Checked ${Formatters.formatDateTime(summary.lastCheckedAt)}"
                        else ->
                            "${summary.playLibraryCount} Play library app(s) watched"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onCheckNow,
                    enabled = !summary.isChecking,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("check_library_updates_button"),
                ) {
                    if (summary.isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (summary.isChecking) "Checking" else "Check", maxLines = 1)
                }
            }

            if (summary.isChecking) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp)),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReasonTagChip(
                    text = if (autoCheckEnabled) "Auto-Detect: Active" else "Auto-Detect: Manual",
                    accent = if (autoCheckEnabled) diag.stable else diag.watch,
                )
                ReasonTagChip(
                    text = "Play Library: ${summary.playLibraryCount}",
                    accent = diag.info,
                )
                if (confirmedCount > 0) {
                    ReasonTagChip(
                        text = "$confirmedCount Confirmed Update(s)",
                        accent = diag.critical,
                    )
                }
            }

            // Recent Auto-Detected Local Changes
            if (events.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Detected Library Changes (${events.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = onDismissAllEvents,
                        modifier = Modifier.testTag("clear_library_events_button"),
                    ) {
                        Text("Clear All")
                    }
                }
                events.take(4).forEach { event ->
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
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = event.appName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val changeLabel = if (event.eventType == "UPDATED" && event.previousVersionName != null) {
                                    "Updated: v${event.previousVersionName} → v${event.newVersionName} (${event.sourceLabel})"
                                } else {
                                    "Added to library: v${event.newVersionName} (${event.sourceLabel})"
                                }
                                Text(
                                    text = changeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = diag.stable,
                                )
                            }
                            IconButton(
                                onClick = { onDismissEvent(event.id) },
                                modifier = Modifier.testTag("dismiss_library_event_${event.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Acknowledge change",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Store Update Candidates (Zero-permission Play Store / F-Droid links)
            if (summary.candidates.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Text(
                    text = "Store Updates & Verified Library Queue",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                summary.candidates.take(4).forEach { item ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            0.75.dp,
                            if (item.hasConfirmedNewerBuild) {
                                diag.critical.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.appName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Installed: v${item.installedVersionName} · ${item.availableVersionLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.hasConfirmedNewerBuild) diag.critical else MaterialTheme.colorScheme.primary,
                                    )
                                }
                                ReasonTagChip(
                                    text = item.sourceName,
                                    accent = if (item.hasConfirmedNewerBuild) diag.critical else diag.info,
                                )
                            }
                            Text(
                                text = item.summaryNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenAppDetail(item.packageName) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("lib_inspect_${item.packageName}"),
                                ) {
                                    Text("Inspect", maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        when (ExternalActions.openTrustedSource(context, item.marketUri, item.storeUrl)) {
                                            ExternalActionResult.OPENED_BROWSER_FALLBACK ->
                                                onFeedbackMessage("Opened ${item.sourceName} in browser.")
                                            ExternalActionResult.FAILED ->
                                                onFeedbackMessage("Unable to open store link.")
                                            ExternalActionResult.OPENED_STORE -> Unit
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("lib_update_${item.packageName}"),
                                ) {
                                    Icon(
                                        imageVector = if (item.marketUri != null) Icons.Rounded.SystemUpdateAlt else Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Store", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Compliance transparency footer
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.library_updates_compliance_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
