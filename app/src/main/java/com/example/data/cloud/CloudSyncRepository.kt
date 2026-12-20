package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.model.AppDiagnostic
import com.example.data.model.DeviceBaseline
import com.example.data.model.IssueSeverity
import com.example.data.model.SymptomType
import com.example.data.model.SystemStabilityReport
import com.example.data.preferences.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeDevices(expectedUid: String): Flow<List<SyncedDeviceReport>> = flow {
        val uid = expectedUid.takeIf { it.isNotBlank() } ?: requireUserId()
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncedDeviceReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeSyncedIncidents(expectedUid: String): Flow<List<SyncedIncident>> = flow {
        val uid = expectedUid.takeIf { it.isNotBlank() } ?: requireUserId()
        val path = "users/$uid/incidents"
        emitAll(
            db.collection("users").document(uid).collection("incidents")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncedIncident::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun syncDeviceReport(
        baseline: DeviceBaseline,
        systemReport: SystemStabilityReport,
        overallScore: Int,
        criticalCount: Int,
        watchCount: Int,
        stableCount: Int,
        totalApps: Int,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/${systemReport.deviceId}"
        return try {
            val uid = requireUserId()
            val safeDeviceId = sanitizeId(systemReport.deviceId)
            val docRef = db.collection("users").document(uid).collection("devices").document(safeDeviceId)
            docPath = docRef.path

            val defaultLauncher = systemReport.installedLaunchers.firstOrNull { it.isDefaultLauncher }
            val commonPayload = mapOf(
                "deviceName" to "${baseline.manufacturer} ${baseline.model}".take(140).ifBlank { "Android Device" },
                "manufacturer" to baseline.manufacturer.take(80).ifBlank { "Unknown" },
                "model" to baseline.model.take(100).ifBlank { "Unknown" },
                "androidRelease" to baseline.androidRelease.take(40).ifBlank { "?" },
                "sdkInt" to baseline.sdkInt.coerceIn(21, 60),
                "securityPatch" to baseline.securityPatch.take(40).ifBlank { "Unknown" },
                "overallScore" to overallScore.coerceIn(0, 100),
                "criticalCount" to criticalCount.coerceIn(0, 5000),
                "watchCount" to watchCount.coerceIn(0, 5000),
                "stableCount" to stableCount.coerceIn(0, 5000),
                "totalApps" to totalApps.coerceIn(0, 5000),
                "launcherPackage" to systemReport.defaultLauncherPackage.orEmpty().take(200),
                "launcherName" to systemReport.defaultLauncherName.take(120).ifBlank { "No Default Set" },
                "launcherVersion" to (defaultLauncher?.versionName ?: "—").take(80).ifBlank { "—" },
                "launcherScore" to (defaultLauncher?.healthScore ?: if (systemReport.defaultLauncherPackage.isNullOrBlank()) 40 else 80).coerceIn(0, 100),
                "launcherCount" to systemReport.installedLaunchers.size.coerceIn(0, 100),
                "freeStorageMb" to systemReport.freeStorageMb.coerceIn(0L, 100_000_000L),
                "totalStorageMb" to systemReport.totalStorageMb.coerceIn(0L, 100_000_000L),
                "availableMemoryMb" to baseline.availableMemoryMb.coerceIn(0L, 10_000_000L),
                "totalMemoryMb" to baseline.totalMemoryMb.coerceIn(0L, 10_000_000L),
                "lowRamProfile" to baseline.isLiteProfile,
                "legacyOs" to baseline.isLegacyOs,
                "issueCount" to systemReport.issuesSummary.size.coerceIn(0, 1000),
                "systemIssues" to systemReport.issuesSummary.take(15).map { it.take(160) },
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(commonPayload).await()
            } else {
                val createPayload = commonPayload + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncNewIncident(
        localIncidentId: Long,
        deviceId: String,
        deviceLabel: String,
        app: AppDiagnostic,
        symptom: SymptomType,
        severity: IssueSeverity,
        note: String,
    ): Result<Unit> {
        val safeDocId = sanitizeId("inc_${deviceId}_$localIncidentId")
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/$safeDocId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("incidents").document(safeDocId)
            docPath = docRef.path
            val trimmedNote = note.trim().take(1000).ifBlank { null }
            val payload = mapOf(
                "userId" to uid,
                "deviceId" to sanitizeId(deviceId),
                "deviceLabel" to deviceLabel.take(140).ifBlank { "Android Device" },
                "packageName" to app.packageName.take(200).ifBlank { "unknown" },
                "appName" to app.appName.take(140).ifBlank { "App" },
                "versionNameAtLog" to app.versionName.take(80).ifBlank { "—" },
                "versionCodeAtLog" to app.versionCode.coerceAtLeast(0L),
                "symptomType" to symptom.name,
                "severity" to severity.name,
                "note" to trimmedNote,
                "resolved" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncIncidentResolution(
        localIncidentId: Long,
        deviceId: String,
        resolved: Boolean,
    ): Result<Unit> {
        val safeDocId = sanitizeId("inc_${deviceId}_$localIncidentId")
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/$safeDocId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("incidents").document(safeDocId)
            docPath = docRef.path
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "resolved" to resolved,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSyncedIncident(
        localIncidentId: Long,
        deviceId: String,
    ): Result<Unit> {
        val safeDocId = sanitizeId("inc_${deviceId}_$localIncidentId")
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/$safeDocId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("incidents").document(safeDocId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPreferences(settings: UserSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/settings"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("settings")
            docPath = docRef.path
            val common = mapOf(
                "stalenessThresholdDays" to settings.stalenessThresholdDays.coerceIn(7, 730),
                "includeSystemApps" to settings.includeSystemApps,
                "localAlertsEnabled" to settings.localAlertsEnabled,
                "themePreference" to settings.themePreference.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (docRef.get().await().exists()) {
                docRef.update(common).await()
            } else {
                docRef.set(common + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSyncedDevice(deviceId: String): Result<Unit> {
        val safeId = sanitizeId(deviceId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("devices").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "default_id" }
    }
}
