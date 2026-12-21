package com.example.ui

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.cloud.CloudSyncRepository
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutFromGoogle
import com.example.ui.components.LogIssueBottomSheet
import com.example.ui.components.SyncLimitationsDialog
import com.example.ui.screens.AppDetailScreen
import com.example.ui.screens.AppsListScreen
import com.example.ui.screens.IssuesScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TroubleshootAiScreen
import com.example.ui.screens.TrustedSourcesScreen
import com.example.ui.theme.AppGuardTheme
import com.example.ui.viewmodel.AppGuardViewModel
import com.example.ui.viewmodel.CloudListState
import com.example.ui.viewmodel.CloudSyncViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

private object Routes {
    const val OVERVIEW = "overview"
    const val APPS = "apps"
    const val ISSUES = "issues"
    const val SETTINGS = "settings"
    const val DETAIL_BASE = "app_detail"
    const val DETAIL_PATTERN = "app_detail/{packageName}"
    const val SOURCES_BASE = "trusted_sources"
    const val SOURCES_PATTERN = "trusted_sources/{packageName}"
    const val AI_BASE = "ai_troubleshoot"
    const val AI_PATTERN = "ai_troubleshoot/{packageName}?symptom={symptom}"

    fun detail(packageName: String): String = "$DETAIL_BASE/${Uri.encode(packageName)}"
    fun sources(packageName: String): String = "$SOURCES_BASE/${Uri.encode(packageName)}"
    fun ai(packageName: String, symptom: String? = null): String {
        val base = "$AI_BASE/${Uri.encode(packageName)}"
        return if (!symptom.isNullOrBlank()) "$base?symptom=${Uri.encode(symptom)}" else base
    }
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val TopDestinations = listOf(
    NavDestinationItem(Routes.OVERVIEW, R.string.nav_overview, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_overview"),
    NavDestinationItem(Routes.APPS, R.string.nav_apps, Icons.Rounded.Apps, Icons.Outlined.Apps, "nav_apps"),
    NavDestinationItem(Routes.ISSUES, R.string.nav_issues, Icons.Rounded.BugReport, Icons.Outlined.BugReport, "nav_issues"),
    NavDestinationItem(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
)

@Composable
fun AppGuardRoot() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // Launch directly into the device scanner without requiring Google Sign-In on startup.
    // Cloud Firestore ViewModel & listeners only instantiate when currentUser != null.
    AppGuardShell(
        user = currentUser,
        onAuthStateChanged = { currentUser = Firebase.auth.currentUser },
    )
}

@Composable
private fun AppGuardShell(
    user: FirebaseUser?,
    onAuthStateChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AppGuardViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Strictly gate CloudSyncViewModel behind an authenticated FirebaseUser UID
    val cloudViewModel: CloudSyncViewModel? = if (user != null) {
        key(user.uid) {
            viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        CloudSyncViewModel(
                            currentUserId = user.uid,
                            cloudRepository = CloudSyncRepository(context.applicationContext),
                        )
                    }
                },
            )
        }
    } else {
        null
    }

    val syncedDevicesState = if (cloudViewModel != null) {
        val state by cloudViewModel.syncedDevicesState.collectAsStateWithLifecycle()
        state
    } else {
        CloudListState.Success(emptyList())
    }
    val isCloudSyncing = if (cloudViewModel != null) {
        val syncing by cloudViewModel.isSyncing.collectAsStateWithLifecycle()
        syncing
    } else {
        false
    }
    val lastCloudSyncStatus = if (cloudViewModel != null) {
        val status by cloudViewModel.lastSyncStatus.collectAsStateWithLifecycle()
        status
    } else {
        null
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var logSheetTargetPackage by remember { mutableStateOf<String?>(null) }
    var isLogSheetOpen by remember { mutableStateOf(false) }
    var showLimitationsDialog by remember { mutableStateOf(false) }
    var isCloudSigningIn by remember { mutableStateOf(false) }

    fun triggerEnableCloudSync() {
        if (isCloudSigningIn) return
        isCloudSigningIn = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCloudSigningIn = false
                viewModel.setLocalOnlyModeAcknowledged(false)
                onAuthStateChanged()
                viewModel.emitMessage("Cloud system sync enabled.")
            },
            onAuthError = { msg ->
                isCloudSigningIn = false
                viewModel.emitMessage(msg)
            },
            scope = scope,
            onAuthCancelled = {
                isCloudSigningIn = false
            },
        )
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Auto-sync device stability & launcher health only when user opted into cloud sync
    val lastScanTs = uiState.lastScanTimestamp
    LaunchedEffect(lastScanTs, uiState.isScanning, user?.uid) {
        if (cloudViewModel != null && !uiState.isInitialLoading && !uiState.isScanning && uiState.systemReport != null && lastScanTs != null) {
            cloudViewModel.syncCurrentDevice(
                baseline = uiState.deviceBaseline,
                systemReport = uiState.systemReport,
                overallScore = uiState.overallHealthScore,
                criticalCount = uiState.criticalCount,
                watchCount = uiState.watchCount,
                stableCount = uiState.stableCount,
                totalApps = uiState.apps.size,
            )
        }
    }

    val syncedDeviceCount = if (user != null) {
        (syncedDevicesState as? CloudListState.Success)?.data?.size ?: 0
    } else {
        0
    }
    val isTopLevelRoute = TopDestinations.any { it.route == currentRoute }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    AppGuardTheme(themePreference = uiState.settings.themePreference) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!isExpanded && isTopLevelRoute) {
                        ColumnDividerAndNavBar(
                            currentRoute = currentRoute,
                            criticalCount = uiState.criticalCount,
                            activeIssueCount = uiState.activeIssueCount,
                            onNavigate = ::navigateTopLevel,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (isExpanded && isTopLevelRoute) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.statusBars),
                        ) {
                            TopDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        NavIconWithBadge(
                                            dest = dest,
                                            selected = selected,
                                            criticalCount = uiState.criticalCount,
                                            activeIssueCount = uiState.activeIssueCount,
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.tag),
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.OVERVIEW,
                        modifier = Modifier.weight(1f),
                    ) {
                        composable(Routes.OVERVIEW) {
                            OverviewScreen(
                                uiState = uiState,
                                loadIcon = viewModel::getAppIcon,
                                onScanNow = viewModel::triggerManualScan,
                                onOpenAppsWithFilter = { filter ->
                                    viewModel.setAppFilter(filter)
                                    navigateTopLevel(Routes.APPS)
                                },
                                onOpenAppDetail = { pkg ->
                                    if (isExpanded) {
                                        viewModel.selectDetailPackage(pkg)
                                        navigateTopLevel(Routes.APPS)
                                    } else {
                                        navController.navigate(Routes.detail(pkg))
                                    }
                                },
                                onOpenIssues = { navigateTopLevel(Routes.ISSUES) },
                                onAiTroubleshoot = { pkg ->
                                    navController.navigate(Routes.ai(pkg))
                                },
                                onFeedbackMessage = viewModel::emitMessage,
                                syncedDeviceCount = syncedDeviceCount,
                                isCloudSignedIn = user != null,
                                isCloudSigningIn = isCloudSigningIn,
                                onEnableCloudSync = ::triggerEnableCloudSync,
                                onDeclineCloudSync = { showLimitationsDialog = true },
                                onCheckLibraryUpdates = viewModel::checkLibraryUpdatesNow,
                                onDismissLibraryEvent = viewModel::dismissLibraryEvent,
                                onDismissAllLibraryEvents = viewModel::dismissAllLibraryEvents,
                                onCommandPrefixModeChange = viewModel::setCommandPrefixMode,
                            )
                        }

                        composable(Routes.APPS) {
                            if (isExpanded) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    AppsListScreen(
                                        uiState = uiState,
                                        loadIcon = viewModel::getAppIcon,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onFilterChange = viewModel::setAppFilter,
                                        onSortChange = viewModel::setSortOrder,
                                        onScanNow = viewModel::triggerManualScan,
                                        onSelectApp = viewModel::selectDetailPackage,
                                        selectedPackageName = uiState.selectedDetailPackage,
                                        modifier = Modifier.weight(0.45f),
                                    )
                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val selectedApp = uiState.findApp(uiState.selectedDetailPackage)
                                        ?: uiState.filteredApps.firstOrNull()
                                    if (selectedApp != null) {
                                        AppDetailScreen(
                                            app = selectedApp,
                                            deviceSdk = uiState.deviceBaseline?.sdkInt ?: Build.VERSION.SDK_INT,
                                            incidents = uiState.incidents.filter { it.packageName == selectedApp.packageName },
                                            loadIcon = viewModel::getAppIcon,
                                            showBackButton = false,
                                            onBack = {},
                                            onLogIssueForApp = { app ->
                                                logSheetTargetPackage = app.packageName
                                                isLogSheetOpen = true
                                            },
                                            onToggleMute = viewModel::toggleMuteApp,
                                            onToggleResolveIncident = { inc ->
                                                viewModel.toggleIncidentResolved(inc) { next ->
                                                    uiState.systemReport?.deviceId?.let { devId ->
                                                        cloudViewModel?.syncIncidentResolution(inc.id, devId, next)
                                                    }
                                                }
                                            },
                                            onFeedbackMessage = viewModel::emitMessage,
                                            optimizerSupport = uiState.optimizerSupport,
                                            onClearOwnCache = viewModel::clearOwnCache,
                                            onFindTrustedSources = { app ->
                                                navController.navigate(Routes.sources(app.packageName))
                                            },
                                            onAiTroubleshoot = { app ->
                                                navController.navigate(Routes.ai(app.packageName))
                                            },
                                            commandPrefixMode = uiState.settings.commandPrefixMode,
                                            onCommandPrefixModeChange = viewModel::setCommandPrefixMode,
                                            modifier = Modifier.weight(0.55f),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.weight(0.55f).fillMaxSize(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "Select an app to inspect compatibility details.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            } else {
                                AppsListScreen(
                                    uiState = uiState,
                                    loadIcon = viewModel::getAppIcon,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onFilterChange = viewModel::setAppFilter,
                                    onSortChange = viewModel::setSortOrder,
                                    onScanNow = viewModel::triggerManualScan,
                                    onSelectApp = { pkg -> navController.navigate(Routes.detail(pkg)) },
                                )
                            }
                        }

                        composable(Routes.ISSUES) {
                            IssuesScreen(
                                uiState = uiState,
                                loadIcon = viewModel::getAppIcon,
                                onFilterChange = viewModel::setIssueFilter,
                                onOpenLogSheet = {
                                    logSheetTargetPackage = null
                                    isLogSheetOpen = true
                                },
                                onOpenAppDetail = { pkg ->
                                    if (isExpanded) {
                                        viewModel.selectDetailPackage(pkg)
                                        navigateTopLevel(Routes.APPS)
                                    } else {
                                        navController.navigate(Routes.detail(pkg))
                                    }
                                },
                                onToggleResolve = { inc ->
                                    viewModel.toggleIncidentResolved(inc) { next ->
                                        uiState.systemReport?.deviceId?.let { devId ->
                                            cloudViewModel?.syncIncidentResolution(inc.id, devId, next)
                                        }
                                    }
                                },
                                onDeleteIncident = { id ->
                                    viewModel.deleteIncident(id)
                                    uiState.systemReport?.deviceId?.let { devId ->
                                        cloudViewModel?.deleteSyncedIncident(id, devId)
                                    }
                                },
                                onAiTroubleshoot = { pkg, symptom ->
                                    navController.navigate(Routes.ai(pkg, symptom))
                                },
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                uiState = uiState,
                                onThemeChange = { pref ->
                                    viewModel.setThemePreference(pref)
                                    cloudViewModel?.syncPreferences(uiState.settings.copy(themePreference = pref))
                                },
                                onStalenessDaysChange = { days ->
                                    viewModel.setStalenessThresholdDays(days)
                                    cloudViewModel?.syncPreferences(uiState.settings.copy(stalenessThresholdDays = days))
                                },
                                onIncludeSystemAppsChange = { include ->
                                    viewModel.setIncludeSystemApps(include)
                                    cloudViewModel?.syncPreferences(uiState.settings.copy(includeSystemApps = include))
                                },
                                onAutoCheckLibraryUpdatesChange = { enabled ->
                                    viewModel.setAutoCheckLibraryUpdates(enabled)
                                },
                                onLocalAlertsChange = { enabled ->
                                    viewModel.setLocalAlertsEnabled(enabled)
                                    cloudViewModel?.syncPreferences(uiState.settings.copy(localAlertsEnabled = enabled))
                                },
                                onSendSummaryNow = viewModel::sendNotificationSummaryNow,
                                onResetMutedApps = viewModel::resetMutedApps,
                                onClearScanHistory = viewModel::clearScanHistory,
                                onClearOwnCache = viewModel::clearOwnCache,
                                onPermissionDeniedMessage = viewModel::emitMessage,
                                userDisplayName = user?.displayName,
                                userEmail = user?.email,
                                isCloudSignedIn = user != null,
                                isCloudSigningIn = isCloudSigningIn,
                                syncedDevicesState = syncedDevicesState,
                                isCloudSyncing = isCloudSyncing,
                                lastCloudSyncStatus = lastCloudSyncStatus,
                                onEnableCloudSync = ::triggerEnableCloudSync,
                                onShowSyncLimitations = { showLimitationsDialog = true },
                                onSyncDeviceNow = {
                                    cloudViewModel?.syncCurrentDevice(
                                        baseline = uiState.deviceBaseline,
                                        systemReport = uiState.systemReport,
                                        overallScore = uiState.overallHealthScore,
                                        criticalCount = uiState.criticalCount,
                                        watchCount = uiState.watchCount,
                                        stableCount = uiState.stableCount,
                                        totalApps = uiState.apps.size,
                                        onComplete = viewModel::emitMessage,
                                    )
                                },
                                onRemoveSyncedDevice = { devId ->
                                    cloudViewModel?.removeSyncedDevice(devId, viewModel::emitMessage)
                                },
                                onSignOut = {
                                    signOutFromGoogle(credentialManager, scope) {
                                        onAuthStateChanged()
                                        viewModel.emitMessage("Switched to device-only mode.")
                                    }
                                },
                            )
                        }

                        composable(
                            route = Routes.DETAIL_PATTERN,
                            arguments = listOf(navArgument("packageName") { type = NavType.StringType }),
                        ) { entry ->
                            val encoded = entry.arguments?.getString("packageName").orEmpty()
                            val pkg = Uri.decode(encoded)
                            val app = uiState.findApp(pkg)
                            if (app != null) {
                                AppDetailScreen(
                                    app = app,
                                    deviceSdk = uiState.deviceBaseline?.sdkInt ?: Build.VERSION.SDK_INT,
                                    incidents = uiState.incidents.filter { it.packageName == app.packageName },
                                    loadIcon = viewModel::getAppIcon,
                                    showBackButton = true,
                                    onBack = { navController.popBackStack() },
                                    onLogIssueForApp = { target ->
                                        logSheetTargetPackage = target.packageName
                                        isLogSheetOpen = true
                                    },
                                    onToggleMute = viewModel::toggleMuteApp,
                                    onToggleResolveIncident = { inc ->
                                        viewModel.toggleIncidentResolved(inc) { next ->
                                            uiState.systemReport?.deviceId?.let { devId ->
                                                cloudViewModel?.syncIncidentResolution(inc.id, devId, next)
                                            }
                                        }
                                    },
                                    onFeedbackMessage = viewModel::emitMessage,
                                    optimizerSupport = uiState.optimizerSupport,
                                    onClearOwnCache = viewModel::clearOwnCache,
                                    onFindTrustedSources = { target ->
                                        navController.navigate(Routes.sources(target.packageName))
                                    },
                                    onAiTroubleshoot = { target ->
                                        navController.navigate(Routes.ai(target.packageName))
                                    },
                                    commandPrefixMode = uiState.settings.commandPrefixMode,
                                    onCommandPrefixModeChange = viewModel::setCommandPrefixMode,
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.popBackStack()
                                }
                            }
                        }

                        composable(
                            route = Routes.SOURCES_PATTERN,
                            arguments = listOf(navArgument("packageName") { type = NavType.StringType }),
                        ) { entry ->
                            val encoded = entry.arguments?.getString("packageName").orEmpty()
                            val pkg = Uri.decode(encoded)
                            val app = uiState.findApp(pkg)
                            if (app != null) {
                                TrustedSourcesScreen(
                                    app = app,
                                    onBack = { navController.popBackStack() },
                                    onFeedbackMessage = viewModel::emitMessage,
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.popBackStack()
                                }
                            }
                        }

                        composable(
                            route = Routes.AI_PATTERN,
                            arguments = listOf(
                                navArgument("packageName") { type = NavType.StringType },
                                navArgument("symptom") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                            ),
                        ) { entry ->
                            val encodedPkg = entry.arguments?.getString("packageName").orEmpty()
                            val pkg = Uri.decode(encodedPkg)
                            val initialSymptom = entry.arguments?.getString("symptom")?.let { Uri.decode(it) }
                            val app = uiState.findApp(pkg)
                            if (app != null) {
                                TroubleshootAiScreen(
                                    app = app,
                                    baseline = uiState.deviceBaseline,
                                    optimizerSupport = uiState.optimizerSupport,
                                    incidents = uiState.incidents.filter { it.packageName == app.packageName },
                                    loadIcon = viewModel::getAppIcon,
                                    initialSymptom = initialSymptom,
                                    onBack = { navController.popBackStack() },
                                    onFeedbackMessage = viewModel::emitMessage,
                                    commandPrefixMode = uiState.settings.commandPrefixMode,
                                    onCommandPrefixModeChange = viewModel::setCommandPrefixMode,
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.popBackStack()
                                }
                            }
                        }
                    }
                }
            }

            if (isLogSheetOpen) {
                LogIssueBottomSheet(
                    apps = uiState.apps,
                    initialPackageName = logSheetTargetPackage,
                    onDismiss = { isLogSheetOpen = false },
                    onSave = { app, symptom, severity, note ->
                        viewModel.logIncident(app, symptom, severity, note) { insertedId ->
                            val devId = uiState.systemReport?.deviceId
                            val baseline = uiState.deviceBaseline
                            if (devId != null && baseline != null) {
                                cloudViewModel?.syncNewIncident(
                                    localIncidentId = insertedId,
                                    deviceId = devId,
                                    deviceLabel = "${baseline.manufacturer} ${baseline.model}",
                                    app = app,
                                    symptom = symptom,
                                    severity = severity,
                                    note = note,
                                )
                            }
                        }
                        isLogSheetOpen = false
                    },
                )
            }

            if (showLimitationsDialog) {
                SyncLimitationsDialog(
                    onDismiss = { showLimitationsDialog = false },
                    onContinueDeviceOnly = {
                        showLimitationsDialog = false
                        viewModel.setLocalOnlyModeAcknowledged(true)
                        viewModel.emitMessage("Continuing in device-only mode. Enable sync anytime in Settings.")
                    },
                    onEnableCloudSync = {
                        showLimitationsDialog = false
                        triggerEnableCloudSync()
                    },
                )
            }
        }
    }
}

@Composable
private fun ColumnDividerAndNavBar(
    currentRoute: String?,
    criticalCount: Int,
    activeIssueCount: Int,
    onNavigate: (String) -> Unit,
) {
    androidx.compose.foundation.layout.Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            windowInsets = WindowInsets.navigationBars,
        ) {
            TopDestinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onNavigate(dest.route) },
                    icon = {
                        NavIconWithBadge(
                            dest = dest,
                            selected = selected,
                            criticalCount = criticalCount,
                            activeIssueCount = activeIssueCount,
                        )
                    },
                    label = { Text(stringResource(dest.labelRes)) },
                    modifier = Modifier.testTag(dest.tag),
                )
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    dest: NavDestinationItem,
    selected: Boolean,
    criticalCount: Int,
    activeIssueCount: Int,
) {
    val badgeCount = when (dest.route) {
        Routes.APPS -> criticalCount
        Routes.ISSUES -> activeIssueCount
        else -> 0
    }
    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
    val label = stringResource(dest.labelRes)
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (dest.route == Routes.APPS) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                ) {
                    Text(text = if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            },
        ) {
            Icon(imageVector = iconVector, contentDescription = label)
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = label)
    }
}
