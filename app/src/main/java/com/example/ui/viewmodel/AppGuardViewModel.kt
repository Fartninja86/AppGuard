package com.example.ui.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LibraryUpdateEventEntity
import com.example.data.local.ScanSnapshotEntity
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.AppFilter
import com.example.data.model.AppSortOrder
import com.example.data.model.DeviceBaseline
import com.example.data.model.IssueFilter
import com.example.data.model.IssueSeverity
import com.example.data.model.LibraryCheckSummary
import com.example.data.model.OptimizerSupportStatus
import com.example.data.model.OwnExitEvent
import com.example.data.model.RiskLevel
import com.example.data.model.SymptomType
import com.example.data.model.SystemStabilityReport
import com.example.data.notifications.AlertNotifier
import com.example.data.preferences.CommandPrefixMode
import com.example.data.preferences.UserSettings
import com.example.data.repository.AppGuardRepository
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class AppGuardUiState(
    val isInitialLoading: Boolean = true,
    val isScanning: Boolean = false,
    val apps: List<AppDiagnostic> = emptyList(),
    val deviceBaseline: DeviceBaseline? = null,
    val incidents: List<StabilityIncidentEntity> = emptyList(),
    val scanSnapshots: List<ScanSnapshotEntity> = emptyList(),
    val ownExitHistory: List<OwnExitEvent> = emptyList(),
    val optimizerSupport: OptimizerSupportStatus? = null,
    val systemReport: SystemStabilityReport? = null,
    val libraryEvents: List<LibraryUpdateEventEntity> = emptyList(),
    val libraryCheckSummary: LibraryCheckSummary = LibraryCheckSummary(),
    val settings: UserSettings = UserSettings(),
    val searchQuery: String = "",
    val activeAppFilter: AppFilter = AppFilter.ALL,
    val activeSortOrder: AppSortOrder = AppSortOrder.RISK,
    val activeIssueFilter: IssueFilter = IssueFilter.ACTIVE,
    val lastScanTimestamp: Long? = null,
    val selectedDetailPackage: String? = null,
    val overallHealthScore: Int = 100,
    val criticalCount: Int = 0,
    val watchCount: Int = 0,
    val stableCount: Int = 0,
    val activeIssueCount: Int = 0,
) {
    val priorityAlerts: List<AppDiagnostic>
        get() = apps
            .filter { !it.isMuted && it.riskLevel != RiskLevel.STABLE }
            .sortedWith(compareBy<AppDiagnostic> { it.riskLevel.sortRank }.thenBy { it.healthScore })
            .take(6)

    val filteredApps: List<AppDiagnostic>
        get() {
            val q = searchQuery.trim().lowercase()
            val matched = apps.filter { app ->
                val matchesQuery = q.isEmpty() ||
                    app.appName.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q) ||
                    app.reasonTags.any { it.lowercase().contains(q) }
                val matchesFilter = when (activeAppFilter) {
                    AppFilter.ALL -> true
                    AppFilter.CRITICAL -> app.riskLevel == RiskLevel.CRITICAL && !app.isMuted
                    AppFilter.WATCH -> app.riskLevel == RiskLevel.WATCH && !app.isMuted
                    AppFilter.STABLE -> app.riskLevel == RiskLevel.STABLE
                    AppFilter.WITH_ISSUES -> app.activeIncidentCount > 0
                    AppFilter.USER_APPS -> !app.isSystemApp
                    AppFilter.SYSTEM_APPS -> app.isSystemApp
                }
                matchesQuery && matchesFilter
            }
            return when (activeSortOrder) {
                AppSortOrder.RISK -> matched.sortedWith(
                    compareBy<AppDiagnostic> { it.isMuted }
                        .thenBy { it.riskLevel.sortRank }
                        .thenBy { it.healthScore }
                        .thenBy { it.appName.lowercase() },
                )
                AppSortOrder.STALE -> matched.sortedByDescending { it.daysSinceUpdate }
                AppSortOrder.TARGET_SDK -> matched.sortedBy { it.targetSdk }
                AppSortOrder.NAME -> matched.sortedBy { it.appName.lowercase() }
                AppSortOrder.SIZE -> matched.sortedByDescending { it.apkSizeBytes }
            }
        }

    val filteredIncidents: List<StabilityIncidentEntity>
        get() = when (activeIssueFilter) {
            IssueFilter.ACTIVE -> incidents.filter { !it.isResolved }
            IssueFilter.RESOLVED -> incidents.filter { it.isResolved }
            IssueFilter.ALL -> incidents
        }

    fun findApp(packageName: String?): AppDiagnostic? =
        if (packageName == null) null else apps.firstOrNull { it.packageName == packageName }
}

private data class FilterState(
    val searchQuery: String = "",
    val appFilter: AppFilter = AppFilter.ALL,
    val sortOrder: AppSortOrder = AppSortOrder.RISK,
    val issueFilter: IssueFilter = IssueFilter.ACTIVE,
    val selectedDetailPackage: String? = null,
)

private data class ScanMeta(
    val isInitialLoading: Boolean = true,
    val isScanning: Boolean = false,
    val lastScanTimestamp: Long? = null,
)

class AppGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppGuardRepository(application.applicationContext)
    private val filterState = MutableStateFlow(FilterState())
    private val scanMeta = MutableStateFlow(ScanMeta())

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_PACKAGE_ADDED ||
                action == Intent.ACTION_PACKAGE_REPLACED ||
                action == Intent.ACTION_PACKAGE_REMOVED
            ) {
                refreshOnPackageChange()
            }
        }
    }

    val uiState: StateFlow<AppGuardUiState> = combine(
        combine(
            repository.rawApps,
            repository.deviceBaseline,
            repository.incidentsFlow,
            repository.mutedAppsFlow,
            repository.userSettingsFlow,
        ) { raw, baseline, incidents, muted, settings ->
            Tuple5(raw, baseline, incidents, muted, settings)
        },
        combine(
            repository.scanSnapshotsFlow,
            repository.ownExitHistory,
            repository.optimizerSupport,
            repository.systemReport,
            combine(
                repository.activeLibraryEventsFlow,
                repository.libraryCheckSummary,
                filterState,
                scanMeta,
            ) { libEvents, libSummary, f, m -> Tuple4(libEvents, libSummary, f, m) },
        ) { snapshots, exits, optSupport, sysReport, extra ->
            Tuple5(snapshots, exits, optSupport, sysReport, extra)
        },
    ) { left, right ->
        val (rawApps, baseline, incidents, mutedEntities, settings) = left
        val (snapshots, exits, optSupport, sysReport, extra) = right
        val (libEvents, libSummary, filter, meta) = extra
        val mutedSet = mutedEntities.map { it.packageName }.toSet()
        val deviceSdk = baseline?.sdkInt ?: android.os.Build.VERSION.SDK_INT

        val evaluated = repository.evaluateApps(
            rawApps = rawApps,
            deviceSdk = deviceSdk,
            stalenessThresholdDays = settings.stalenessThresholdDays,
            incidents = incidents,
            mutedPackageNames = mutedSet,
            isLiteProfile = baseline?.isLiteProfile ?: false,
        )

        val unmuted = evaluated.filterNot { it.isMuted }
        val critical = unmuted.count { it.riskLevel == RiskLevel.CRITICAL }
        val watch = unmuted.count { it.riskLevel == RiskLevel.WATCH }
        val stable = unmuted.count { it.riskLevel == RiskLevel.STABLE }
        val overallScore = if (unmuted.isNotEmpty()) {
            unmuted.sumOf { it.healthScore } / unmuted.size
        } else {
            100
        }

        val lastScanTs = meta.lastScanTimestamp ?: snapshots.firstOrNull()?.timestamp

        AppGuardUiState(
            isInitialLoading = meta.isInitialLoading,
            isScanning = meta.isScanning,
            apps = evaluated,
            deviceBaseline = baseline,
            incidents = incidents,
            scanSnapshots = snapshots,
            ownExitHistory = exits,
            optimizerSupport = optSupport,
            systemReport = sysReport,
            libraryEvents = libEvents,
            libraryCheckSummary = libSummary,
            settings = settings,
            searchQuery = filter.searchQuery,
            activeAppFilter = filter.appFilter,
            activeSortOrder = filter.sortOrder,
            activeIssueFilter = filter.issueFilter,
            lastScanTimestamp = lastScanTs,
            selectedDetailPackage = filter.selectedDetailPackage,
            overallHealthScore = overallScore,
            criticalCount = critical,
            watchCount = watch,
            stableCount = stable,
            activeIssueCount = incidents.count { !it.isResolved },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppGuardUiState(),
    )

    init {
        registerPackageChangeReceiver()
        runInitialScan()
    }

    private fun registerPackageChangeReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(
                getApplication(),
                packageChangeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { getApplication<Application>().unregisterReceiver(packageChangeReceiver) }
    }

    private fun refreshOnPackageChange() {
        if (scanMeta.value.isScanning) return
        viewModelScope.launch {
            val settings = repository.userSettingsFlow.first()
            val incidents = repository.incidentsFlow.first()
            val muted = repository.mutedAppsFlow.first().map { it.packageName }.toSet()
            val evaluated = repository.performScan(
                settings = settings,
                incidents = incidents,
                mutedPackageNames = muted,
                recordSnapshot = false,
                notifyIfEnabled = settings.localAlertsEnabled,
            )
            scanMeta.value = scanMeta.value.copy(lastScanTimestamp = System.currentTimeMillis())
            if (settings.autoCheckLibraryUpdates && evaluated.isNotEmpty()) {
                repository.checkLibraryUpdates(evaluated)
            }
        }
    }

    private fun runInitialScan() {
        viewModelScope.launch {
            scanMeta.value = ScanMeta(isInitialLoading = true, isScanning = true)
            val settings = repository.userSettingsFlow.first()
            val incidents = repository.incidentsFlow.first()
            val muted = repository.mutedAppsFlow.first().map { it.packageName }.toSet()
            val snapshots = repository.scanSnapshotsFlow.first()

            val evaluated = repository.performScan(
                settings = settings,
                incidents = incidents,
                mutedPackageNames = muted,
                recordSnapshot = snapshots.isEmpty(),
                notifyIfEnabled = false,
            )
            scanMeta.value = ScanMeta(
                isInitialLoading = false,
                isScanning = false,
                lastScanTimestamp = System.currentTimeMillis(),
            )
            if (settings.autoCheckLibraryUpdates && evaluated.isNotEmpty()) {
                repository.checkLibraryUpdates(evaluated)
            }
        }
    }

    fun checkLibraryUpdatesNow() {
        val currentApps = uiState.value.apps
        if (currentApps.isEmpty() || uiState.value.libraryCheckSummary.isChecking) return
        viewModelScope.launch {
            val summary = repository.checkLibraryUpdates(currentApps)
            val newer = summary.candidates.count { it.hasConfirmedNewerBuild }
            _toastMessages.tryEmit(
                if (newer > 0) {
                    "Library check complete: $newer confirmed update(s) found."
                } else {
                    "Library check complete: ${summary.totalCheckedCount} app(s) verified."
                },
            )
        }
    }

    fun dismissLibraryEvent(id: Long) {
        viewModelScope.launch { repository.acknowledgeLibraryEvent(id) }
    }

    fun dismissAllLibraryEvents() {
        viewModelScope.launch { repository.acknowledgeAllLibraryEvents() }
    }

    fun triggerManualScan() {
        if (scanMeta.value.isScanning) return
        viewModelScope.launch {
            scanMeta.value = scanMeta.value.copy(isScanning = true)
            val settings = repository.userSettingsFlow.first()
            val incidents = repository.incidentsFlow.first()
            val muted = repository.mutedAppsFlow.first().map { it.packageName }.toSet()

            val evaluated = repository.performScan(
                settings = settings,
                incidents = incidents,
                mutedPackageNames = muted,
                recordSnapshot = true,
                notifyIfEnabled = true,
            )
            scanMeta.value = ScanMeta(
                isInitialLoading = false,
                isScanning = false,
                lastScanTimestamp = System.currentTimeMillis(),
            )
            val critical = evaluated.count { !it.isMuted && it.riskLevel == RiskLevel.CRITICAL }
            _toastMessages.tryEmit(
                if (critical > 0) {
                    "Scan complete: $critical app(s) need urgent update review."
                } else {
                    "Scan complete: ${evaluated.size} visible apps checked."
                },
            )
        }
    }

    fun sendNotificationSummaryNow() {
        val state = uiState.value
        val posted = AlertNotifier.postScanSummary(
            context = getApplication(),
            totalApps = state.apps.size,
            criticalCount = state.criticalCount,
            watchCount = state.watchCount,
        )
        _toastMessages.tryEmit(
            if (posted) {
                "Diagnostic summary notification posted."
            } else {
                "Enable notification permission to receive alerts."
            },
        )
    }

    suspend fun getAppIcon(packageName: String): ImageBitmap? {
        iconCache[packageName]?.let { return it }
        val drawable = repository.loadAppIcon(packageName) ?: return null
        val bitmap = withContext(Dispatchers.Default) {
            val iconPx = if (uiState.value.deviceBaseline?.isLiteProfile == true) 64 else 96
            drawableToImageBitmap(drawable, iconPx)
        } ?: return null
        iconCache[packageName] = bitmap
        return bitmap
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap? {
        return runCatching {
            val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
            } else {
                val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
            bitmap.asImageBitmap()
        }.getOrNull()
    }

    fun updateSearchQuery(query: String) {
        filterState.value = filterState.value.copy(searchQuery = query)
    }

    fun setAppFilter(filter: AppFilter) {
        filterState.value = filterState.value.copy(appFilter = filter)
    }

    fun setSortOrder(order: AppSortOrder) {
        filterState.value = filterState.value.copy(sortOrder = order)
    }

    fun setIssueFilter(filter: IssueFilter) {
        filterState.value = filterState.value.copy(issueFilter = filter)
    }

    fun selectDetailPackage(packageName: String?) {
        filterState.value = filterState.value.copy(selectedDetailPackage = packageName)
    }

    fun logIncident(
        app: AppDiagnostic,
        symptom: SymptomType,
        severity: IssueSeverity,
        note: String,
        onInserted: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            val insertedId = repository.logIncident(app, symptom, severity, note)
            onInserted(insertedId)
            _toastMessages.tryEmit("Issue logged for ${app.appName}. Update priority updated.")
        }
    }

    fun toggleIncidentResolved(
        incident: StabilityIncidentEntity,
        onUpdated: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val next = !incident.isResolved
            repository.setIncidentResolved(incident.id, next)
            onUpdated(next)
            _toastMessages.tryEmit(if (next) "Marked issue resolved." else "Issue reopened.")
        }
    }

    fun deleteIncident(id: Long) {
        viewModelScope.launch {
            repository.deleteIncident(id)
            _toastMessages.tryEmit("Issue removed.")
        }
    }

    fun toggleMuteApp(app: AppDiagnostic) {
        viewModelScope.launch {
            repository.toggleMuteApp(app.packageName, app.appName, app.isMuted)
            _toastMessages.tryEmit(
                if (app.isMuted) {
                    "Restored update alerts for ${app.appName}."
                } else {
                    "Muted update alerts for ${app.appName}."
                },
            )
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch { repository.setThemePreference(preference) }
    }

    fun setStalenessThresholdDays(days: Int) {
        viewModelScope.launch { repository.setStalenessThresholdDays(days) }
    }

    fun setIncludeSystemApps(include: Boolean) {
        viewModelScope.launch {
            repository.setIncludeSystemApps(include)
            val updatedSettings = repository.userSettingsFlow.first().copy(includeSystemApps = include)
            val incidents = repository.incidentsFlow.first()
            val muted = repository.mutedAppsFlow.first().map { it.packageName }.toSet()
            repository.performScan(
                settings = updatedSettings,
                incidents = incidents,
                mutedPackageNames = muted,
                recordSnapshot = false,
                notifyIfEnabled = false,
            )
        }
    }

    fun setLocalAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setLocalAlertsEnabled(enabled) }
    }

    fun setLocalOnlyModeAcknowledged(acknowledged: Boolean) {
        viewModelScope.launch { repository.setLocalOnlyModeAcknowledged(acknowledged) }
    }

    fun setAutoCheckLibraryUpdates(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoCheckLibraryUpdates(enabled)
            if (enabled && uiState.value.apps.isNotEmpty()) {
                repository.checkLibraryUpdates(uiState.value.apps)
            }
        }
    }

    fun setCommandPrefixMode(mode: CommandPrefixMode) {
        viewModelScope.launch { repository.setCommandPrefixMode(mode) }
    }

    fun clearScanHistory() {
        viewModelScope.launch {
            repository.clearScanHistory()
            _toastMessages.tryEmit("Scan history cleared.")
        }
    }

    fun clearOwnCache() {
        viewModelScope.launch {
            val freed = repository.clearOwnCache()
            val formatted = com.example.ui.util.Formatters.formatBytes(freed)
            _toastMessages.tryEmit(
                if (freed > 0L) {
                    "Cleared $formatted of AppGuard cache."
                } else {
                    "AppGuard cache is already clean."
                },
            )
        }
    }

    fun resetMutedApps() {
        viewModelScope.launch {
            repository.resetMutedApps()
            _toastMessages.tryEmit("All muted app alerts restored.")
        }
    }

    fun emitMessage(message: String) {
        _toastMessages.tryEmit(message)
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}
