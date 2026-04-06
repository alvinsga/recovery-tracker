package com.example.recoverytracker.data.repository

import com.example.recoverytracker.data.health.HealthConnectAvailability
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import kotlinx.coroutines.flow.Flow

interface RecoveryRepository {
    fun requiredPermissions(): Set<String>
    suspend fun getAvailability(): HealthConnectAvailability
    suspend fun getGrantedPermissions(): Set<String>
    fun hasAllPermissions(grantedPermissions: Set<String>): Boolean
    fun observeLast3Days(): Flow<List<DailyRecoverySummaryEntity>>
    suspend fun refreshLast3Days(): Result<Unit>
}
