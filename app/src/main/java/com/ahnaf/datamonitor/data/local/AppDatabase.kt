package com.ahnaf.datamonitor.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ahnaf.datamonitor.data.local.dao.DataPlanDao
import com.ahnaf.datamonitor.data.local.dao.SimProfileDao
import com.ahnaf.datamonitor.data.local.dao.UsageSessionDao
import com.ahnaf.datamonitor.data.local.dao.WifiProfileDao
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import com.ahnaf.datamonitor.data.local.entity.SimProfile
import com.ahnaf.datamonitor.data.local.entity.UsageSession
import com.ahnaf.datamonitor.data.local.entity.WifiProfile

@Database(
    entities = [SimProfile::class, WifiProfile::class, DataPlan::class, UsageSession::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun simProfileDao(): SimProfileDao
    abstract fun wifiProfileDao(): WifiProfileDao
    abstract fun dataPlanDao(): DataPlanDao
    abstract fun usageSessionDao(): UsageSessionDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "data-monitor.db",
                )
                    .addMigrations(Migration1To2, Migration2To3)
                    // Development only: replace with explicit migrations before release.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }

        private val Migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE data_plans ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE data_plans ADD COLUMN consuming INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE data_plans ADD COLUMN activatedTime INTEGER")
                db.execSQL("UPDATE data_plans SET activatedTime = startTime WHERE active = 1")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_data_plans_connectionType_profileId_active_priority " +
                        "ON data_plans(connectionType, profileId, active, priority)",
                )
            }
        }

        private val Migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE data_plans ADD COLUMN packageName TEXT")
            }
        }
    }
}
