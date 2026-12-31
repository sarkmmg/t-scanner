package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [VehicleEntity::class, DiagnosticScanEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TScannerDatabase : RoomDatabase() {
    abstract fun tScannerDao(): TScannerDao

    companion object {
        @Volatile
        private var INSTANCE: TScannerDatabase? = null

        fun getInstance(context: Context): TScannerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TScannerDatabase::class.java,
                    "tscanner_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
