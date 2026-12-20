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
