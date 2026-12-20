package com.example.data.scanner

import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.CheckStatus
import com.example.data.model.CompatibilityCheck
import com.example.data.model.IssueSeverity
import com.example.data.model.RawInstalledApp
import com.example.data.model.RiskLevel
import java.util.concurrent.TimeUnit

object CompatibilityEvaluator {

    private val legacySensitivePermissions = mapOf(
        "android.permission.READ_EXTERNAL_STORAGE" to "Legacy Storage Read",
        "android.permission.WRITE_EXTERNAL_STORAGE" to "Legacy Storage Write",
        "android.permission.ACCESS_BACKGROUND_LOCATION" to "Background Location",
        "android.permission.SYSTEM_ALERT_WINDOW" to "Screen Overlay",
        "android.permission.READ_PHONE_STATE" to "Phone State",
    )

    private val verifiedStoreInstallers = mapOf(
        "com.android.vending" to "Google Play",
        "com.google.android.feedback" to "Google Play",
        "com.amazon.venezuela" to "Amazon Appstore",
        "com.sec.android.app.samsungapps" to "Galaxy Store",
        "com.huawei.appmarket" to "AppGallery",
    )

    fun evaluate(
        raw: RawInstalledApp,
        deviceSdk: Int,
        stalenessThresholdDays: Int,
        incidents: List<StabilityIncidentEntity>,
        isMuted: Boolean,
        isLiteProfile: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
    ): AppDiagnostic {
        val elapsedMillis = (nowMillis - raw.lastUpdateTime).coerceAtLeast(0L)
        val daysSinceUpdate = if (raw.lastUpdateTime > 0L) {
            TimeUnit.MILLISECONDS.toDays(elapsedMillis).toInt()
        } else {
            0
        }

        val checks = mutableListOf<CompatibilityCheck>()
        val reasonTags = mutableListOf<String>()
        var score = 100

        // 1. Target SDK Compatibility vs Device OS
        val sdkGap = (deviceSdk - raw.targetSdk).coerceAtLeast(0)
        when {
            raw.targetSdk <= 0 -> {
                checks += CompatibilityCheck(
                    id = "target_sdk",
                    title = "Android API Target",
                    value = "Unknown",
                    detail = "Package metadata did not expose a target SDK version.",
                    status = CheckStatus.INFO,
                )
            }
            sdkGap >= 6 -> {
                score -= 38
                reasonTags += "API ${raw.targetSdk} (-$sdkGap behind)"
                checks += CompatibilityCheck(
                    id = "target_sdk",
                    title = "Android API Target",
                    value = "API ${raw.targetSdk}",
                    detail = "Targets $sdkGap Android versions behind this device (API $deviceSdk). High risk of permission, background, and UI instability.",
                    status = CheckStatus.FAIL,
                )
            }
            sdkGap >= 4 -> {
                score -= 24
                reasonTags += "API ${raw.targetSdk} (-$sdkGap behind)"
                checks += CompatibilityCheck(
                    id = "target_sdk",
                    title = "Android API Target",
                    value = "API ${raw.targetSdk}",
                    detail = "Targets $sdkGap Android releases behind API $deviceSdk. Update recommended for full OS compatibility.",
                    status = CheckStatus.FAIL,
                )
            }
            sdkGap >= 2 -> {
                score -= 12
                reasonTags += "API ${raw.targetSdk} (-$sdkGap)"
                checks += CompatibilityCheck(
                    id = "target_sdk",
                    title = "Android API Target",
                    value = "API ${raw.targetSdk}",
                    detail = "Slightly behind device API $deviceSdk. Newer updates typically improve performance and power handling.",
                    status = CheckStatus.WARN,
                )
            }
            else -> {
                checks += CompatibilityCheck(
                    id = "target_sdk",
                    title = "Android API Target",
                    value = "API ${raw.targetSdk}",
                    detail = "Aligned with your current Android platform (API $deviceSdk).",
                    status = CheckStatus.PASS,
                )
            }
        }

        // 2. Maintenance Freshness / Update Staleness
        val criticalStaleDays = stalenessThresholdDays * 2
        val halfThresholdDays = (stalenessThresholdDays / 2).coerceAtLeast(30)
        when {
            daysSinceUpdate >= criticalStaleDays -> {
                score -= 22
                reasonTags += "${daysSinceUpdate}d stale"
                checks += CompatibilityCheck(
                    id = "freshness",
                    title = "Update Freshness",
                    value = "${daysSinceUpdate}d ago",
                    detail = "Not updated for over ${criticalStaleDays} days. Check for security and stability fixes.",
                    status = CheckStatus.FAIL,
                )
            }
            daysSinceUpdate >= stalenessThresholdDays -> {
                score -= 12
                reasonTags += "${daysSinceUpdate}d stale"
                checks += CompatibilityCheck(
                    id = "freshness",
                    title = "Update Freshness",
                    value = "${daysSinceUpdate}d ago",
                    detail = "Older than your ${stalenessThresholdDays}-day threshold. An updated release may resolve minor bugs.",
                    status = CheckStatus.WARN,
                )
            }
            daysSinceUpdate >= halfThresholdDays -> {
                score -= 4
                checks += CompatibilityCheck(
                    id = "freshness",
                    title = "Update Freshness",
                    value = "${daysSinceUpdate}d ago",
                    detail = "Approaching your update review window ($stalenessThresholdDays days).",
                    status = CheckStatus.INFO,
                )
            }
            else -> {
                checks += CompatibilityCheck(
                    id = "freshness",
                    title = "Update Freshness",
                    value = if (daysSinceUpdate == 0) "Today" else "${daysSinceUpdate}d ago",
                    detail = "Recently updated and within your ${stalenessThresholdDays}-day window.",
                    status = CheckStatus.PASS,
                )
            }
        }

        // 3. Logged Stability Incidents
        val activeIncidents = incidents.filter { !it.isResolved }
        val currentVersionIncidents = activeIncidents.filter { it.versionCodeAtLog >= raw.versionCode }
        val olderVersionIncidents = activeIncidents.filter { it.versionCodeAtLog < raw.versionCode }
        val updatedSinceLastIssue = activeIncidents.isNotEmpty() && olderVersionIncidents.isNotEmpty() && currentVersionIncidents.isEmpty()

        var hasCriticalCurrentIncident = false
        if (currentVersionIncidents.isNotEmpty()) {
            val rawPenalty = currentVersionIncidents.sumOf { incident ->
                val sev = runCatching { IssueSeverity.valueOf(incident.severity) }.getOrDefault(IssueSeverity.MEDIUM)
                if (sev == IssueSeverity.CRITICAL) hasCriticalCurrentIncident = true
                sev.penalty
            }
            val cappedPenalty = rawPenalty.coerceAtMost(55)
            score -= cappedPenalty
            val count = currentVersionIncidents.size
            reasonTags += if (count == 1) "1 logged issue" else "$count logged issues"
            checks += CompatibilityCheck(
                id = "stability",
                title = "Stability Incidents",
                value = "$count active",
                detail = "Unresolved crash or performance issue(s) reported on installed version ${raw.versionName}.",
                status = CheckStatus.FAIL,
            )
        } else if (updatedSinceLastIssue) {
            score -= 4
            reasonTags += "Updated since issue"
            checks += CompatibilityCheck(
                id = "stability",
                title = "Stability Incidents",
                value = "${olderVersionIncidents.size} prior",
                detail = "This app has updated since your last logged issue. Verify stability and resolve old entries if fixed.",
                status = CheckStatus.INFO,
            )
        } else {
            checks += CompatibilityCheck(
                id = "stability",
                title = "Stability Incidents",
                value = "None active",
                detail = "No unresolved performance or crash reports logged for this app.",
                status = CheckStatus.PASS,
            )
        }

        // 4. Install Source Verification
        val knownStoreLabel = raw.installerPackageName?.let { verifiedStoreInstallers[it] }
        val installerLabel = when {
            knownStoreLabel != null -> knownStoreLabel
            raw.isSystemApp && !raw.isUpdatedSystemApp -> "System Image"
            raw.installerPackageName != null -> raw.installerPackageName
            else -> "Direct / Unknown"
        }
        val isStoreVerified = knownStoreLabel != null || (raw.isSystemApp && !raw.isUpdatedSystemApp)
        if (isStoreVerified) {
            checks += CompatibilityCheck(
                id = "source",
                title = "Install Source",
                value = installerLabel,
                detail = "Installed from a recognized system image or app store channel.",
                status = CheckStatus.PASS,
            )
        } else {
            score -= 10
            reasonTags += "Unverified source"
            checks += CompatibilityCheck(
                id = "source",
                title = "Install Source",
                value = installerLabel,
                detail = "Not linked to a standard store installer; background auto-updates may not apply.",
                status = CheckStatus.WARN,
            )
        }

        // 5. Legacy Permissions & OS Compatibility
        val flaggedPermissions = raw.requestedPermissions.mapNotNull { perm ->
            val label = legacySensitivePermissions[perm] ?: return@mapNotNull null
            val isLegacyStorageRisk = perm.contains("EXTERNAL_STORAGE") && deviceSdk >= 33 && raw.targetSdk < 33
            val isOtherHighRisk = !perm.contains("EXTERNAL_STORAGE")
            if (isLegacyStorageRisk || isOtherHighRisk) "$label ($perm)" else null
        }.distinct()

        val hasLegacyStorageMismatch = raw.requestedPermissions.any {
            it == "android.permission.READ_EXTERNAL_STORAGE" || it == "android.permission.WRITE_EXTERNAL_STORAGE"
        } && deviceSdk >= 33 && raw.targetSdk < 33

        if (hasLegacyStorageMismatch) {
            score -= 6
            reasonTags += "Legacy storage"
            checks += CompatibilityCheck(
                id = "permissions",
                title = "Permission Model",
                value = "${raw.requestedPermissions.size} declared",
                detail = "Requests legacy external storage permissions on Android 13+, which can cause media/file access glitches.",
                status = CheckStatus.WARN,
            )
        } else {
            checks += CompatibilityCheck(
                id = "permissions",
                title = "Permission Model",
                value = "${raw.requestedPermissions.size} declared",
                detail = if (flaggedPermissions.isEmpty()) {
                    "No legacy storage permission mismatches detected."
                } else {
                    "Uses ${flaggedPermissions.size} sensitive permission(s); keep updated for latest privacy & runtime fixes."
                },
                status = if (flaggedPermissions.isEmpty()) CheckStatus.PASS else CheckStatus.INFO,
            )
        }

        // 6. Locked / Older OS Minimum SDK Squeeze Check
        val isAtMinSdkLimit = raw.minSdk > 0 && raw.minSdk >= deviceSdk && !raw.isSystemApp
        val minSdkHeadroom = if (raw.minSdk > 0) deviceSdk - raw.minSdk else 99
        when {
            isAtMinSdkLimit -> {
                score -= 16
                reasonTags += "OS update limit"
                checks += CompatibilityCheck(
                    id = "min_sdk_cutoff",
                    title = "Update Cutoff Risk",
                    value = "Min API ${raw.minSdk}",
                    detail = "This app already requires your exact Android version (API $deviceSdk). Future updates may drop support for this device.",
                    status = CheckStatus.WARN,
                )
            }
            deviceSdk <= 30 && minSdkHeadroom == 1 && !raw.isSystemApp -> {
                score -= 6
                reasonTags += "Near OS cutoff"
                checks += CompatibilityCheck(
                    id = "min_sdk_cutoff",
                    title = "Update Cutoff Risk",
                    value = "1 API margin",
                    detail = "Only 1 Android version above this app's minimum (API ${raw.minSdk}). Keep the current working version backed up via Play.",
                    status = CheckStatus.INFO,
                )
            }
            deviceSdk <= 30 && (raw.targetSdk - deviceSdk) >= 4 && !raw.isSystemApp -> {
                score -= 4
                checks += CompatibilityCheck(
                    id = "min_sdk_cutoff",
                    title = "Legacy OS Fit",
                    value = "Target API ${raw.targetSdk}",
                    detail = "Built primarily for newer Android releases while running on API $deviceSdk. Watch for slower startup or layout quirks.",
                    status = CheckStatus.INFO,
                )
            }
            else -> {
                checks += CompatibilityCheck(
                    id = "min_sdk_cutoff",
                    title = "Update Cutoff Risk",
                    value = if (raw.minSdk > 0) "Min API ${raw.minSdk}" else "Safe",
                    detail = "Comfortable compatibility margin on Android API $deviceSdk.",
                    status = CheckStatus.PASS,
                )
            }
        }

        // 7. Native Libraries & Footprint (tighter threshold for Android Go / Lite devices)
        val sizeMb = raw.apkSizeBytes / (1024.0 * 1024.0)
        val heavyThresholdMb = if (isLiteProfile) 120.0 else 250.0
        val isHeavyForLowRam = isLiteProfile && sizeMb > heavyThresholdMb && !raw.isSystemApp
        val splitSummary = if (raw.splitCount > 0) " · ${raw.splitCount} splits" else ""
        val nativeNote = if (raw.hasNativeLibs) "Native libraries present." else "Pure bytecode / DEX."
        if (isHeavyForLowRam) {
            score -= 8
            reasonTags += "Heavy for Lite/Go"
        }
        checks += CompatibilityCheck(
            id = "footprint",
            title = if (isLiteProfile) "Lite / Go Footprint" else "Package Footprint",
            value = String.format("%.1f MB%s", sizeMb, splitSummary),
            detail = when {
                isHeavyForLowRam -> "Large app for a low-RAM / Android Go device ($nativeNote). Consider a Lite or web alternative to prevent freezes."
                sizeMb > 250.0 -> "Large install footprint ($nativeNote). Newer updates often trim unused assets and ABIs."
                else -> "Normal install footprint. $nativeNote"
            },
            status = when {
                isHeavyForLowRam -> CheckStatus.WARN
                sizeMb > 250.0 -> CheckStatus.INFO
                else -> CheckStatus.PASS
            },
        )

        val clampedScore = score.coerceIn(0, 100)
        val riskLevel = when {
            hasCriticalCurrentIncident || clampedScore < 55 -> RiskLevel.CRITICAL
            clampedScore < 80 -> RiskLevel.WATCH
            else -> RiskLevel.STABLE
        }

        val verdictTitle = when (riskLevel) {
            RiskLevel.CRITICAL -> "Update Strongly Recommended"
            RiskLevel.WATCH -> "Check for Update Soon"
            RiskLevel.STABLE -> "Compatible & Current"
        }

        return AppDiagnostic(
            packageName = raw.packageName,
            appName = raw.appName,
            versionName = raw.versionName,
            versionCode = raw.versionCode,
            targetSdk = raw.targetSdk,
            minSdk = raw.minSdk,
            compileSdk = raw.compileSdk,
            firstInstallTime = raw.firstInstallTime,
            lastUpdateTime = raw.lastUpdateTime,
            daysSinceUpdate = daysSinceUpdate,
            isSystemApp = raw.isSystemApp,
            isLaunchable = raw.isLaunchable,
            installerLabel = installerLabel,
            installerPackageName = raw.installerPackageName,
            isStoreVerified = isStoreVerified,
            apkSizeBytes = raw.apkSizeBytes,
            splitCount = raw.splitCount,
            hasNativeLibs = raw.hasNativeLibs,
            categoryLabel = raw.categoryLabel,
            requestedPermissions = raw.requestedPermissions,
            flaggedPermissions = flaggedPermissions,
            healthScore = clampedScore,
            riskLevel = riskLevel,
            verdictTitle = verdictTitle,
            reasonTags = reasonTags.ifEmpty { listOf("Up to date") },
            checks = checks,
            activeIncidentCount = activeIncidents.size,
            currentVersionIncidentCount = currentVersionIncidents.size,
            updatedSinceLastIssue = updatedSinceLastIssue,
            isMuted = isMuted,
            isAtMinSdkLimit = isAtMinSdkLimit,
            isHeavyForLowRam = isHeavyForLowRam,
        )
    }
}
