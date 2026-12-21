package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stability_incidents")
data class StabilityIncidentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val versionNameAtLog: String,
    val versionCodeAtLog: Long,
    val symptomType: String,
    val severity: String,
    val note: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isResolved: Boolean = false,
    val resolvedAt: Long? = null,
)

@Entity(tableName = "scan_snapshots")
data class ScanSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val totalApps: Int,
    val criticalCount: Int,
    val watchCount: Int,
    val stableCount: Int,
    val overallScore: Int,
    val deviceSdk: Int,
)

@Entity(tableName = "muted_apps")
data class MutedAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val mutedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "library_baselines")
data class LibraryBaselineEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val versionCode: Long,
    val versionName: String,
    val installerPackageName: String?,
    val lastUpdateTime: Long,
    val lastObservedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "library_update_events")
data class LibraryUpdateEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val eventType: String,
    val previousVersionName: String?,
    val previousVersionCode: Long?,
    val newVersionName: String,
    val newVersionCode: Long?,
    val sourceLabel: String,
    val storeUrl: String,
    val detectedAt: Long = System.currentTimeMillis(),
    val isAcknowledged: Boolean = false,
)
