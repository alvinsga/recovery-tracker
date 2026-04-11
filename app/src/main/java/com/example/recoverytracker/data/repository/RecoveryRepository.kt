package com.example.recoverytracker.data.repository

import android.net.Uri
import com.example.recoverytracker.data.health.HealthConnectAvailability
import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface RecoveryRepository {
    fun requiredPermissions(): Set<String>
    suspend fun getAvailability(): HealthConnectAvailability
    suspend fun getGrantedPermissions(): Set<String>
    fun hasAllPermissions(grantedPermissions: Set<String>): Boolean
    fun observeRecoveryRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<DailyRecoverySummaryEntity>>
    suspend fun refreshRecentRecovery(days: Long = 35L): Result<Unit>
    fun observeBehaviorByDate(date: LocalDate): Flow<DailyBehaviorLogEntity?>
    fun observeBehaviorRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<DailyBehaviorLogEntity>>
    suspend fun readAllBehaviorLogs(): List<DailyBehaviorLogEntity>
    suspend fun upsertBehavior(entry: DailyBehaviorLogEntity)
    suspend fun upsertBehaviorLogs(entries: List<DailyBehaviorLogEntity>)
    suspend fun readRawHealthConnectData(
        startDate: LocalDate,
        endDate: LocalDate
    ): Result<RawHealthConnectData>
    suspend fun exportDatabase(destination: Uri): Result<Unit>
    suspend fun importDatabase(source: Uri): Result<Unit>
}
