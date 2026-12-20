package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppDiagnostic
import com.example.data.model.SourceAvailability
import com.example.data.model.SourceSearchSummary
import com.example.data.model.TerminalLogEntry
import com.example.data.model.TerminalLogLevel
import com.example.data.model.TrustedSourceResult
import com.example.data.sources.SourceSearchEvent
import com.example.data.sources.TrustedSourceFinder
import com.example.ui.components.ReasonTagChip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.util.ExternalActionResult
import com.example.ui.util.ExternalActions

private val ConsoleBg = Color(0xFF070B0F)
private val ConsoleHeaderBg = Color(0xFF101720)
private val ConsoleBorder = Color(0xFF213040)
private val ConsoleTimestamp = Color(0xFF64748B)
private val ConsoleBodyText = Color(0xFFD9E3EE)
private val ConsoleCmd = Color(0xFF67E8F9)
private val ConsoleInfo = Color(0xFF93C5FD)
private val ConsoleOk = Color(0xFF2EE5B8)
private val ConsoleWarn = Color(0xFFFBBF24)
private val ConsoleMiss = Color(0xFF94A3B8)
private val ConsoleErr = Color(0xFFFF5C6C)
private val ConsoleDone = Color(0xFF4ADE80)

@Composable
fun TrustedSourcesScreen(
    app: AppDiagnostic,
    onBack: () -> Unit,
    onFeedbackMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val finder = remember(context) { TrustedSourceFinder(context.applicationContext) }
    val logs = remember { mutableStateListOf<TerminalLogEntry>() }
    var progress by remember { mutableFloatStateOf(0f) }
    var isRunning by remember { mutableStateOf(true) }
    var summary by remember { mutableStateOf<SourceSearchSummary?>(null) }
    var runToken by remember { mutableIntStateOf(0) }

    val consoleScrollState = rememberLazyListState()
    val logCopiedMsg = stringResource(R.string.trusted_sources_log_copied)
    val cannotOpenMsg = stringResource(R.string.cannot_open_link)
    val shareSubject = stringResource(R.string.trusted_sources_share_subject, app.appName)

    LaunchedEffect(app.packageName, runToken) {
        logs.clear()
        summary = null
        progress = 0f
        isRunning = true
        finder.searchTrustedSources(app).collect { event ->
            when (event) {
                is SourceSearchEvent.Log -> logs.add(event.entry)
                is SourceSearchEvent.Progress -> progress = event.fraction
                is SourceSearchEvent.Complete -> {
                    summary = event.summary
                    isRunning = false
                }
            }
        }
    }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            consoleScrollState.animateScrollToItem(logs.lastIndex)
        }
    }

    fun formatPlainLog(): String = logs.joinToString("\n") {
        "[${it.timestamp}] [${it.level.tag}] ${it.message}"
    }

    fun copyText(label: String, text: String, toast: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        onFeedbackMessage(toast)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("sources_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.detail_back_desc),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.trusted_sources_title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${app.appName} · v${app.versionName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isRunning) ConsoleCmd.copy(alpha = 0.16f) else ConsoleOk.copy(alpha = 0.16f),
            ) {
                Text(
                    text = if (isRunning) {
                        stringResource(R.string.trusted_sources_running)
                    } else {
                        stringResource(R.string.trusted_sources_done)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isRunning) ConsoleCmd else ConsoleOk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            IconButton(
                onClick = { if (!isRunning) runToken++ },
                enabled = !isRunning,
                modifier = Modifier.testTag("sources_rerun_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.trusted_sources_rescan),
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
                    .widthIn(max = 780.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Linux-style Terminal Console
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("linux_log_console"),
                        shape = RoundedCornerShape(16.dp),
                        color = ConsoleBg,
                        border = BorderStroke(1.dp, ConsoleBorder),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // TTY Header Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ConsoleHeaderBg)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(ConsoleErr.copy(alpha = 0.85f)))
                                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(ConsoleWarn.copy(alpha = 0.85f)))
                                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(ConsoleOk.copy(alpha = 0.85f)))
                                }
                                Text(
                                    text = "appguard@android:~/sources",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(progress * 100).toInt()}%",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = if (isRunning) ConsoleCmd else ConsoleOk,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp),
                                color = if (isRunning) ConsoleCmd else ConsoleOk,
                                trackColor = Color(0xFF15202B),
                            )

                            LazyColumn(
                                state = consoleScrollState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 210.dp, max = 300.dp)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                items(logs, key = { it.id }) { entry ->
                                    ConsoleLogLine(entry = entry)
                                }
                                if (isRunning) {
                                    item(key = "blinking_cursor") {
                                        BlinkingTerminalCursor()
                                    }
                                }
                            }

                            // Console Footer Actions
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ConsoleHeaderBg.copy(alpha = 0.7f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { copyText("AppGuard Source Log", formatPlainLog(), logCopiedMsg) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    border = BorderStroke(0.5.dp, ConsoleBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("copy_log_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = ConsoleBodyText,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.trusted_sources_copy_log),
                                        color = ConsoleBodyText,
                                        fontSize = 12.sp,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                            putExtra(Intent.EXTRA_TEXT, formatPlainLog())
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, shareSubject).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            })
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    border = BorderStroke(0.5.dp, ConsoleBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("share_log_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = null,
                                        tint = ConsoleBodyText,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share", color = ConsoleBodyText, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // SHA-256 Signature Verification Card
                summary?.sha256Signature?.let { sha256 ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.trusted_sources_sig_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = sha256,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.trusted_sources_sig_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { copyText("SHA-256 Signature", sha256, "SHA-256 fingerprint copied.") },
                                    modifier = Modifier.testTag("copy_sha256_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy SHA-256",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Store Results Section
                summary?.let { completed ->
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.trusted_sources_results_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    items(completed.sources, key = { it.id }) { source ->
                        TrustedSourceCard(
                            source = source,
                            onOpen = {
                                val res = ExternalActions.openTrustedSource(
                                    context = context,
                                    marketUri = source.marketUri,
                                    webUrl = source.url,
                                )
                                if (res == ExternalActionResult.FAILED) {
                                    onFeedbackMessage(cannotOpenMsg)
                                }
                            },
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun ConsoleLogLine(entry: TerminalLogEntry) {
    val levelColor = when (entry.level) {
        TerminalLogLevel.CMD -> ConsoleCmd
        TerminalLogLevel.INFO -> ConsoleInfo
        TerminalLogLevel.OK -> ConsoleOk
        TerminalLogLevel.WARN -> ConsoleWarn
        TerminalLogLevel.MISS -> ConsoleMiss
        TerminalLogLevel.ERR -> ConsoleErr
        TerminalLogLevel.DONE -> ConsoleDone
    }

    val lineText = buildAnnotatedString {
        withStyle(SpanStyle(color = ConsoleTimestamp)) {
            append("${entry.timestamp} ")
        }
        withStyle(SpanStyle(color = levelColor, fontWeight = FontWeight.SemiBold)) {
            append("[${entry.level.tag}] ")
        }
        withStyle(SpanStyle(color = if (entry.level == TerminalLogLevel.CMD) ConsoleCmd else ConsoleBodyText)) {
            append(entry.message)
        }
    }

    Text(
        text = lineText,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    )
}

@Composable
private fun BlinkingTerminalCursor() {
    val transition = rememberInfiniteTransition(label = "cursor_blink")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cursor_alpha",
    )
    Text(
        text = "▌",
        fontFamily = JetBrainsMonoFamily,
        fontSize = 12.sp,
        color = ConsoleOk,
        modifier = Modifier.alpha(alpha),
    )
}

@Composable
private fun TrustedSourceCard(
    source: TrustedSourceResult,
    onOpen: () -> Unit,
) {
    val diag = LocalDiagnosticColors.current
    val (statusLabel, statusAccent) = when (source.availability) {
        SourceAvailability.UPDATE_AVAILABLE -> "Update Available" to diag.critical
        SourceAvailability.UP_TO_DATE -> "Current Stable" to diag.stable
        SourceAvailability.LISTING_LIVE -> "Listing Live" to diag.stable
        SourceAvailability.CLIENT_ONLY -> "Client Installed" to diag.info
        SourceAvailability.WEB_ARCHIVE -> "Web Search" to MaterialTheme.colorScheme.onSurfaceVariant
        SourceAvailability.NOT_FOUND -> "Not Listed" to diag.watch
        SourceAvailability.OFFLINE_ERROR -> "Unverified Offline" to diag.watch
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_card_${source.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (source.availability == SourceAvailability.UPDATE_AVAILABLE) {
                diag.critical.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = source.storeName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReasonTagChip(text = statusLabel, accent = statusAccent)
                    ReasonTagChip(text = source.trustTier, accent = diag.info)
                }
                Text(
                    text = source.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = onOpen,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (source.availability == SourceAvailability.UPDATE_AVAILABLE) {
                        diag.critical
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_source_${source.id}"),
            ) {
                Text(stringResource(R.string.trusted_sources_open))
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
