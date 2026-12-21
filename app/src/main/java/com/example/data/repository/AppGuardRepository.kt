package com.example.data.repository

import android.content.Context
import android.graphics.drawable.Drawable
import com.example.data.local.AppGuardDatabase
import com.example.data.local.LibraryBaselineEntity
import com.example.data.local.LibraryUpdateEventEntity
import com.example.data.local.MutedAppEntity
import com.example.data.local.ScanSnapshotEntity
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.DeviceBaseline
import com.example.data.model.IssueSeverity
import com.example.data.model.LibraryCheckSummary
import com.example.data.model.OptimizerSupportStatus
import com.example.data.model.OwnExitEvent
import com.example.data.model.RawInstalledApp
import com.example.data.model.RiskLevel
import com.example.data.model.SymptomType
import com.example.data.model.SystemStabilityReport
import com.example.data.notifications.AlertNotifier
import com.example.data.preferences.CommandPrefixMode
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.scanner.CompatibilityEvaluator
import com.example.data.scanner.DeviceAppScanner
import com.example.data.scanner.SystemStabilityAnalyzer
import com.example.data.sources.LibraryUpdateChecker
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class AppGuardRepository(private val context: Context) {

    private val database = AppGuardDatabase.getInstance(context)
    private val dao = database.appGuardDao()
    private val scanner = DeviceAppScanner(context)
    private val prefsRepo = UserPreferencesRepository(context)

    private val _rawApps = MutableStateFlow<List<RawInstalledApp>>(emptyList())
    val rawApps: StateFlow<List<RawInstalledApp>> = _rawApps.asStateFlow()

    private val _deviceBaseline = MutableStateFlow<DeviceBaseline?>(null)
    val deviceBaseline: StateFlow<DeviceBaseline?> = _deviceBaseline.asStateFlow()

    private val _ownExitHistory = MutableStateFlow<List<OwnExitEvent>>(emptyList())
    val ownExitHistory: StateFlow<List<OwnExitEvent>> = _ownExitHistory.asStateFlow()

    private val _optimizerSupport = MutableStateFlow<OptimizerSupportStatus?>(null)
    val optimizerSupport: StateFlow<OptimizerSupportStatus?> = _optimizerSupport.asStateFlow()

    private val _systemReport = MutableStateFlow<SystemStabilityReport?>(null)
    val systemReport: StateFlow<SystemStabilityReport?> = _systemReport.asStateFlow()

    private val _libraryCheckSummary = MutableStateFlow(LibraryCheckSummary())
    val libraryCheckSummary: StateFlow<LibraryCheckSummary> = _libraryCheckSummary.asStateFlow()

    val incidentsFlow: Flow<List<StabilityIncidentEntity>> = dao.observeAllIncidents()
    val scanSnapshotsFlow: Flow<List<ScanSnapshotEntity>> = dao.observeScanSnapshots()
    val mutedAppsFlow: Flow<List<MutedAppEntity>> = dao.observeMutedApps()
    val activeLibraryEventsFlow: Flow<List<LibraryUpdateEventEntity>> = dao.observeActiveLibraryEvents()
    val userSettingsFlow: Flow<UserSettings> = prefsRepo.settingsFlow

    suspend fun performScan(
        settings: UserSettings,
        incidents: List<StabilityIncidentEntity>,
        mutedPackageNames: Set<String>,
        recordSnapshot: Boolean = true,
        notifyIfEnabled: Boolean = false,
    ): List<AppDiagnostic> = withContext(Dispatchers.IO) {
        val raw = scanner.scanVisibleApps(settings.includeSystemApps)
        val baseline = scanner.getDeviceBaseline()
        val exits = scanner.getOwnProcessExitHistory()
        val optSupport = scanner.getOptimizerSupportStatus()

        _rawApps.value = raw
        _deviceBaseline.value = baseline
        _ownExitHistory.value = exits
        _optimizerSupport.value = optSupport

        val evaluated = evaluateApps(
            rawApps = raw,
            deviceSdk = baseline.sdkInt,
            stalenessThresholdDays = settings.stalenessThresholdDays,
            incidents = incidents,
            mutedPackageNames = mutedPackageNames,
            isLiteProfile = baseline.isLiteProfile,
        )

        val activeCounts = incidents
            .filter { !it.isResolved }
            .groupingBy { it.packageName }
            .eachCount()
        val (defaultLauncherPkg, launchers) = scanner.scanLaunchers(
            deviceSdk = baseline.sdkInt,
            stalenessThresholdDays = settings.stalenessThresholdDays,
            isLiteProfile = baseline.isLiteProfile,
            activeIncidentCountsByPkg = activeCounts,
        )
        _systemReport.value = SystemStabilityAnalyzer.analyze(
            context = context,
            baseline = baseline,
            launchers = launchers,
            defaultLauncherPkg = defaultLauncherPkg,
            apps = evaluated,
            incidents = incidents,
            optimizerSupport = optSupport,
            stalenessThresholdDays = settings.stalenessThresholdDays,
        )

        if (recordSnapshot && evaluated.isNotEmpty()) {
            val unmuted = evaluated.filterNot { it.isMuted }
            val criticalCount = unmuted.count { it.riskLevel == RiskLevel.CRITICAL }
            val watchCount = unmuted.count { it.riskLevel == RiskLevel.WATCH }
            val stableCount = unmuted.count { it.riskLevel == RiskLevel.STABLE }
            val overallScore = if (unmuted.isNotEmpty()) {
                unmuted.sumOf { it.healthScore } / unmuted.size
            } else {
                100
            }
            dao.insertScanSnapshot(
                ScanSnapshotEntity(
                    timestamp = System.currentTimeMillis(),
                    totalApps = evaluated.size,
                    criticalCount = criticalCount,
                    watchCount = watchCount,
                    stableCount = stableCount,
                    overallScore = overallScore,
                    deviceSdk = baseline.sdkInt,
                ),
            )
            if (notifyIfEnabled && settings.localAlertsEnabled && criticalCount > 0) {
                AlertNotifier.postScanSummary(
                    context = context,
                    totalApps = evaluated.size,
                    criticalCount = criticalCount,
                    watchCount = watchCount,
                )
            }
        }
        detectLibraryBaselineChanges(evaluated)
        evaluated
    }

    private suspend fun detectLibraryBaselineChanges(evaluated: List<AppDiagnostic>) {
        if (evaluated.isEmpty()) return
        val existingByPkg = dao.getAllLibraryBaselines().associateBy { it.packageName }
        val now = System.currentTimeMillis()
        val changeEvents = mutableListOf<LibraryUpdateEventEntity>()

        if (existingByPkg.isNotEmpty()) {
            for (app in evaluated) {
                val prev = existingByPkg[app.packageName]
                val storeUrl = "https://play.google.com/store/apps/details?id=${app.packageName}"
                if (prev == null) {
                    changeEvents += LibraryUpdateEventEntity(
                        packageName = app.packageName,
                        appName = app.appName,
                        eventType = "INSTALLED",
                        previousVersionName = null,
                        previousVersionCode = null,
                        newVersionName = app.versionName,
                        newVersionCode = app.versionCode,
                        sourceLabel = app.installerLabel,
                        storeUrl = storeUrl,
                        detectedAt = now,
                    )
                } else if (app.versionCode > prev.versionCode) {
                    changeEvents += LibraryUpdateEventEntity(
                        packageName = app.packageName,
                        appName = app.appName,
                        eventType = "UPDATED",
                        previousVersionName = prev.versionName,
                        previousVersionCode = prev.versionCode,
                        newVersionName = app.versionName,
                        newVersionCode = app.versionCode,
                        sourceLabel = app.installerLabel,
                        storeUrl = storeUrl,
                        detectedAt = now,
                    )
                }
            }
        }

        if (changeEvents.isNotEmpty()) {
            dao.insertLibraryEvents(changeEvents)
        }

        val updatedBaselines = evaluated.map { app ->
            LibraryBaselineEntity(
                packageName = app.packageName,
                appName = app.appName,
                versionCode = app.versionCode,
                versionName = app.versionName,
                installerPackageName = app.installerPackageName,
                lastUpdateTime = app.lastUpdateTime,
                lastObservedAt = now,
            )
        }
        dao.upsertLibraryBaselines(updatedBaselines)
        _libraryCheckSummary.value = _libraryCheckSummary.value.copy(
            playLibraryCount = evaluated.count { it.installerPackageName == "com.android.vending" },
        )
    }

    suspend fun checkLibraryUpdates(apps: List<AppDiagnostic>): LibraryCheckSummary {
        val playCount = apps.count { it.installerPackageName == "com.android.vending" }
        _libraryCheckSummary.value = _libraryCheckSummary.value.copy(
            playLibraryCount = playCount,
            isChecking = true,
        )
        val result = LibraryUpdateChecker.checkLibraryUpdates(apps)
        _libraryCheckSummary.value = result
        return result
    }

    suspend fun acknowledgeLibraryEvent(id: Long) = dao.acknowledgeLibraryEvent(id)

    suspend fun acknowledgeAllLibraryEvents() = dao.acknowledgeAllLibraryEvents()

    fun evaluateApps(
        rawApps: List<RawInstalledApp>,
        deviceSdk: Int,
        stalenessThresholdDays: Int,
        incidents: List<StabilityIncidentEntity>,
        mutedPackageNames: Set<String>,
        isLiteProfile: Boolean = false,
    ): List<AppDiagnostic> {
        val incidentsByPkg = incidents.groupBy { it.packageName }
        return rawApps.map { raw ->
            CompatibilityEvaluator.evaluate(
                raw = raw,
                deviceSdk = deviceSdk,
                stalenessThresholdDays = stalenessThresholdDays,
                incidents = incidentsByPkg[raw.packageName].orEmpty(),
                isMuted = raw.packageName in mutedPackageNames,
                isLiteProfile = isLiteProfile,
            )
        }
    }

    suspend fun loadAppIcon(packageName: String): Drawable? = withContext(Dispatchers.IO) {
        scanner.loadAppIcon(packageName)
    }

    suspend fun clearOwnCache(): Long = withContext(Dispatchers.IO) {
        val freed = scanner.clearOwnCache()
        _optimizerSupport.value = scanner.getOptimizerSupportStatus()
        freed
    }

    suspend fun refreshOptimizerSupport() = withContext(Dispatchers.IO) {
        _optimizerSupport.value = scanner.getOptimizerSupportStatus()
    }

    suspend fun logIncident(
        app: AppDiagnostic,
        symptom: SymptomType,
        severity: IssueSeverity,
        note: String,
    ): Long {
        return dao.insertIncident(
            StabilityIncidentEntity(
                packageName = app.packageName,
                appName = app.appName,
                versionNameAtLog = app.versionName,
                versionCodeAtLog = app.versionCode,
                symptomType = symptom.name,
                severity = severity.name,
                note = note.trim(),
            ),
        )
    }

    suspend fun setIncidentResolved(id: Long, resolved: Boolean) {
        dao.updateIncidentResolution(
            id = id,
            resolved = resolved,
            resolvedAt = if (resolved) System.currentTimeMillis() else null,
        )
    }

    suspend fun deleteIncident(id: Long) {
        dao.deleteIncidentById(id)
    }

    suspend fun toggleMuteApp(packageName: String, appName: String, currentlyMuted: Boolean) {
        if (currentlyMuted) {
            dao.unmuteApp(packageName)
        } else {
            dao.muteApp(MutedAppEntity(packageName = packageName, appName = appName))
        }
    }

    suspend fun clearScanHistory() = dao.clearScanSnapshots()

    suspend fun resetMutedApps() = dao.clearMutedApps()

    suspend fun setThemePreference(preference: ThemePreference) = prefsRepo.setThemePreference(preference)

    suspend fun setStalenessThresholdDays(days: Int) = prefsRepo.setStalenessThresholdDays(days)

    suspend fun setIncludeSystemApps(include: Boolean) = prefsRepo.setIncludeSystemApps(include)

    suspend fun setLocalAlertsEnabled(enabled: Boolean) = prefsRepo.setLocalAlertsEnabled(enabled)

    suspend fun setLocalOnlyModeAcknowledged(acknowledged: Boolean) =
        prefsRepo.setLocalOnlyModeAcknowledged(acknowledged)

    suspend fun setAutoCheckLibraryUpdates(enabled: Boolean) =
        prefsRepo.setAutoCheckLibraryUpdates(enabled)

    suspend fun setCommandPrefixMode(mode: CommandPrefixMode) =
        prefsRepo.setCommandPrefixMode(mode)
}
