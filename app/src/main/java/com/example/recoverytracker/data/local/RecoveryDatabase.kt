package com.example.recoverytracker.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DailyRecoverySummaryEntity::class, DailyBehaviorLogEntity::class],
    version = 4,
    exportSchema = false
)
abstract class RecoveryDatabase : RoomDatabase() {
    abstract fun dailyRecoverySummaryDao(): DailyRecoverySummaryDao
    abstract fun dailyBehaviorLogDao(): DailyBehaviorLogDao
}
