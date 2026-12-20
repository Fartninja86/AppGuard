package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppDiagnostic
import com.example.data.model.CheckStatus
import com.example.data.model.IssueSeverity
import com.example.data.model.RiskLevel
import com.example.data.model.SymptomType
import com.example.ui.theme.LocalDiagnosticColors

@Composable
fun riskColor(riskLevel: RiskLevel): Color {
    val diag = LocalDiagnosticColors.current
    return when (riskLevel) {
        RiskLevel.CRITICAL -> diag.critical
        RiskLevel.WATCH -> diag.watch
        RiskLevel.STABLE -> diag.stable
    }
}

@Composable
fun riskContainerColor(riskLevel: RiskLevel): Pair<Color, Color> {
    val diag = LocalDiagnosticColors.current
    return when (riskLevel) {
        RiskLevel.CRITICAL -> diag.criticalContainer to diag.onCriticalContainer
        RiskLevel.WATCH -> diag.watchContainer to diag.onWatchContainer
        RiskLevel.STABLE -> diag.stableContainer to diag.onStableContainer
    }
}

@Composable
fun statusColor(status: CheckStatus): Color {
    val diag = LocalDiagnosticColors.current
    return when (status) {
        CheckStatus.PASS -> diag.stable
        CheckStatus.WARN -> diag.watch
        CheckStatus.FAIL -> diag.critical
        CheckStatus.INFO -> diag.info
    }
}

@Composable
fun AppIconBadge(
    packageName: String,
    appName: String,
    loadIcon: suspend (String) -> ImageBitmap?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    var iconBitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(packageName) {
        iconBitmap = loadIcon(packageName)
    }

    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = iconBitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = "$appName icon",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            val monogram = appName.trim().firstOrNull()?.uppercaseChar()?.toString()
            if (monogram != null) {
                Text(
                    text = monogram,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = "$appName icon",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
fun HealthScoreGauge(
    score: Int,
    size: Dp = 112.dp,
    strokeWidth: Dp = 10.dp,
    label: String? = null,
    lowRamMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val diag = LocalDiagnosticColors.current
    val accent = when {
        score < 55 -> diag.critical
        score < 80 -> diag.watch
        else -> diag.stable
    }
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val animatedProgress by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f),
        animationSpec = tween(durationMillis = if (lowRamMode) 250 else 700, easing = FastOutSlowInEasing),
        label = "health_gauge_progress",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Outer ambient glow (skipped in Android Go / low-RAM mode)
            if (!lowRamMode) {
                drawArc(
                    color = accent.copy(alpha = 0.14f),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 10f, cap = StrokeCap.Round),
                )
            }
            // Background track
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            // Value sweep
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(accent.copy(alpha = 0.72f), accent, accent),
                ),
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = score.toString(),
                style = if (size >= 100.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun RiskBadgePill(
    riskLevel: RiskLevel,
    score: Int? = null,
    isMuted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val (container, content) = if (isMuted) {
        MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        riskContainerColor(riskLevel)
    }
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isMuted) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(content),
                )
            }
            Text(
                text = if (score != null) "$score · ${riskLevel.label}" else riskLevel.label,
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ReasonTagChip(
    text: String,
    accent: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDiagnosticRowCard(
    app: AppDiagnostic,
    loadIcon: suspend (String) -> ImageBitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
) {
    val diag = LocalDiagnosticColors.current
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else if (!app.isMuted && app.riskLevel == RiskLevel.CRITICAL) {
        diag.critical.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("app_card_${app.packageName}"),
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIconBadge(
                    packageName = app.packageName,
                    appName = app.appName,
                    loadIcon = loadIcon,
                    size = 44.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "v${app.versionName} · API ${app.targetSdk} · ${app.installerLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RiskBadgePill(
                    riskLevel = app.riskLevel,
                    score = app.healthScore,
                    isMuted = app.isMuted,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                app.reasonTags.take(3).forEach { tag ->
                    val tagColor = when {
                        app.isMuted -> MaterialTheme.colorScheme.onSurfaceVariant
                        app.riskLevel == RiskLevel.CRITICAL -> diag.critical
                        app.riskLevel == RiskLevel.WATCH -> diag.watch
                        else -> diag.stable
                    }
                    ReasonTagChip(text = tag, accent = tagColor)
                }
                if (app.isMuted) {
                    ReasonTagChip(
                        text = stringResource(R.string.muted_badge),
                        accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogIssueBottomSheet(
    apps: List<AppDiagnostic>,
    initialPackageName: String?,
    onDismiss: () -> Unit,
    onSave: (AppDiagnostic, SymptomType, IssueSeverity, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedApp by remember(apps, initialPackageName) {
        mutableStateOf(
            apps.firstOrNull { it.packageName == initialPackageName } ?: apps.firstOrNull(),
        )
    }
    var appMenuExpanded by remember { mutableStateOf(false) }
    var symptom by remember { mutableStateOf(SymptomType.CRASH) }
    var severity by remember { mutableStateOf(IssueSeverity.HIGH) }
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.sheet_log_issue_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // App selector dropdown
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.sheet_select_app),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box {
                    OutlinedCard(
                        onClick = { appMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("issue_app_selector"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedApp?.appName ?: "No apps scanned yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                selectedApp?.let {
                                    Text(
                                        text = "v${it.versionName} (${it.packageName})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Choose app",
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = appMenuExpanded,
                        onDismissRequest = { appMenuExpanded = false },
                        modifier = Modifier.heightIn(max = 320.dp),
                    ) {
                        apps.sortedBy { it.appName.lowercase() }.forEach { candidate ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = candidate.appName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "v${candidate.versionName} · API ${candidate.targetSdk}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    selectedApp = candidate
                                    appMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            // Symptom selector chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.sheet_symptom_type),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SymptomType.entries.forEach { item ->
                        FilterChip(
                            selected = symptom == item,
                            onClick = { symptom = item },
                            label = { Text(item.label, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.testTag("symptom_chip_${item.name.lowercase()}"),
                        )
                    }
                }
            }

            // Severity selector row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.sheet_severity),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IssueSeverity.entries.forEach { sev ->
                        FilterChip(
                            selected = severity == sev,
                            onClick = { severity = sev },
                            label = { Text(sev.label, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.testTag("severity_chip_${sev.name.lowercase()}"),
                        )
                    }
                }
            }

            // Optional note
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.sheet_note_label)) },
                placeholder = { Text(stringResource(R.string.sheet_note_hint)) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("issue_note_input"),
                shape = RoundedCornerShape(12.dp),
            )

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("issue_cancel_button"),
                ) {
                    Text(stringResource(R.string.sheet_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        selectedApp?.let { app ->
                            onSave(app, symptom, severity, note)
                        }
                    },
                    enabled = selectedApp != null,
                    modifier = Modifier.testTag("issue_save_button"),
                ) {
                    Text(stringResource(R.string.sheet_save))
                }
            }
        }
    }
}
