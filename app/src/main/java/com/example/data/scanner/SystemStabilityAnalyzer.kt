package com.example.data.scanner

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.CheckStatus
import com.example.data.model.DeviceBaseline
import com.example.data.model.LauncherDiagnostic
import com.example.data.model.OptimizerSupportStatus
import com.example.data.model.RiskLevel
import com.example.data.model.SystemActionType
import com.example.data.model.SystemStabilityRecommendation
import com.example.data.model.SystemStabilityReport
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

object SystemStabilityAnalyzer {

    fun buildDeviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val raw = "${Build.MANUFACTURER}|${Build.MODEL}|${Build.DEVICE}|${Build.BOARD}|$androidId"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.take(10).joinToString("") { "%02x".format(it) }
        return "dev_$hex"
    }

    fun readStorageStats(): Pair<Long, Long> {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeMb = stat.availableBytes / (1024L * 1024L)
            val totalMb = stat.totalBytes / (1024L * 1024L)
            freeMb to totalMb
        }.getOrDefault(0L to 0L)
    }

    fun readAnimationScale(context: Context, key: String): Float? {
        return runCatching {
            Settings.Global.getFloat(context.contentResolver, key)
        }.getOrNull()
    }

    fun estimatePatchAgeMonths(securityPatch: String): Int? {
        if (securityPatch.isBlank() || securityPatch == "Unknown") return null
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val patchDate = sdf.parse(securityPatch) ?: return null
            val diffDays = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - patchDate.time).coerceAtLeast(0L))
            (diffDays / 30L).toInt()
        }.getOrNull()
    }

    fun analyze(
        context: Context,
        baseline: DeviceBaseline,
        launchers: List<LauncherDiagnostic>,
        defaultLauncherPkg: String?,
        apps: List<AppDiagnostic>,
        incidents: List<StabilityIncidentEntity>,
        optimizerSupport: OptimizerSupportStatus?,
        stalenessThresholdDays: Int,
    ): SystemStabilityReport {
        val (freeStorageMb, totalStorageMb) = readStorageStats()
        val freeStoragePct = if (totalStorageMb > 0L) ((freeStorageMb * 100L) / totalStorageMb).toInt() else 100
        val isLowStorage = totalStorageMb > 0L && (freeStorageMb < 1_536L || freeStoragePct < 10)

        val availMemPct = if (baseline.totalMemoryMb > 0L) {
            ((baseline.availableMemoryMb * 100L) / baseline.totalMemoryMb).toInt()
        } else {
            100
        }
        val isMemoryPressureHigh = baseline.totalMemoryMb > 0L && (availMemPct < 18 || baseline.availableMemoryMb < 512L)

        val winScale = readAnimationScale(context, Settings.Global.WINDOW_ANIMATION_SCALE)
        val transScale = readAnimationScale(context, Settings.Global.TRANSITION_ANIMATION_SCALE)
        val animScale = readAnimationScale(context, Settings.Global.ANIMATOR_DURATION_SCALE)
        val patchAgeMonths = estimatePatchAgeMonths(baseline.securityPatch)

        val defaultLauncher = launchers.firstOrNull { it.isDefaultLauncher }
            ?: launchers.firstOrNull { it.packageName == defaultLauncherPkg }
        val defaultLauncherName = when {
            defaultLauncher != null -> defaultLauncher.appName
            !defaultLauncherPkg.isNullOrBlank() && defaultLauncherPkg != "android" -> defaultLauncherPkg
            else -> "No Default Set"
        }

        val recommendations = mutableListOf<SystemStabilityRecommendation>()
        val issuesSummary = mutableListOf<String>()
        var systemScore = 100

        // 1. Home Launcher Checks
        if (defaultLauncherPkg.isNullOrBlank() || defaultLauncherPkg == "android") {
            systemScore -= 18
            issuesSummary += "No default home launcher set"
            recommendations += SystemStabilityRecommendation(
                id = "launcher_no_default",
                title = "Set a dedicated default Home Launcher",
                detail = "Android currently has no locked default launcher, which causes home-screen chooser delays and gesture resets.",
                category = "Launcher",
                priority = RiskLevel.CRITICAL,
                actionType = SystemActionType.OPEN_HOME_SETTINGS,
                actionTarget = "",
                actionLabel = "Home Settings",
            )
        } else if (defaultLauncher != null) {
            if (defaultLauncher.issues.isNotEmpty()) {
                val penalty = when (defaultLauncher.status) {
                    CheckStatus.FAIL -> 18
                    CheckStatus.WARN -> 10
                    else -> 4
                }
                systemScore -= penalty
                defaultLauncher.issues.take(2).forEach { issue ->
                    issuesSummary += "Launcher: $issue"
                }
            }

            val launcherIncidents = incidents.count { !it.isResolved && it.packageName == defaultLauncher.packageName }
            if (launcherIncidents > 0) {
                systemScore -= 12
                issuesSummary += "${defaultLauncher.appName} has $launcherIncidents active issue(s)"
                recommendations += SystemStabilityRecommendation(
                    id = "launcher_ai_fix",
                    title = "Troubleshoot ${defaultLauncher.appName} crashes/freezes",
                    detail = "Your home launcher has $launcherIncidents active incident(s). Build a device-specific workaround for ${baseline.manufacturer} ${baseline.model}.",
                    category = "Launcher",
                    priority = RiskLevel.CRITICAL,
                    actionType = SystemActionType.AI_TROUBLESHOOT,
                    actionTarget = defaultLauncher.packageName,
                    actionLabel = "AI Fix",
                )
            }

            if (defaultLauncher.targetSdk in 1 until (baseline.sdkInt - 2) || defaultLauncher.daysSinceUpdate >= stalenessThresholdDays) {
                recommendations += SystemStabilityRecommendation(
                    id = "launcher_update",
                    title = "Update ${defaultLauncher.appName} for smoother home screen",
                    detail = "Targets API ${defaultLauncher.targetSdk} and last updated ${defaultLauncher.daysSinceUpdate}d ago. Updating fixes gesture jank and RAM leaks.",
                    category = "Launcher",
                    priority = if (defaultLauncher.status == CheckStatus.FAIL) RiskLevel.CRITICAL else RiskLevel.WATCH,
                    actionType = SystemActionType.OPEN_PLAY_STORE,
                    actionTarget = defaultLauncher.packageName,
                    actionLabel = "Update",
                )
            }

            if (baseline.isLiteProfile && defaultLauncher.apkSizeBytes > 50L * 1024L * 1024L) {
                recommendations += SystemStabilityRecommendation(
                    id = "launcher_lite",
                    title = "Switch to a lightweight Home Launcher",
                    detail = "${defaultLauncher.appName} is heavy for a low-RAM / Lite device. A lean launcher reduces home-screen reloads and keeps foreground apps alive.",
                    category = "Launcher",
                    priority = RiskLevel.WATCH,
                    actionType = SystemActionType.OPEN_HOME_SETTINGS,
                    actionTarget = "",
                    actionLabel = "Choose Launcher",
                )
            }
        }

        if (launchers.size >= 3) {
            systemScore -= 4
            issuesSummary += "${launchers.size} home launchers installed"
            recommendations += SystemStabilityRecommendation(
                id = "launcher_competing",
                title = "Disable or remove unused home launchers (${launchers.size})",
                detail = "Multiple installed launchers can wake in the background and consume RAM or reset default gestures after OEM updates.",
                category = "Launcher",
                priority = RiskLevel.STABLE,
                actionType = SystemActionType.OPEN_HOME_SETTINGS,
                actionTarget = "",
                actionLabel = "Review",
            )
        }

        // 2. Storage Pressure
        if (isLowStorage) {
            systemScore -= if (freeStorageMb < 768L) 20 else 12
            issuesSummary += "Low internal storage (${freeStorageMb} MB free)"
            recommendations += SystemStabilityRecommendation(
                id = "storage_low",
                title = "Free up internal storage (${freeStorageMb} MB left)",
                detail = "Android slows down SQLite writes, drops app updates, and reloads the home launcher when free storage falls below 10% or 1.5 GB.",
                category = "Storage",
                priority = if (freeStorageMb < 768L) RiskLevel.CRITICAL else RiskLevel.WATCH,
                actionType = SystemActionType.OPEN_STORAGE_SETTINGS,
                actionTarget = "",
                actionLabel = "Storage",
            )
        }

        // 3. Memory Pressure
        if (isMemoryPressureHigh) {
            systemScore -= 14
            issuesSummary += "High RAM pressure (${availMemPct}% available)"
            recommendations += SystemStabilityRecommendation(
                id = "memory_pressure",
                title = "Reduce background RAM pressure (${availMemPct}% free)",
                detail = "Only ${baseline.availableMemoryMb} MB of ${baseline.totalMemoryMb} MB RAM is free. Review battery/background limits so your launcher and apps stop closing.",
                category = "Memory",
                priority = RiskLevel.WATCH,
                actionType = SystemActionType.OPEN_BATTERY_SETTINGS,
                actionTarget = "",
                actionLabel = "Battery",
            )
        }

        // 4. Core Runtime Components (WebView / Play Services / Play Store)
        val outdatedCore = baseline.coreComponents.filter { it.isInstalled && it.status == CheckStatus.FAIL }
        if (outdatedCore.isNotEmpty()) {
            systemScore -= (outdatedCore.size * 8).coerceAtMost(20)
            outdatedCore.forEach { core ->
                issuesSummary += "Outdated ${core.displayName}"
                recommendations += SystemStabilityRecommendation(
                    id = "core_${core.packageName}",
                    title = "Update ${core.displayName}",
                    detail = "Core system runtime is outdated (v${core.versionName}). Updating immediately prevents logins, crashes, and browser glitches across dozens of apps.",
                    category = "Core",
                    priority = RiskLevel.CRITICAL,
                    actionType = SystemActionType.OPEN_PLAY_STORE,
                    actionTarget = core.packageName,
                    actionLabel = "Update",
                )
            }
        }

        // 5. Security Patch Age
        if (patchAgeMonths != null && patchAgeMonths >= 6) {
            systemScore -= if (patchAgeMonths >= 18) 12 else 6
            issuesSummary += "Security patch ${patchAgeMonths}mo old"
        }

        // 6. Animation Scales & Responsiveness Tuning
        val highAnimScale = (winScale ?: 1f) >= 1f || (transScale ?: 1f) >= 1f || (animScale ?: 1f) >= 1f
        if (highAnimScale && (baseline.isLiteProfile || baseline.isLegacyOs || isMemoryPressureHigh)) {
            recommendations += SystemStabilityRecommendation(
                id = "anim_scale_tune",
                title = "Set animation scales to 0.5x for snappier response",
                detail = "Current window/transition/animator scales are ${formatScale(winScale)}/${formatScale(transScale)}/${formatScale(animScale)}. Lowering to 0.5x speeds up app switching and launcher transitions.",
                category = "Responsiveness",
                priority = RiskLevel.STABLE,
                actionType = SystemActionType.OPEN_DEV_OPTIONS,
                actionTarget = "",
                actionLabel = "Dev Options",
            )
        }

        // 7. Non-root ART Optimization via Shizuku
        if (optimizerSupport?.supportsArtCompile == true && defaultLauncher != null) {
            recommendations += SystemStabilityRecommendation(
                id = "art_compile_launcher",
                title = "Optimize launcher & runtime via Shizuku",
                detail = "Run Android's built-in ART background compiler through Shizuku to eliminate launch stutter across your launcher and apps—no root or ADB shell needed.",
                category = "Runtime",
                priority = RiskLevel.STABLE,
                actionType = SystemActionType.COPY_COMMAND,
                actionTarget = "cmd package compile -m speed-profile -f ${defaultLauncher.packageName} && cmd package bg-dexopt-job",
                actionLabel = "Copy Cmd",
            )
        }

        // 8. Critical Apps Impacting System Stability
        val criticalApps = apps.filter { !it.isMuted && it.riskLevel == RiskLevel.CRITICAL }
        if (criticalApps.isNotEmpty()) {
            systemScore -= (criticalApps.size * 3).coerceAtMost(15)
            issuesSummary += "${criticalApps.size} critical app update(s) pending"
        }

        val sortedRecs = recommendations.sortedWith(
            compareBy<SystemStabilityRecommendation> { it.priority.sortRank }.thenBy { it.category },
        )

        return SystemStabilityReport(
            deviceId = buildDeviceId(context),
            defaultLauncherPackage = defaultLauncherPkg,
            defaultLauncherName = defaultLauncherName,
            installedLaunchers = launchers,
            isMemoryPressureHigh = isMemoryPressureHigh,
            availableMemoryPercent = availMemPct,
            isLowStorage = isLowStorage,
            freeStorageMb = freeStorageMb,
            totalStorageMb = totalStorageMb,
            windowAnimationScale = winScale,
            transitionAnimationScale = transScale,
            animatorDurationScale = animScale,
            securityPatchAgeMonths = patchAgeMonths,
            overallSystemScore = systemScore.coerceIn(0, 100),
            issuesSummary = issuesSummary.distinct().take(15),
            recommendations = sortedRecs,
        )
    }

    private fun formatScale(scale: Float?): String {
        return scale?.let { String.format(Locale.US, "%.1fx", it) } ?: "?"
    }
}
