package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SyncedDeviceReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val manufacturer: String = "",
    val model: String = "",
    val androidRelease: String = "",
    val sdkInt: Long = 24L,
    val securityPatch: String = "Unknown",
    val overallScore: Long = 100L,
    val criticalCount: Long = 0L,
    val watchCount: Long = 0L,
    val stableCount: Long = 0L,
    val totalApps: Long = 0L,
    val launcherPackage: String = "",
    val launcherName: String = "No Default Set",
    val launcherVersion: String = "—",
    val launcherScore: Long = 100L,
    val launcherCount: Long = 0L,
    val freeStorageMb: Long = 0L,
    val totalStorageMb: Long = 0L,
    val availableMemoryMb: Long = 0L,
    val totalMemoryMb: Long = 0L,
    val lowRamProfile: Boolean = false,
    val legacyOs: Boolean = false,
    val issueCount: Long = 0L,
    val systemIssues: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SyncedIncident(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val deviceLabel: String = "",
    val packageName: String = "",
    val appName: String = "",
    val versionNameAtLog: String = "—",
    val versionCodeAtLog: Long = 0L,
    val symptomType: String = "CRASH",
    val severity: String = "MEDIUM",
    val note: String? = null,
    val resolved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SyncedPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val stalenessThresholdDays: Long = 180L,
    val includeSystemApps: Boolean = true,
    val localAlertsEnabled: Boolean = false,
    val themePreference: String = "DARK",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
