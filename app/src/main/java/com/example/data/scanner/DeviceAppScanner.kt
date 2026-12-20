package com.example.data.scanner

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.data.model.CheckStatus
import com.example.data.model.CoreComponentStatus
import com.example.data.model.DeviceBaseline
import com.example.data.model.LauncherDiagnostic
import com.example.data.model.OptimizerSupportStatus
import com.example.data.model.OwnExitEvent
import com.example.data.model.RawInstalledApp
import java.io.File
import java.util.concurrent.TimeUnit

class DeviceAppScanner(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    private val coreComponentPackages = listOf(
        "com.google.android.webview" to "Android System WebView",
        "com.google.android.gms" to "Google Play Services",
        "com.android.vending" to "Google Play Store",
        "com.android.chrome" to "Chrome Browser",
    )

    fun scanVisibleApps(includeSystemApps: Boolean): List<RawInstalledApp> {
        val launcherPackages = queryLauncherPackages()
        val homeLauncherPackages = queryHomeLauncherPackages()
        val candidatePackages = LinkedHashSet<String>()
        candidatePackages.addAll(launcherPackages)
        candidatePackages.addAll(homeLauncherPackages)
        coreComponentPackages.forEach { (pkg, _) -> candidatePackages.add(pkg) }
        candidatePackages.add(context.packageName)

        val results = mutableListOf<RawInstalledApp>()
        for (pkgName in candidatePackages) {
            val pkgInfo = getPackageInfoCompat(
                pkgName,
                PackageManager.GET_PERMISSIONS,
            ) ?: continue
            val appInfo = pkgInfo.applicationInfo ?: continue

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val alwaysInclude = pkgName in coreComponentPackages.map { it.first } || pkgName in homeLauncherPackages || pkgName == context.packageName
            if (isSystem && !isUpdatedSystem && !includeSystemApps && !alwaysInclude) {
                continue
            }

            val label = runCatching { appInfo.loadLabel(packageManager).toString() }
                .getOrDefault(pkgName)
                .ifBlank { pkgName }

            val versionName = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: "—"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                appInfo.minSdkVersion
            } else {
                0
            }

            val compileSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appInfo.compileSdkVersion.takeIf { it > 0 }
            } else {
                null
            }

            val installer = getInstallerPackageCompat(pkgName)
            val baseSize = appInfo.sourceDir?.let { path -> runCatching { File(path).length() }.getOrDefault(0L) } ?: 0L
            val splitPaths = appInfo.splitSourceDirs ?: emptyArray()
            val splitsSize = splitPaths.sumOf { path -> runCatching { File(path).length() }.getOrDefault(0L) }

            val hasNativeLibs = appInfo.nativeLibraryDir?.let { dirPath ->
                val dir = File(dirPath)
                dir.exists() && dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
            } ?: false

            val permissions = pkgInfo.requestedPermissions?.toList()?.sorted() ?: emptyList()

            results += RawInstalledApp(
                packageName = pkgName,
                appName = label,
                versionName = versionName,
                versionCode = versionCode,
                targetSdk = appInfo.targetSdkVersion,
                minSdk = minSdk,
                compileSdk = compileSdk,
                firstInstallTime = pkgInfo.firstInstallTime,
                lastUpdateTime = pkgInfo.lastUpdateTime,
                isSystemApp = isSystem,
                isUpdatedSystemApp = isUpdatedSystem,
                isLaunchable = pkgName in launcherPackages,
                installerPackageName = installer,
                apkSizeBytes = baseSize + splitsSize,
                splitCount = splitPaths.size,
                hasNativeLibs = hasNativeLibs,
                requestedPermissions = permissions,
                categoryLabel = resolveCategoryLabel(appInfo),
            )
        }

        return results.sortedBy { it.appName.lowercase() }
    }

    fun getDeviceBaseline(): DeviceBaseline {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memoryInfo)

        val now = System.currentTimeMillis()
        val coreStatuses = coreComponentPackages.map { (pkg, displayName) ->
            val info = getPackageInfoCompat(pkg, 0)
            if (info == null) {
                CoreComponentStatus(
                    packageName = pkg,
                    displayName = displayName,
                    isInstalled = false,
                    versionName = "Not visible",
                    targetSdk = null,
                    daysSinceUpdate = null,
                    status = CheckStatus.INFO,
                )
            } else {
                val targetSdk = info.applicationInfo?.targetSdkVersion
                val days = if (info.lastUpdateTime > 0L) {
                    TimeUnit.MILLISECONDS.toDays((now - info.lastUpdateTime).coerceAtLeast(0L)).toInt()
                } else {
                    0
                }
                val gap = if (targetSdk != null && targetSdk > 0) Build.VERSION.SDK_INT - targetSdk else 0
                val status = when {
                    gap >= 4 || days >= 365 -> CheckStatus.FAIL
                    gap >= 2 || days >= 180 -> CheckStatus.WARN
                    else -> CheckStatus.PASS
                }
                CoreComponentStatus(
                    packageName = pkg,
                    displayName = displayName,
                    isInstalled = true,
                    versionName = info.versionName ?: "—",
                    targetSdk = targetSdk,
                    daysSinceUpdate = days,
                    status = status,
                )
            }
        }

        val totalMemMb = memoryInfo.totalMem / (1024L * 1024L)
        val hasLowRamFeature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            packageManager.hasSystemFeature(PackageManager.FEATURE_RAM_LOW)
        } else {
            false
        }
        val isLowRam = (am?.isLowRamDevice ?: false) || hasLowRamFeature
        val isLiteProfile = isLowRam || (totalMemMb in 1L..2560L)
        val isLegacyOs = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R

        return DeviceBaseline(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" },
            primaryAbis = Build.SUPPORTED_ABIS.toList(),
            availableMemoryMb = memoryInfo.availMem / (1024L * 1024L),
            totalMemoryMb = totalMemMb,
            isLowRamDevice = isLowRam,
            isLegacyOs = isLegacyOs,
            isLiteProfile = isLiteProfile,
            coreComponents = coreStatuses,
        )
    }

    fun getOwnProcessExitHistory(): List<OwnExitEvent> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return emptyList()
            am.getHistoricalProcessExitReasons(context.packageName, 0, 10).map { info ->
                OwnExitEvent(
                    timestamp = info.timestamp,
                    reasonLabel = formatExitReason(info.reason),
                    importanceLabel = formatImportance(info.importance),
                    description = info.description?.takeIf { it.isNotBlank() } ?: "No additional system description",
                )
            }
        }.getOrDefault(emptyList())
    }

    fun getOptimizerSupportStatus(): OptimizerSupportStatus {
        val shizukuInfo = getPackageInfoCompat("moe.shizuku.privileged.api", 0)
        val termuxInfo = getPackageInfoCompat("com.termux", 0)
        return OptimizerSupportStatus(
            isShizukuInstalled = shizukuInfo != null,
            shizukuVersion = shizukuInfo?.versionName,
            isTermuxInstalled = termuxInfo != null,
            termuxVersion = termuxInfo?.versionName,
            supportsArtCompile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N,
            supportsWirelessDebugging = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            ownCacheSizeBytes = getOwnCacheSizeBytes(),
        )
    }

    fun getOwnCacheSizeBytes(): Long {
        return folderSize(context.cacheDir) + folderSize(context.externalCacheDir)
    }

    fun clearOwnCache(): Long {
        val before = getOwnCacheSizeBytes()
        clearDirectoryContents(context.cacheDir)
        clearDirectoryContents(context.externalCacheDir)
        val after = getOwnCacheSizeBytes()
        return (before - after).coerceAtLeast(0L)
    }

    private fun folderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun clearDirectoryContents(dir: File?) {
        if (dir == null || !dir.exists()) return
        runCatching {
            dir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
        }
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    fun scanLaunchers(
        deviceSdk: Int,
        stalenessThresholdDays: Int,
        isLiteProfile: Boolean,
        activeIncidentCountsByPkg: Map<String, Int>,
    ): Pair<String?, List<LauncherDiagnostic>> {
        val defaultPkg = queryDefaultHomeLauncherPackage()
        val homePackages = queryHomeLauncherPackages()
        val now = System.currentTimeMillis()
        val results = homePackages.mapNotNull { pkgName ->
            val pkgInfo = getPackageInfoCompat(pkgName, 0) ?: return@mapNotNull null
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val label = runCatching { appInfo.loadLabel(packageManager).toString() }
                .getOrDefault(pkgName)
                .ifBlank { pkgName }
            val versionName = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: "—"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 0
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val baseSize = appInfo.sourceDir?.let { path -> runCatching { File(path).length() }.getOrDefault(0L) } ?: 0L
            val splitsSize = (appInfo.splitSourceDirs ?: emptyArray()).sumOf { path ->
                runCatching { File(path).length() }.getOrDefault(0L)
            }
            val totalSize = baseSize + splitsSize
            val daysSinceUpdate = if (pkgInfo.lastUpdateTime > 0L) {
                TimeUnit.MILLISECONDS.toDays((now - pkgInfo.lastUpdateTime).coerceAtLeast(0L)).toInt()
            } else {
                0
            }

            val issues = mutableListOf<String>()
            var score = 100
            val sdkGap = (deviceSdk - appInfo.targetSdkVersion).coerceAtLeast(0)
            if (appInfo.targetSdkVersion > 0 && sdkGap >= 4) {
                score -= 28
                issues += "Targets API ${appInfo.targetSdkVersion} (-$sdkGap behind OS)"
            } else if (appInfo.targetSdkVersion > 0 && sdkGap >= 2) {
                score -= 12
                issues += "Targets API ${appInfo.targetSdkVersion} (-$sdkGap behind)"
            }
            if (daysSinceUpdate >= stalenessThresholdDays * 2) {
                score -= 20
                issues += "Not updated in ${daysSinceUpdate}d"
            } else if (daysSinceUpdate >= stalenessThresholdDays) {
                score -= 10
                issues += "Stale update (${daysSinceUpdate}d ago)"
            }
            val incCount = activeIncidentCountsByPkg[pkgName] ?: 0
            if (incCount > 0) {
                score -= (incCount * 20).coerceAtMost(45)
                issues += "$incCount unresolved issue(s)"
            }
            if (isLiteProfile && totalSize > 50L * 1024L * 1024L) {
                score -= 12
                issues += "Heavy (${totalSize / (1024L * 1024L)} MB) for Lite/Go RAM"
            }
            val clamped = score.coerceIn(0, 100)
            val status = when {
                incCount > 0 || clamped < 60 -> CheckStatus.FAIL
                clamped < 85 -> CheckStatus.WARN
                else -> CheckStatus.PASS
            }
            LauncherDiagnostic(
                packageName = pkgName,
                appName = label,
                versionName = versionName,
                versionCode = versionCode,
                targetSdk = appInfo.targetSdkVersion,
                minSdk = minSdk,
                daysSinceUpdate = daysSinceUpdate,
                isDefaultLauncher = pkgName == defaultPkg,
                isSystemApp = isSystem,
                apkSizeBytes = totalSize,
                status = status,
                healthScore = clamped,
                issues = issues,
            )
        }.sortedWith(compareByDescending<LauncherDiagnostic> { it.isDefaultLauncher }.thenBy { it.appName.lowercase() })

        return defaultPkg to results
    }

    private fun queryDefaultHomeLauncherPackage(): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved?.activityInfo?.packageName?.takeIf { it.isNotBlank() }
    }

    private fun queryHomeLauncherPackages(): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(homeIntent, 0)
        }
        return resolved
            .mapNotNull { it.activityInfo?.packageName }
            .filter { it.isNotBlank() && it != "android" }
            .toSet()
    }

    private fun queryLauncherPackages(): Set<String> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }
        return resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun getPackageInfoCompat(packageName: String, legacyFlags: Int): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(legacyFlags.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, legacyFlags)
            }
        }.getOrNull()
    }

    private fun getInstallerPackageCompat(packageName: String): String? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val info = packageManager.getInstallSourceInfo(packageName)
                info.installingPackageName ?: info.originatingPackageName ?: info.initiatingPackageName
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstallerPackageName(packageName)
            }
        }.getOrNull()
    }

    private fun resolveCategoryLabel(appInfo: ApplicationInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Application"
        return when (appInfo.category) {
            ApplicationInfo.CATEGORY_GAME -> "Game"
            ApplicationInfo.CATEGORY_AUDIO -> "Audio"
            ApplicationInfo.CATEGORY_VIDEO -> "Video"
            ApplicationInfo.CATEGORY_IMAGE -> "Photography"
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_NEWS -> "News"
            ApplicationInfo.CATEGORY_MAPS -> "Navigation"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> "Accessibility"
            else -> if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) "System" else "Utility"
        }
    }

    private fun formatExitReason(reason: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "Exit"
        return when (reason) {
            ApplicationExitInfo.REASON_CRASH -> "Crash"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native Crash"
            ApplicationExitInfo.REASON_ANR -> "Freeze / ANR"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "Low Memory"
            ApplicationExitInfo.REASON_USER_REQUESTED -> "User Closed"
            ApplicationExitInfo.REASON_EXIT_SELF -> "Normal Exit"
            ApplicationExitInfo.REASON_SIGNALED -> "OS Signal"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Resource Limit"
            ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "Dependency Died"
            ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "Permission Change"
            else -> "System Exit ($reason)"
        }
    }

    private fun formatImportance(importance: Int): String {
        return when (importance) {
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "Foreground"
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "Visible"
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "Service"
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED -> "Cached"
            else -> "Background"
        }
    }
}
