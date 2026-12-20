package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudSyncRepository
import com.example.data.cloud.SyncedDeviceReport
import com.example.data.cloud.SyncedIncident
import com.example.data.model.AppDiagnostic
import com.example.data.model.DeviceBaseline
import com.example.data.model.IssueSeverity
import com.example.data.model.SymptomType
import com.example.data.model.SystemStabilityReport
import com.example.data.preferences.UserSettings
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudListState<out T> {
    data object Loading : CloudListState<Nothing>
    data class Success<T>(val data: T) : CloudListState<T>
    data class Error(val message: String) : CloudListState<Nothing>
}

class CloudSyncViewModel(
    private val currentUserId: String,
    private val cloudRepository: CloudSyncRepository,
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncStatus = MutableStateFlow<String?>(null)
    val lastSyncStatus: StateFlow<String?> = _lastSyncStatus.asStateFlow()

    val syncedDevicesState: StateFlow<CloudListState<List<SyncedDeviceReport>>> =
        cloudRepository.observeDevices(currentUserId)
            .map<List<SyncedDeviceReport>, CloudListState<List<SyncedDeviceReport>>> { CloudListState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudListState.Error(rootError.message ?: "Failed to load synced devices"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudListState.Loading,
            )

    val syncedIncidentsState: StateFlow<CloudListState<List<SyncedIncident>>> =
        cloudRepository.observeSyncedIncidents(currentUserId)
            .map<List<SyncedIncident>, CloudListState<List<SyncedIncident>>> { CloudListState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudListState.Error(rootError.message ?: "Failed to load synced incidents"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudListState.Loading,
            )

    fun syncCurrentDevice(
        baseline: DeviceBaseline?,
        systemReport: SystemStabilityReport?,
        overallScore: Int,
        criticalCount: Int,
        watchCount: Int,
        stableCount: Int,
        totalApps: Int,
        onComplete: (String) -> Unit = {},
    ) {
        if (baseline == null || systemReport == null || _isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val result = cloudRepository.syncDeviceReport(
                baseline = baseline,
                systemReport = systemReport,
                overallScore = overallScore,
                criticalCount = criticalCount,
                watchCount = watchCount,
                stableCount = stableCount,
                totalApps = totalApps,
            )
            _isSyncing.value = false
            val msg = if (result.isSuccess) {
                "Device synced to your account."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Cloud sync failed."
            }
            _lastSyncStatus.value = msg
            onComplete(msg)
        }
    }

    fun syncNewIncident(
        localIncidentId: Long,
        deviceId: String,
        deviceLabel: String,
        app: AppDiagnostic,
        symptom: SymptomType,
        severity: IssueSeverity,
        note: String,
    ) {
        viewModelScope.launch {
            val result = cloudRepository.syncNewIncident(
                localIncidentId = localIncidentId,
                deviceId = deviceId,
                deviceLabel = deviceLabel,
                app = app,
                symptom = symptom,
                severity = severity,
                note = note,
            )
            if (result.isFailure) {
                _lastSyncStatus.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to sync incident."
            }
        }
    }

    fun syncIncidentResolution(localIncidentId: Long, deviceId: String, resolved: Boolean) {
        viewModelScope.launch {
            cloudRepository.syncIncidentResolution(localIncidentId, deviceId, resolved)
        }
    }

    fun deleteSyncedIncident(localIncidentId: Long, deviceId: String) {
        viewModelScope.launch {
            cloudRepository.deleteSyncedIncident(localIncidentId, deviceId)
        }
    }

    fun syncPreferences(settings: UserSettings) {
        viewModelScope.launch {
            cloudRepository.syncPreferences(settings)
        }
    }

    fun removeSyncedDevice(deviceId: String, onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            val result = cloudRepository.deleteSyncedDevice(deviceId)
            onComplete(
                if (result.isSuccess) "Removed device from cloud sync."
                else result.exceptionOrNull()?.localizedMessage ?: "Failed to remove device.",
            )
        }
    }
}
