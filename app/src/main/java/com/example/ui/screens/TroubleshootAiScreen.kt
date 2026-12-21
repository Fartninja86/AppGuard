package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.DeviceBaseline
import com.example.data.model.OptimizerSupportStatus
import com.example.data.preferences.CommandPrefixMode
import com.example.ui.components.AppIconBadge
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.viewmodel.TroubleshootTurn
import com.example.ui.viewmodel.TroubleshootUiState
import com.example.ui.viewmodel.TroubleshootViewModel

private val QuickSymptoms = listOf(
    "App crashes",
    "Freezes or lags",
    "Battery drain",
    "Notifications delayed",
    "Login / WebView glitch",
    "Won't update / install",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TroubleshootAiScreen(
    app: AppDiagnostic,
    baseline: DeviceBaseline?,
    optimizerSupport: OptimizerSupportStatus?,
    incidents: List<StabilityIncidentEntity>,
    loadIcon: suspend (String) -> ImageBitmap?,
    initialSymptom: String? = null,
    onBack: () -> Unit,
    onFeedbackMessage: (String) -> Unit,
    commandPrefixMode: CommandPrefixMode = CommandPrefixMode.RISH,
    onCommandPrefixModeChange: (CommandPrefixMode) -> Unit = {},
    modifier: Modifier = Modifier,
    troubleshootViewModel: TroubleshootViewModel = viewModel(),
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    val uiState by troubleshootViewModel.uiState.collectAsStateWithLifecycle()

    var selectedSymptom by remember(initialSymptom) {
        mutableStateOf(
            initialSymptom?.takeIf { s -> QuickSymptoms.any { it.equals(s, ignoreCase = true) } }
                ?.let { s -> QuickSymptoms.first { it.equals(s, ignoreCase = true) } }
                ?: QuickSymptoms.first(),
        )
    }
    var description by remember(initialSymptom) {
        mutableStateOf(
            initialSymptom?.takeIf { s -> s.isNotBlank() && QuickSymptoms.none { it.equals(s, ignoreCase = true) } }
                ?.let { "Logged symptom: $it" }
                .orEmpty(),
        )
    }
    var followUpText by remember { mutableStateOf("") }
    var showContextDetails by remember { mutableStateOf(false) }

    val copiedMsg = stringResource(R.string.ai_workaround_copied)
    val brandSummary = remember(baseline) {
        val brand = (baseline?.manufacturer ?: Build.MANUFACTURER).replaceFirstChar { it.uppercase() }
        val model = baseline?.model ?: Build.MODEL
        val rel = baseline?.androidRelease ?: Build.VERSION.RELEASE ?: "?"
        val sdk = baseline?.sdkInt ?: Build.VERSION.SDK_INT
        "$brand $model · Android $rel (API $sdk)"
    }
    val buildDisplay = remember { Build.DISPLAY.ifBlank { "Unknown" } }

    fun copyText(label: String, text: String, toastMessage: String = copiedMsg) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        onFeedbackMessage(toastMessage)
    }

    val isBusy = uiState is TroubleshootUiState.Loading || uiState is TroubleshootUiState.Streaming
    val turns = when (val s = uiState) {
        is TroubleshootUiState.Streaming -> s.turns
        is TroubleshootUiState.Success -> s.turns
        is TroubleshootUiState.Error -> s.turns
        else -> emptyList()
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("ai_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.detail_back_desc),
                )
            }
            AppIconBadge(
                packageName = app.packageName,
                appName = app.appName,
                loadIcon = loadIcon,
                size = 34.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ai_troubleshoot_title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${app.appName} v${app.versionName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (turns.isNotEmpty() && !isBusy) {
                IconButton(
                    onClick = troubleshootViewModel::reset,
                    modifier = Modifier.testTag("ai_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.ai_reset_chat),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Transparent Device & App Context Card
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showContextDetails = !showContextDetails }
                            .testTag("ai_context_card"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ai_context_title),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = brandSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = if (showContextDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (showContextDetails) {
                                Text(
                                    text = "Build: $buildDisplay\n" +
                                        "Security Patch: ${baseline?.securityPatch ?: Build.VERSION.SECURITY_PATCH}\n" +
                                        "App: ${app.packageName} (v${app.versionName}, code ${app.versionCode})\n" +
                                        "Target / Min API: ${app.targetSdk} / ${app.minSdk}\n" +
                                        "Logged Issues Included: ${incidents.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Initial Report Composer
                if (uiState is TroubleshootUiState.Idle) {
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
                                Text(
                                    text = stringResource(R.string.ai_symptom_prompt),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    QuickSymptoms.forEach { symptom ->
                                        FilterChip(
                                            selected = selectedSymptom == symptom,
                                            onClick = { selectedSymptom = symptom },
                                            label = { Text(symptom, style = MaterialTheme.typography.bodySmall) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = description,
                                    onValueChange = { description = it },
                                    placeholder = { Text(stringResource(R.string.ai_describe_hint)) },
                                    minLines = 3,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_description_input"),
                                )
                                Button(
                                    onClick = {
                                        troubleshootViewModel.startInvestigation(
                                            app = app,
                                            baseline = baseline,
                                            optimizerSupport = optimizerSupport,
                                            appIncidents = incidents,
                                            selectedSymptom = selectedSymptom,
                                            userDescription = description,
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ai_investigate_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.ai_investigate_button))
                                }
                            }
                        }
                    }
                }

                // Conversation / Streamed Workaround Turns
                items(turns, key = { it.id }) { turn ->
                    TurnBubbleCard(
                        turn = turn,
                        appName = app.appName,
                        commandPrefixMode = commandPrefixMode,
                        onCommandPrefixModeChange = onCommandPrefixModeChange,
                        onCopyCommand = { cmd ->
                            val formatted = commandPrefixMode.formatCommand(cmd)
                            copyText(
                                label = "AppGuard Command",
                                text = formatted,
                                toastMessage = "Copied: $formatted",
                            )
                        },
                        onCopy = { copyText("AppGuard Workaround", turn.text) },
                        onShare = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "AppGuard Workaround: ${app.appName}")
                                putExtra(Intent.EXTRA_TEXT, turn.text)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(share, "Share workaround").apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            }
                        },
                    )
                }

                // Loading Indicator
                if (uiState is TroubleshootUiState.Loading) {
                    item(key = "ai_loading") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp,
                                )
                                Text(
                                    text = stringResource(R.string.ai_analyzing),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Transparent Error State
                if (uiState is TroubleshootUiState.Error) {
                    val err = uiState as TroubleshootUiState.Error
                    item(key = "ai_error") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_error_card"),
                            shape = RoundedCornerShape(16.dp),
                            color = diag.criticalContainer,
                            border = BorderStroke(1.dp, diag.critical.copy(alpha = 0.5f)),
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
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = diag.critical,
                                    )
                                    Text(
                                        text = "Investigation failed",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = diag.onCriticalContainer,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = err.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = diag.onCriticalContainer,
                                )
                                OutlinedButton(
                                    onClick = troubleshootViewModel::retryLast,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("ai_retry_button"),
                                ) {
                                    Text(stringResource(R.string.ai_retry))
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }

        // Follow-up Bar (shown once an investigation has started)
        if (turns.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = followUpText,
                        onValueChange = { followUpText = it },
                        placeholder = { Text(stringResource(R.string.ai_followup_hint)) },
                        singleLine = true,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_followup_input"),
                    )
                    IconButton(
                        onClick = {
                            val prompt = followUpText.trim()
                            if (prompt.isNotEmpty()) {
                                followUpText = ""
                                troubleshootViewModel.sendFollowUp(prompt)
                            }
                        },
                        enabled = !isBusy && followUpText.isNotBlank(),
                        modifier = Modifier.testTag("ai_send_followup_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.ai_send_followup),
                            tint = if (!isBusy && followUpText.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

private sealed interface AiContentSegment {
    data class Prose(val text: String) : AiContentSegment
    data class Command(val rawCommand: String) : AiContentSegment
}

private val STANDALONE_COMMAND_PREFIXES = listOf(
    "cmd ",
    "pm ",
    "am ",
    "dumpsys ",
    "settings ",
    "rish ",
    "rish\t",
    "\$home/rish",
    "s -c ",
    "sh ",
    "pkg ",
    "chmod ",
    "export ",
    "adb ",
    "termux-",
)

private val INLINE_BACKTICK_COMMAND_REGEX = Regex("`([^`\n]{4,180})`")

private fun looksLikeShellCommand(line: String): Boolean {
    val clean = line.trim().removePrefix("$ ").trim()
    if (clean.isEmpty() || clean.startsWith("#")) return false
    val lower = clean.lowercase()
    return STANDALONE_COMMAND_PREFIXES.any { lower.startsWith(it) } ||
        (clean.startsWith("rish") && clean.length > 4)
}

private fun parseAiResponseSegments(rawText: String): List<AiContentSegment> {
    val segments = mutableListOf<AiContentSegment>()
    val proseBuffer = StringBuilder()
    var inCodeBlock = false
    val codeLines = mutableListOf<String>()

    fun flushProse() {
        val text = proseBuffer.toString().trim()
        if (text.isNotEmpty()) {
            segments += AiContentSegment.Prose(text)
            // Also surface inline backticked shell commands inside prose as copyable chips
            INLINE_BACKTICK_COMMAND_REGEX.findAll(text).forEach { match ->
                val candidate = match.groupValues[1].trim()
                if (looksLikeShellCommand(candidate)) {
                    segments += AiContentSegment.Command(candidate)
                }
            }
        }
        proseBuffer.clear()
    }

    fun flushCodeBlock() {
        val runnableLines = codeLines
            .map { it.trim().removePrefix("$ ").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        if (runnableLines.isNotEmpty()) {
            runnableLines.forEach { cmd ->
                segments += AiContentSegment.Command(cmd)
            }
        }
        codeLines.clear()
    }

    rawText.lines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (inCodeBlock) {
                flushCodeBlock()
                inCodeBlock = false
            } else {
                flushProse()
                inCodeBlock = true
            }
        } else if (inCodeBlock) {
            codeLines += line
        } else if (looksLikeShellCommand(trimmed)) {
            flushProse()
            segments += AiContentSegment.Command(trimmed.removePrefix("$ ").trim())
        } else {
            proseBuffer.appendLine(line)
        }
    }

    if (inCodeBlock) {
        flushCodeBlock()
    }
    flushProse()
    return segments
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TurnBubbleCard(
    turn: TroubleshootTurn,
    appName: String,
    commandPrefixMode: CommandPrefixMode,
    onCommandPrefixModeChange: (CommandPrefixMode) -> Unit,
    onCopyCommand: (String) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    if (turn.isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.widthIn(max = 520.dp),
            ) {
                Text(
                    text = turn.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    } else {
        val segments = remember(turn.text) { parseAiResponseSegments(turn.text) }
        val hasCommands = remember(segments) { segments.any { it is AiContentSegment.Command } }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_response_card_${turn.id}"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Device-Tailored Workaround · $appName",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (hasCommands) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CommandPrefixMode.entries.forEach { mode ->
                            FilterChip(
                                selected = commandPrefixMode == mode,
                                onClick = { onCommandPrefixModeChange(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("ai_prefix_chip_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }

                var commandIndex = 0
                segments.forEach { segment ->
                    when (segment) {
                        is AiContentSegment.Prose -> {
                            Text(
                                text = segment.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        is AiContentSegment.Command -> {
                            val idx = commandIndex++
                            val formattedCommand = commandPrefixMode.formatCommand(segment.rawCommand)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = formattedCommand,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { onCopyCommand(segment.rawCommand) },
                                        modifier = Modifier.testTag("ai_copy_cmd_${turn.id}_$idx"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.copy_command_desc),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!turn.isStreaming) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onCopy,
                            modifier = Modifier.testTag("ai_copy_workaround_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_copy_workaround))
                        }
                        TextButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}
