package com.example.recoverytracker.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_behavior_log")
data class DailyBehaviorLogEntity(
    @PrimaryKey val date: String,
    val alcoholEnabled: Boolean? = null,
    val alcoholUnits: Double? = null,
    val lateMealEnabled: Boolean? = null,
    val mealTimeMinutes: Int? = null,
    val highSugar: Boolean? = null,
    // Kept for storage compatibility; app-facing label is "Caffeine".
    val caffeineAfterNoon: Boolean? = null,
    val lastCaffeineTimeMinutes: Int? = null,
    // Kept for storage compatibility; app-facing label is "Cannabis".
    val drugs: Boolean? = null,
    val meditation: Boolean? = null,
    val zoneTwoCardioMinutes: Int? = null,
    val hydration: Boolean? = null,
    val screenUsedBeforeBed: Boolean? = null,
    val magnesium: Boolean? = null,
    val travel: Boolean? = null,
    val customBehaviorStates: String? = null,
    val updatedAtEpochMillis: Long
)
