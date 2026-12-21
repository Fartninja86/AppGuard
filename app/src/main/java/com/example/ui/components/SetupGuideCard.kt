package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.OptimizerSupportStatus
import com.example.data.preferences.CommandPrefixMode
import com.example.ui.theme.LocalDiagnosticColors
import com.example.ui.util.ExternalActionResult
import com.example.ui.util.ExternalActions

private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
private const val TERMUX_PACKAGE = "com.termux"
private const val SHIZUKU_FDROID_URL =
    "https://apt.izzysoft.de/fdroid/index/apk/moe.shizuku.privileged.api"
private const val TERMUX_FDROID_URL = "https://f-droid.org/packages/com.termux/"

private data class GuideCommand(
    val id: String,
    val title: String,
    val command: String,
    val note: String,
)

private val WIRELESS_PREP_COMMANDS = listOf(
    GuideCommand(
        id = "termux_install_tools",
        title = "1. Install ADB tools in Termux",
        command = "pkg update && pkg upgrade -y && pkg install android-tools -y",
        note = "Prepares Termux so it can pair with Android Wireless debugging on-device.",
    ),
    GuideCommand(
        id = "adb_pair_local",
        title = "2. Pair with Wireless debugging",
        command = "adb pair localhost:<PORT> <CODE>",
        note = "Replace <PORT> and <CODE> from Developer options → Wireless debugging → Pair device with pairing code.",
    ),
    GuideCommand(
        id = "adb_connect_local",
        title = "3. Connect to the active debugging port",
        command = "adb connect localhost:<CONNECT_PORT>",
        note = "Use the port shown under IP address & Port on the main Wireless debugging screen.",
    ),
    GuideCommand(
        id = "start_shizuku",
        title = "4. Start Shizuku service (no root)",
        command = "adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh",
        note = "Run again after restarting the phone if Shizuku isn't already running.",
    ),
)

private val TERMUX_RISH_COMMANDS = listOf(
    GuideCommand(
        id = "termux_storage",
        title = "1. Grant storage access (first time only)",
        command = "termux-setup-storage",
        note = "First, export rish & rish_shizuku.dex from Shizuku → Use Shizuku in terminal apps into Downloads.",
    ),
    GuideCommand(
        id = "termux_one_paste_rish",
        title = "2. One-Paste Global 'rish' & 's' Shortcut",
        command = "mkdir -p \"\$PREFIX/bin\" && cp /sdcard/Download/rish \"\$HOME/rish\" && cp /sdcard/Download/rish_shizuku.dex \"\$HOME/rish_shizuku.dex\" && chmod 700 \"\$HOME/rish\" && chmod 400 \"\$HOME/rish_shizuku.dex\" && printf '#!/data/data/com.termux/files/usr/bin/sh\\nexport RISH_APPLICATION_ID=com.termux\\nexec \"\$HOME/rish\" \"\$@\"\\n' > \"\$PREFIX/bin/s\" && chmod 755 \"\$PREFIX/bin/s\" && cp \"\$PREFIX/bin/s\" \"\$PREFIX/bin/rish\" && chmod 755 \"\$PREFIX/bin/rish\" && (grep -q RISH_APPLICATION_ID \"\$HOME/.bashrc\" 2>/dev/null || echo 'export RISH_APPLICATION_ID=com.termux' >> \"\$HOME/.bashrc\") && s -c 'id'",
        note = "Installs global 'rish' and 1-letter 's' commands on PATH with RISH_APPLICATION_ID built in—no manual export or \$HOME path needed again. Tap Allow always on the Shizuku prompt.",
    ),
    GuideCommand(
        id = "termux_interactive_rish",
        title = "3. Test quick prefix (anytime after setup)",
        command = "s -c 'pm trim-caches 2G'",
        note = "Or simply type 'rish' alone to open an interactive Shizuku shell, then paste raw AppGuard commands.",
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupGuideCard(
    optimizerSupport: OptimizerSupportStatus?,
    commandPrefixMode: CommandPrefixMode = CommandPrefixMode.RISH,
    onCommandPrefixModeChange: (CommandPrefixMode) -> Unit = {},
    onFeedbackMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val diag = LocalDiagnosticColors.current
    val shizukuInstalled = optimizerSupport?.isShizukuInstalled == true
    val termuxInstalled = optimizerSupport?.isTermuxInstalled == true
    val allToolsReady = shizukuInstalled && termuxInstalled
    val missingCount = (if (!shizukuInstalled) 1 else 0) + (if (!termuxInstalled) 1 else 0)

    var expanded by rememberSaveable { mutableStateOf(!allToolsReady) }
    val cannotOpenMsg = stringResource(R.string.cannot_open_link)

    fun copyCommand(label: String, command: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, command))
        onFeedbackMessage("Command copied to clipboard.")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_setup_guide_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (allToolsReady) MaterialTheme.colorScheme.outlineVariant
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Collapsible Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("setup_guide_toggle_row"),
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
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.setup_guide_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (allToolsReady) diag.stableContainer else diag.watchContainer,
                        ) {
                            Text(
                                text = if (allToolsReady) "Tools ready" else "$missingCount needed",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (allToolsReady) diag.onStableContainer else diag.onWatchContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.setup_guide_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse setup guide" else "Expand setup guide",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Step 1: How to use AppGuard
                    GuideSectionHeader(
                        icon = Icons.Rounded.CheckCircle,
                        title = "How to Use AppGuard",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GuideBullet("Tap Scan Device Now to check installed apps, home launchers, RAM, and storage stability.")
                        GuideBullet("Open any flagged app to verify Trusted Sources or launch the AI Troubleshooter.")
                        GuideBullet("Copy Shizuku optimization commands from recommendations or app details to run without root.")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Step 2: Enable Developer Options
                    GuideSectionHeader(
                        icon = Icons.Rounded.DeveloperMode,
                        title = "Enable Developer Mode",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GuideBullet("Open Settings → About phone (or About tablet).")
                        GuideBullet("Tap Build number 7 times until you see \"You are now a developer!\".")
                        GuideBullet("Open Developer options and turn on Wireless debugging (Android 11+). On Android 10 or older, enable USB debugging.")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_DEVICE_INFO_SETTINGS)) {
                                    onFeedbackMessage("Unable to open About phone settings.")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("guide_open_about_phone_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("About Phone", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                if (!ExternalActions.openSettingsScreen(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) {
                                    onFeedbackMessage("Tap Build number 7 times in About phone first.")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("guide_open_dev_options_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeveloperMode,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dev Options", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Step 3: Install Shizuku & Termux (F-Droid)
                    GuideSectionHeader(
                        icon = Icons.Rounded.Download,
                        title = "Install Shizuku & Termux (No Root)",
                    )
                    Text(
                        text = "To optimize apps without root, install Shizuku and a terminal app like Termux that supports Shizuku app pairing. Download both from F-Droid for the most up-to-date releases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ReasonTagChip(
                            text = if (shizukuInstalled) {
                                "Shizuku: ${optimizerSupport?.shizukuVersion?.let { "v$it" } ?: "Installed"}"
                            } else {
                                "Shizuku: Not installed"
                            },
                            accent = if (shizukuInstalled) diag.stable else diag.watch,
                        )
                        ReasonTagChip(
                            text = if (termuxInstalled) {
                                "Termux: ${optimizerSupport?.termuxVersion?.let { "v$it" } ?: "Installed"}"
                            } else {
                                "Termux: Not installed"
                            },
                            accent = if (termuxInstalled) diag.stable else diag.watch,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (shizukuInstalled) {
                                    if (!ExternalActions.launchApp(context, SHIZUKU_PACKAGE)) {
                                        onFeedbackMessage(cannotOpenMsg)
                                    }
                                } else {
                                    val result = ExternalActions.openFdroidUrl(context, SHIZUKU_FDROID_URL)
                                    onFeedbackMessage(
                                        if (result == ExternalActionResult.FAILED) cannotOpenMsg
                                        else "Opened Shizuku on F-Droid (IzzyOnDroid).",
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("guide_shizuku_button"),
                        ) {
                            Icon(
                                imageVector = if (shizukuInstalled) Icons.Rounded.OpenInNew else Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (shizukuInstalled) "Open Shizuku" else "Get Shizuku",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (termuxInstalled) {
                                    if (!ExternalActions.launchApp(context, TERMUX_PACKAGE)) {
                                        onFeedbackMessage(cannotOpenMsg)
                                    }
                                } else {
                                    val result = ExternalActions.openFdroidUrl(context, TERMUX_FDROID_URL)
                                    onFeedbackMessage(
                                        if (result == ExternalActionResult.FAILED) cannotOpenMsg
                                        else "Opened Termux on F-Droid.",
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("guide_termux_button"),
                        ) {
                            Icon(
                                imageVector = if (termuxInstalled) Icons.Rounded.OpenInNew else Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (termuxInstalled) "Open Termux" else "Get Termux",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Step 4: Wireless Debugging & Shizuku Start Commands
                    GuideSectionHeader(
                        icon = Icons.Rounded.WifiTethering,
                        title = "Prepare Wireless Debugging & Shizuku",
                    )
                    Text(
                        text = "Connect to Wi-Fi, open Developer options → Wireless debugging, and keep the pairing screen open. You can pair straight inside Shizuku or run these commands in Termux:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WIRELESS_PREP_COMMANDS.forEach { cmd ->
                            GuideCommandRow(
                                item = cmd,
                                onCopy = { copyCommand(cmd.title, cmd.command) },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Step 5: Pair Termux with Shizuku (rish)
                    GuideSectionHeader(
                        icon = Icons.Rounded.Terminal,
                        title = "Easy 'rish' & 's' Prefix in Termux",
                    )
                    Text(
                        text = "Avoid typing long \$HOME/rish paths every time: run the one-paste installer below once, or pick a Copy Prefix below so AppGuard wraps copied commands automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TERMUX_RISH_COMMANDS.forEach { cmd ->
                            GuideCommandRow(
                                item = cmd,
                                onCopy = { copyCommand(cmd.title, cmd.command) },
                            )
                        }
                    }

                    // Built-in Copy Prefix Mode Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "AppGuard Copy Prefix (applied to all command copy buttons):",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CommandPrefixMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = commandPrefixMode == mode,
                                    onClick = { onCommandPrefixModeChange(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("guide_prefix_chip_${mode.name.lowercase()}"),
                                )
                            }
                        }
                        Text(
                            text = "Copied example: ${commandPrefixMode.example}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSectionHeader(
    icon: ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun GuideBullet(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GuideCommandRow(
    item: GuideCommand,
    onCopy: () -> Unit,
) {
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
                    text = item.command,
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
                onClick = onCopy,
                modifier = Modifier.testTag("guide_copy_${item.id}_button"),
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
