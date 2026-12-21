package com.example.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.example.data.model.AppDiagnostic
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun formatDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Unknown"
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))
    }

    fun formatDate(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Unknown"
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMillis))
    }

    fun formatRelativeAge(days: Int): String {
        return when {
            days <= 0 -> "Today"
            days == 1 -> "1 day ago"
            days < 30 -> "$days days ago"
            days < 365 -> "${days / 30} mo ago"
            else -> {
                val years = days / 365
                val months = (days % 365) / 30
                if (months > 0) "${years}y ${months}m ago" else "${years}y ago"
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

enum class ExternalActionResult {
    OPENED_STORE,
    OPENED_BROWSER_FALLBACK,
    FAILED,
}

object ExternalActions {
    fun openPlayStoreUpdate(context: Context, packageName: String): ExternalActionResult {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(marketIntent)
            ExternalActionResult.OPENED_STORE
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(webIntent)
                ExternalActionResult.OPENED_BROWSER_FALLBACK
            } catch (_: ActivityNotFoundException) {
                ExternalActionResult.FAILED
            }
        }
    }

    fun searchLiteAlternativeInStore(context: Context, appName: String): ExternalActionResult {
        val query = Uri.encode("$appName lite")
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://search?q=$query&c=apps"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(marketIntent)
            ExternalActionResult.OPENED_STORE
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/search?q=$query&c=apps"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(webIntent)
                ExternalActionResult.OPENED_BROWSER_FALLBACK
            } catch (_: ActivityNotFoundException) {
                ExternalActionResult.FAILED
            }
        }
    }

    fun openTrustedSource(
        context: Context,
        marketUri: String?,
        webUrl: String,
    ): ExternalActionResult {
        if (!marketUri.isNullOrBlank()) {
            val nativeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(marketUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedNative = runCatching {
                context.startActivity(nativeIntent)
                true
            }.getOrDefault(false)
            if (openedNative) return ExternalActionResult.OPENED_STORE
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            if (marketUri.isNullOrBlank()) ExternalActionResult.OPENED_STORE else ExternalActionResult.OPENED_BROWSER_FALLBACK
        }.getOrDefault(ExternalActionResult.FAILED)
    }

    fun openFdroidUrl(context: Context, webUrl: String): ExternalActionResult {
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            ExternalActionResult.OPENED_BROWSER_FALLBACK
        }.getOrDefault(ExternalActionResult.FAILED)
    }

    fun openSystemAppSettings(context: Context, packageName: String): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openSettingsScreen(context: Context, action: String): Boolean {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                true
            }.getOrDefault(false)
        }
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareCompatibilityReport(context: Context, app: AppDiagnostic, deviceSdk: Int) {
        val report = buildString {
            appendLine("AppGuard Compatibility Report")
            appendLine("App: ${app.appName} (${app.packageName})")
            appendLine("Installed Version: ${app.versionName} (code ${app.versionCode})")
            appendLine("Health Score: ${app.healthScore}/100 (${app.riskLevel.label})")
            appendLine("Verdict: ${app.verdictTitle}")
            appendLine("Target API: ${app.targetSdk} vs Device API $deviceSdk")
            appendLine("Last Updated: ${Formatters.formatDate(app.lastUpdateTime)} (${app.daysSinceUpdate}d ago)")
            appendLine("Install Source: ${app.installerLabel}")
            appendLine("Active Stability Issues: ${app.activeIncidentCount}")
            appendLine()
            appendLine("Checks:")
            app.checks.forEach { check ->
                appendLine("- [${check.status.name}] ${check.title}: ${check.value} — ${check.detail}")
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Compatibility report for ${app.appName}")
            putExtra(Intent.EXTRA_TEXT, report)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Share report").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}
