package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppGuardDao {
    @Query("SELECT * FROM stability_incidents ORDER BY isResolved ASC, createdAt DESC")
    fun observeAllIncidents(): Flow<List<StabilityIncidentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncident(incident: StabilityIncidentEntity): Long

    @Query("UPDATE stability_incidents SET isResolved = :resolved, resolvedAt = :resolvedAt WHERE id = :id")
    suspend fun updateIncidentResolution(id: Long, resolved: Boolean, resolvedAt: Long?)

    @Query("DELETE FROM stability_incidents WHERE id = :id")
    suspend fun deleteIncidentById(id: Long)

    @Query("SELECT * FROM scan_snapshots ORDER BY timestamp DESC LIMIT 20")
    fun observeScanSnapshots(): Flow<List<ScanSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScanSnapshot(snapshot: ScanSnapshotEntity)

    @Query("DELETE FROM scan_snapshots")
    suspend fun clearScanSnapshots()

    @Query("SELECT * FROM muted_apps ORDER BY mutedAt DESC")
    fun observeMutedApps(): Flow<List<MutedAppEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun muteApp(mutedApp: MutedAppEntity)

    @Query("DELETE FROM muted_apps WHERE packageName = :packageName")
    suspend fun unmuteApp(packageName: String)

    @Query("DELETE FROM muted_apps")
    suspend fun clearMutedApps()

    @Query("SELECT * FROM library_baselines")
    suspend fun getAllLibraryBaselines(): List<LibraryBaselineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLibraryBaselines(items: List<LibraryBaselineEntity>)

    @Query("SELECT * FROM library_update_events WHERE isAcknowledged = 0 ORDER BY detectedAt DESC LIMIT 30")
    fun observeActiveLibraryEvents(): Flow<List<LibraryUpdateEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLibraryEvents(events: List<LibraryUpdateEventEntity>)

    @Query("UPDATE library_update_events SET isAcknowledged = 1 WHERE id = :id")
    suspend fun acknowledgeLibraryEvent(id: Long)

    @Query("UPDATE library_update_events SET isAcknowledged = 1")
    suspend fun acknowledgeAllLibraryEvents()

    @Query("DELETE FROM library_update_events")
    suspend fun clearLibraryEvents()
}
