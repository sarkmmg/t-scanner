package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [VehicleEntity::class, DiagnosticScanEntity::class],
    version = 2,
    exportSchema = false
)
abstract class TScannerDatabase : RoomDatabase() {
    abstract fun tScannerDao(): TScannerDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vehicles ADD COLUMN brand TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var INSTANCE: TScannerDatabase? = null

        fun getInstance(context: Context): TScannerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TScannerDatabase::class.java,
                    "tscanner_local.db"
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
