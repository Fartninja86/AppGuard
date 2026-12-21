package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        StabilityIncidentEntity::class,
        ScanSnapshotEntity::class,
        MutedAppEntity::class,
        LibraryBaselineEntity::class,
        LibraryUpdateEventEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppGuardDatabase : RoomDatabase() {
    abstract fun appGuardDao(): AppGuardDao

    companion object {
        @Volatile
        private var INSTANCE: AppGuardDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `library_baselines` (
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `versionCode` INTEGER NOT NULL,
                        `versionName` TEXT NOT NULL,
                        `installerPackageName` TEXT,
                        `lastUpdateTime` INTEGER NOT NULL,
                        `lastObservedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`packageName`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `library_update_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `previousVersionName` TEXT,
                        `previousVersionCode` INTEGER,
                        `newVersionName` TEXT NOT NULL,
                        `newVersionCode` INTEGER,
                        `sourceLabel` TEXT NOT NULL,
                        `storeUrl` TEXT NOT NULL,
                        `detectedAt` INTEGER NOT NULL,
                        `isAcknowledged` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        fun getInstance(context: Context): AppGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppGuardDatabase::class.java,
                    "appguard_diagnostics.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
