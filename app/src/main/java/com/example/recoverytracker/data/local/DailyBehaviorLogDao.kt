package com.example.recoverytracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyBehaviorLogDao {
    @Query("SELECT * FROM daily_behavior_log WHERE date = :date LIMIT 1")
    fun observeByDate(date: String): Flow<DailyBehaviorLogEntity?>

    @Query(
        "SELECT * FROM daily_behavior_log " +
            "WHERE date BETWEEN :startDate AND :endDate " +
            "ORDER BY date DESC"
    )
    fun observeDateRange(
        startDate: String,
        endDate: String
    ): Flow<List<DailyBehaviorLogEntity>>

    @Query("SELECT * FROM daily_behavior_log")
    suspend fun readAll(): List<DailyBehaviorLogEntity>

    @Query("DELETE FROM daily_behavior_log")
    suspend fun clearAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DailyBehaviorLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<DailyBehaviorLogEntity>)
}
