package com.example.data.repository

import android.content.Context
import android.graphics.drawable.Drawable
import com.example.data.local.AppGuardDatabase
import com.example.data.local.MutedAppEntity
import com.example.data.local.ScanSnapshotEntity
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.DeviceBaseline
import com.example.data.model.IssueSeverity
import com.example.data.model.OptimizerSupportStatus
import com.example.data.model.OwnExitEvent
import com.example.data.model.RawInstalledApp
import com.example.data.model.RiskLevel
import com.example.data.model.SymptomType
import com.example.data.model.SystemStabilityReport
import com.example.data.notifications.AlertNotifier
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.scanner.CompatibilityEvaluator
import com.example.data.scanner.DeviceAppScanner
import com.example.data.scanner.SystemStabilityAnalyzer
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

    val incidentsFlow: Flow<List<StabilityIncidentEntity>> = dao.observeAllIncidents()
    val scanSnapshotsFlow: Flow<List<ScanSnapshotEntity>> = dao.observeScanSnapshots()
    val mutedAppsFlow: Flow<List<MutedAppEntity>> = dao.observeMutedApps()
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
        evaluated
    }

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
}
