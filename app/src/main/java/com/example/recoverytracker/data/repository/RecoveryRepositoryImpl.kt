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
import com.example.recoverytracker.data.local.DailyBehaviorLogDao
import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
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
    private val recoveryDao: DailyRecoverySummaryDao,
    private val behaviorDao: DailyBehaviorLogDao,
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

    override fun observeRecoveryRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<DailyRecoverySummaryEntity>> {
        val totalDays = endDate.toEpochDay() - startDate.toEpochDay()
        val daysDescending = (0L..totalDays).map { endDate.minusDays(it) }
        return recoveryDao.observeDateRange(startDate = startDate.toString(), endDate = endDate.toString())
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

    override suspend fun refreshRecentRecovery(days: Long): Result<Unit> = withContext(ioDispatcher) {
        try {
            val availability = getAvailability()
            require(availability == HealthConnectAvailability.AVAILABLE) {
                "Health Connect is unavailable on this device."
            }

            val grantedPermissions = getGrantedPermissions()
            val canReadRestingHeartRate =
                grantedPermissions.contains(HealthConnectConfig.readRestingHeartRatePermission)
            val canReadHrv = grantedPermissions.contains(HealthConnectConfig.readHrvRmssdPermission)
            val canReadSleep = grantedPermissions.contains(HealthConnectConfig.readSleepPermission)

            val today = LocalDate.now(clock.withZone(zoneId))
            val safeDays = days.coerceAtLeast(1L)
            val startDate = today.minusDays(safeDays - 1L)
            val endDateExclusive = today.plusDays(1)
            val startInstant = startDate.atStartOfDay(zoneId).toInstant()
            val endInstant = endDateExclusive.atStartOfDay(zoneId).toInstant()
            val daysDescending = (0L until safeDays).map { today.minusDays(it) }

            val restingHeartRateRecords = if (canReadRestingHeartRate) {
                readRecordsSafely(
                    recordType = RestingHeartRateRecord::class,
                    startInstant = startInstant,
                    endInstant = endInstant
                )
            } else {
                emptyList()
            }
            val hrvRecords = if (canReadHrv) {
                readRecordsSafely(
                    recordType = HeartRateVariabilityRmssdRecord::class,
                    startInstant = startInstant,
                    endInstant = endInstant
                )
            } else {
                emptyList()
            }
            val sleepRecords = if (canReadSleep) {
                readRecordsSafely(
                    recordType = SleepSessionRecord::class,
                    startInstant = startInstant,
                    endInstant = endInstant
                )
            } else {
                emptyList()
            }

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

            recoveryDao.upsertAll(summaries)
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override fun observeBehaviorByDate(date: LocalDate): Flow<DailyBehaviorLogEntity?> {
        return behaviorDao.observeByDate(date.toString())
    }

    override fun observeBehaviorRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<DailyBehaviorLogEntity>> {
        return behaviorDao.observeDateRange(startDate = startDate.toString(), endDate = endDate.toString())
    }

    override suspend fun readAllBehaviorLogs(): List<DailyBehaviorLogEntity> {
        return withContext(ioDispatcher) {
            behaviorDao.readAll()
        }
    }

    override suspend fun upsertBehavior(entry: DailyBehaviorLogEntity) {
        withContext(ioDispatcher) {
            behaviorDao.upsert(entry)
        }
    }

    override suspend fun upsertBehaviorLogs(entries: List<DailyBehaviorLogEntity>) {
        if (entries.isEmpty()) return
        withContext(ioDispatcher) {
            behaviorDao.upsertAll(entries)
        }
    }

    override suspend fun readRawHealthConnectData(
        startDate: LocalDate,
        endDate: LocalDate
    ): Result<RawHealthConnectData> = withContext(ioDispatcher) {
        try {
            val availability = getAvailability()
            require(availability == HealthConnectAvailability.AVAILABLE) {
                "Health Connect is unavailable on this device."
            }

            val grantedPermissions = getGrantedPermissions()
            val canReadRestingHeartRate =
                grantedPermissions.contains(HealthConnectConfig.readRestingHeartRatePermission)
            val canReadHrv = grantedPermissions.contains(HealthConnectConfig.readHrvRmssdPermission)
            val canReadSleep = grantedPermissions.contains(HealthConnectConfig.readSleepPermission)

            val safeEndDate = endDate.coerceAtLeast(startDate)
            val startInstant = startDate.atStartOfDay(zoneId).toInstant()
            val endInstant = safeEndDate.plusDays(1).atStartOfDay(zoneId).toInstant()

            val restingRecords = if (canReadRestingHeartRate) {
                readRecordsSafely(
                    recordType = RestingHeartRateRecord::class,
                    startInstant = startInstant,
                    endInstant = endInstant
                )
            } else {
                emptyList()
            }
            val restingSamples = restingRecords.map { record ->
                RawMetricSample(
                    time = record.time,
                    value = record.beatsPerMinute.toDouble()
                )
            }

            val hrvRecords = if (canReadHrv) {
                readRecordsSafely(
                    recordType = HeartRateVariabilityRmssdRecord::class,
                    startInstant = startInstant,
                    endInstant = endInstant
                )
            } else {
                emptyList()
            }
            val hrvSamples = hrvRecords.map { record ->
                RawMetricSample(
                    time = record.time,
                    value = record.heartRateVariabilityMillis
                )
            }

            val sleepRecords = if (canReadSleep) {
                readRecordsSafely(
                    recordType = SleepSessionRecord::class,
                    startInstant = startInstant,
                    endInstant = endInstant
                )
            } else {
                emptyList()
            }
            val sleepSamples = sleepRecords.map { record ->
                RawSleepSessionSample(
                    startTime = record.startTime,
                    endTime = record.endTime
                )
            }

            Result.success(
                RawHealthConnectData(
                    startDate = startDate,
                    endDate = safeEndDate,
                    restingHeartRateSamples = restingSamples.sortedByDescending { it.time },
                    hrvSamples = hrvSamples.sortedByDescending { it.time },
                    sleepSessions = sleepSamples.sortedByDescending { it.startTime },
                    restingHeartRateOrigins = mapOrigins(records = restingRecords),
                    hrvOrigins = mapOrigins(records = hrvRecords),
                    sleepOrigins = mapOrigins(records = sleepRecords)
                )
            )
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun mapOrigins(records: List<out Record>): List<RawDataOriginCount> {
        return records
            .groupBy { it.metadata.dataOrigin.packageName.ifBlank { "(unknown source)" } }
            .map { (source, sourceRecords) ->
                RawDataOriginCount(
                    sourcePackage = source,
                    count = sourceRecords.size
                )
            }
            .sortedByDescending { it.count }
    }

    private suspend fun <T : Record> readRecordsSafely(
        recordType: KClass<T>,
        startInstant: Instant,
        endInstant: Instant
    ): List<T> {
        return try {
            val allRecords = mutableListOf<T>()
            var nextPageToken: String? = null
            do {
                val response = healthConnectClient.readRecords(
                    ReadRecordsRequest(
                        recordType = recordType,
                        timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant),
                        pageSize = 1000,
                        pageToken = nextPageToken
                    )
                )
                allRecords += response.records
                nextPageToken = response.pageToken
            } while (nextPageToken != null)
            allRecords
        } catch (_: Exception) {
            emptyList()
        }
    }
}
