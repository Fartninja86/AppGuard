package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        StabilityIncidentEntity::class,
        ScanSnapshotEntity::class,
        MutedAppEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppGuardDatabase : RoomDatabase() {
    abstract fun appGuardDao(): AppGuardDao

    companion object {
        @Volatile
        private var INSTANCE: AppGuardDatabase? = null

        fun getInstance(context: Context): AppGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppGuardDatabase::class.java,
                    "appguard_diagnostics.db",
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
