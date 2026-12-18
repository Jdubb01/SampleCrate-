package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LibraryTrackEntity::class, ScanHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SampleCrateDatabase : RoomDatabase() {
    abstract fun sampleCrateDao(): SampleCrateDao

    companion object {
        @Volatile
        private var INSTANCE: SampleCrateDatabase? = null

        fun getInstance(context: Context): SampleCrateDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SampleCrateDatabase::class.java,
                    "samplecrate.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
