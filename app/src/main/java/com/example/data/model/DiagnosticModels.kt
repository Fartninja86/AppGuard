package com.example.data.model

import androidx.compose.runtime.Immutable

enum class RiskLevel(val label: String, val sortRank: Int) {
    CRITICAL("Critical", 0),
    WATCH("Watch", 1),
    STABLE("Stable", 2),
}

enum class CheckStatus {
    PASS,
    WARN,
    FAIL,
    INFO,
}

enum class SymptomType(val label: String) {
    CRASH("App Crash"),
    FREEZE_ANR("Freeze / ANR"),
    SLOW_LAUNCH("Slow Startup"),
    BATTERY_DRAIN("Battery Drain"),
    UI_GLITCH("Display Glitch"),
    CONNECTIVITY("Network / Sync"),
}

enum class IssueSeverity(val label: String, val penalty: Int, val sortRank: Int) {
    CRITICAL("Critical", 30, 0),
    HIGH("High", 20, 1),
    MEDIUM("Medium", 12, 2),
    LOW("Low", 6, 3),
}

enum class AppSortOrder(val label: String) {
    RISK("Risk Score"),
    STALE("Oldest Update"),
    TARGET_SDK("Target API"),
    NAME("Name"),
    SIZE("Size"),
}

enum class AppFilter(val label: String) {
    ALL("All"),
    CRITICAL("Critical"),
    WATCH("Watch"),
    STABLE("Stable"),
    WITH_ISSUES("With Issues"),
    USER_APPS("User Apps"),
    SYSTEM_APPS("System"),
}

enum class IssueFilter(val label: String) {
    ACTIVE("Active"),
    RESOLVED("Resolved"),
    ALL("All"),
}

@Immutable
data class CompatibilityCheck(
    val id: String,
    val title: String,
    val value: String,
    val detail: String,
    val status: CheckStatus,
)

@Immutable
data class RawInstalledApp(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val compileSdk: Int?,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val isSystemApp: Boolean,
    val isUpdatedSystemApp: Boolean,
    val isLaunchable: Boolean,
    val installerPackageName: String?,
    val apkSizeBytes: Long,
    val splitCount: Int,
    val hasNativeLibs: Boolean,
    val requestedPermissions: List<String>,
    val categoryLabel: String,
)

@Immutable
data class AppDiagnostic(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val compileSdk: Int?,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val daysSinceUpdate: Int,
    val isSystemApp: Boolean,
    val isLaunchable: Boolean,
    val installerLabel: String,
    val installerPackageName: String?,
    val isStoreVerified: Boolean,
    val apkSizeBytes: Long,
    val splitCount: Int,
    val hasNativeLibs: Boolean,
    val categoryLabel: String,
    val requestedPermissions: List<String>,
    val flaggedPermissions: List<String>,
    val healthScore: Int,
    val riskLevel: RiskLevel,
    val verdictTitle: String,
    val reasonTags: List<String>,
    val checks: List<CompatibilityCheck>,
    val activeIncidentCount: Int,
    val currentVersionIncidentCount: Int,
    val updatedSinceLastIssue: Boolean,
    val isMuted: Boolean,
    val isAtMinSdkLimit: Boolean = false,
    val isHeavyForLowRam: Boolean = false,
)

@Immutable
data class CoreComponentStatus(
    val packageName: String,
    val displayName: String,
    val isInstalled: Boolean,
    val versionName: String,
    val targetSdk: Int?,
    val daysSinceUpdate: Int?,
    val status: CheckStatus,
)

@Immutable
data class DeviceBaseline(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String,
    val primaryAbis: List<String>,
    val availableMemoryMb: Long,
    val totalMemoryMb: Long,
    val isLowRamDevice: Boolean,
    val isLegacyOs: Boolean = false,
    val isLiteProfile: Boolean = false,
    val coreComponents: List<CoreComponentStatus>,
)

@Immutable
data class OwnExitEvent(
    val timestamp: Long,
    val reasonLabel: String,
    val importanceLabel: String,
    val description: String,
)

@Immutable
data class OptimizerSupportStatus(
    val isShizukuInstalled: Boolean,
    val shizukuVersion: String?,
    val isTermuxInstalled: Boolean,
    val termuxVersion: String?,
    val supportsArtCompile: Boolean,
    val ownCacheSizeBytes: Long,
)

@Immutable
data class LauncherDiagnostic(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val daysSinceUpdate: Int,
    val isDefaultLauncher: Boolean,
    val isSystemApp: Boolean,
    val apkSizeBytes: Long,
    val status: CheckStatus,
    val healthScore: Int,
    val issues: List<String>,
)

enum class SystemActionType {
    OPEN_HOME_SETTINGS,
    OPEN_APP_DETAILS,
    OPEN_PLAY_STORE,
    OPEN_STORAGE_SETTINGS,
    OPEN_DISPLAY_SETTINGS,
    OPEN_BATTERY_SETTINGS,
    OPEN_DEV_OPTIONS,
    COPY_COMMAND,
    AI_TROUBLESHOOT,
}

@Immutable
data class SystemStabilityRecommendation(
    val id: String,
    val title: String,
    val detail: String,
    val category: String,
    val priority: RiskLevel,
    val actionType: SystemActionType,
    val actionTarget: String,
    val actionLabel: String,
)

@Immutable
data class SystemStabilityReport(
    val deviceId: String,
    val defaultLauncherPackage: String?,
    val defaultLauncherName: String,
    val installedLaunchers: List<LauncherDiagnostic>,
    val isMemoryPressureHigh: Boolean,
    val availableMemoryPercent: Int,
    val isLowStorage: Boolean,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val windowAnimationScale: Float?,
    val transitionAnimationScale: Float?,
    val animatorDurationScale: Float?,
    val securityPatchAgeMonths: Int?,
    val overallSystemScore: Int,
    val issuesSummary: List<String>,
    val recommendations: List<SystemStabilityRecommendation>,
)

@Immutable
data class LibraryUpdateCandidate(
    val packageName: String,
    val appName: String,
    val installedVersionName: String,
    val installedVersionCode: Long,
    val sourceName: String,
    val availableVersionLabel: String,
    val hasConfirmedNewerBuild: Boolean,
    val storeUrl: String,
    val marketUri: String?,
    val summaryNote: String,
    val checkedAt: Long,
)

@Immutable
data class LibraryCheckSummary(
    val playLibraryCount: Int = 0,
    val totalCheckedCount: Int = 0,
    val isChecking: Boolean = false,
    val lastCheckedAt: Long? = null,
    val candidates: List<LibraryUpdateCandidate> = emptyList(),
)
