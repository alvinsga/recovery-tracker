package com.example.recoverytracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyRecoverySummaryDao {
    @Query(
        "SELECT * FROM daily_recovery_summary " +
            "WHERE date BETWEEN :startDate AND :endDate " +
            "ORDER BY date DESC"
    )
    fun observeDateRange(
        startDate: String,
        endDate: String
    ): Flow<List<DailyRecoverySummaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(summaries: List<DailyRecoverySummaryEntity>): List<Long>

    @Query("DELETE FROM daily_recovery_summary")
    suspend fun clearAll(): Int

    @Query("DELETE FROM daily_recovery_summary WHERE date BETWEEN :startDate AND :endDate")
    suspend fun clearDateRange(startDate: String, endDate: String): Int
}
