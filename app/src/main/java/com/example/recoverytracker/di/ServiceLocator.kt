package com.example.recoverytracker.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.recoverytracker.data.local.RecoveryDatabase
import com.example.recoverytracker.data.repository.RecoveryRepository
import com.example.recoverytracker.data.repository.RecoveryRepositoryImpl
import com.example.recoverytracker.ui.home.HomeSettingsStore

object ServiceLocator {
    @Volatile
    private var repository: RecoveryRepository? = null
    @Volatile
    private var homeSettingsStore: HomeSettingsStore? = null

    fun provideRecoveryRepository(context: Context): RecoveryRepository {
        return repository ?: synchronized(this) {
            repository ?: buildRepository(context.applicationContext).also { repository = it }
        }
    }

    fun provideHomeSettingsStore(context: Context): HomeSettingsStore {
        return homeSettingsStore ?: synchronized(this) {
            homeSettingsStore ?: HomeSettingsStore(context.applicationContext).also { homeSettingsStore = it }
        }
    }

    private fun buildRepository(appContext: Context): RecoveryRepository {
        val database = Room.databaseBuilder(
            appContext,
            RecoveryDatabase::class.java,
            "recovery_tracker.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

        return RecoveryRepositoryImpl(
            context = appContext,
            database = database,
            recoveryDao = database.dailyRecoverySummaryDao(),
            behaviorDao = database.dailyBehaviorLogDao()
        )
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS daily_behavior_log (
                    date TEXT NOT NULL PRIMARY KEY,
                    alcoholEnabled INTEGER,
                    alcoholUnits REAL,
                    lateMealEnabled INTEGER,
                    mealTimeMinutes INTEGER,
                    highSugar INTEGER,
                    caffeineAfterNoon INTEGER,
                    lastCaffeineTimeMinutes INTEGER,
                    drugs INTEGER,
                    updatedAtEpochMillis INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN meditation INTEGER")
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN zoneTwoCardioMinutes INTEGER")
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN hydration INTEGER")
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN screenUsedBeforeBed INTEGER")
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN magnesium INTEGER")
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN travel INTEGER")
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE daily_behavior_log ADD COLUMN customBehaviorStates TEXT")
        }
    }
}
