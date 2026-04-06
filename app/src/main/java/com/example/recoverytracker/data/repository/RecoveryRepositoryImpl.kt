package com.example.recoverytracker.data.repository

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.recoverytracker.data.aggregation.InstantDoubleSample
import com.example.recoverytracker.data.aggregation.InstantLongSample
import com.example.recoverytracker.data.aggregation.InstantRangeSample
import com.example.recoverytracker.data.aggregation.RecoveryAggregator
import com.example.recoverytracker.data.health.HealthConnectAvailability
import com.example.recoverytracker.data.health.HealthConnectConfig
import com.example.recoverytracker.data.local.DailyRecoverySummaryDao
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RecoveryRepositoryImpl(
    context: Context,
    private val dao: DailyRecoverySummaryDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val clock: Clock = Clock.system(zoneId)
) : RecoveryRepository {

    private val appContext = context.applicationContext
    private val healthConnectClient: HealthConnectClient by lazy {
        HealthConnectClient.getOrCreate(appContext)
    }

    override fun requiredPermissions(): Set<String> = HealthConnectConfig.requiredReadPermissions

    override suspend fun getAvailability(): HealthConnectAvailability = withContext(ioDispatcher) {
        when (HealthConnectClient.getSdkStatus(appContext)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    override suspend fun getGrantedPermissions(): Set<String> = withContext(ioDispatcher) {
        try {
            healthConnectClient.permissionController.getGrantedPermissions()
        } catch (_: Exception) {
            emptySet()
        }
    }

    override fun hasAllPermissions(grantedPermissions: Set<String>): Boolean {
        return grantedPermissions.containsAll(requiredPermissions())
    }

    override fun observeLast3Days(): Flow<List<DailyRecoverySummaryEntity>> {
        val today = LocalDate.now(clock.withZone(zoneId))
        val startDate = today.minusDays(2)
        val daysDescending = (0L..2L).map { today.minusDays(it) }

        return dao.observeLast3Days(startDate = startDate.toString(), endDate = today.toString())
            .map { storedRows ->
                val rowsByDate = storedRows.associateBy { it.date }
                daysDescending.map { day ->
                    rowsByDate[day.toString()] ?: DailyRecoverySummaryEntity(
                        date = day.toString(),
                        restingHrAvgBpm = null,
                        hrvRmssdAvgMs = null,
                        sleepDurationMinutes = null,
                        lastSyncedAtEpochMillis = 0L
                    )
                }
            }
    }

    override suspend fun refreshLast3Days(): Result<Unit> = withContext(ioDispatcher) {
        try {
            val availability = getAvailability()
            require(availability == HealthConnectAvailability.AVAILABLE) {
                "Health Connect is unavailable on this device."
            }

            val grantedPermissions = getGrantedPermissions()
            check(hasAllPermissions(grantedPermissions)) {
                "Required Health Connect permissions are missing."
            }

            val today = LocalDate.now(clock.withZone(zoneId))
            val startDate = today.minusDays(2)
            val endDateExclusive = today.plusDays(1)
            val startInstant = startDate.atStartOfDay(zoneId).toInstant()
            val endInstant = endDateExclusive.atStartOfDay(zoneId).toInstant()
            val daysDescending = (0L..2L).map { today.minusDays(it) }

            val restingHeartRateRecords = readRecords(
                recordType = RestingHeartRateRecord::class,
                startInstant = startInstant,
                endInstant = endInstant
            )
            val hrvRecords = readRecords(
                recordType = HeartRateVariabilityRmssdRecord::class,
                startInstant = startInstant,
                endInstant = endInstant
            )
            val sleepRecords = readRecords(
                recordType = SleepSessionRecord::class,
                startInstant = startInstant,
                endInstant = endInstant
            )

            val summaries = RecoveryAggregator.buildDailySummaries(
                daysDescending = daysDescending,
                zoneId = zoneId,
                restingHeartRateSamples = restingHeartRateRecords.map {
                    InstantLongSample(time = it.time, value = it.beatsPerMinute)
                },
                hrvRmssdSamples = hrvRecords.map {
                    InstantDoubleSample(time = it.time, value = it.heartRateVariabilityMillis)
                },
                sleepSessions = sleepRecords.map {
                    InstantRangeSample(startTime = it.startTime, endTime = it.endTime)
                },
                syncedAt = Instant.now(clock)
            )

            dao.upsertAll(summaries)
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun <T : Record> readRecords(
        recordType: KClass<T>,
        startInstant: Instant,
        endInstant: Instant
    ): List<T> {
        return healthConnectClient.readRecords(
            ReadRecordsRequest(
                recordType = recordType,
                timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant)
            )
        ).records
    }
}
