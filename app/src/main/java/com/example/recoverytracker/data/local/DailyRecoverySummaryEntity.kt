package com.example.recoverytracker.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_recovery_summary")
data class DailyRecoverySummaryEntity(
    @PrimaryKey val date: String,
    val restingHrAvgBpm: Double?,
    val hrvRmssdAvgMs: Double?,
    val sleepDurationMinutes: Long?,
    val lastSyncedAtEpochMillis: Long
)
