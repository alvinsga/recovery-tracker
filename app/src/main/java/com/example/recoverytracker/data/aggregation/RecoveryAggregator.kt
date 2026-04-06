package com.example.recoverytracker.data.aggregation

import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class InstantLongSample(
    val time: Instant,
    val value: Long
)

data class InstantDoubleSample(
    val time: Instant,
    val value: Double
)

data class InstantRangeSample(
    val startTime: Instant,
    val endTime: Instant
)

object RecoveryAggregator {
    fun buildDailySummaries(
        daysDescending: List<LocalDate>,
        zoneId: ZoneId,
        restingHeartRateSamples: List<InstantLongSample>,
        hrvRmssdSamples: List<InstantDoubleSample>,
        sleepSessions: List<InstantRangeSample>,
        syncedAt: Instant
    ): List<DailyRecoverySummaryEntity> {
        val restingByDay = restingHeartRateSamples
            .groupBy { it.time.atZone(zoneId).toLocalDate() }
            .mapValues { (_, daySamples) ->
                daySamples.map { it.value.toDouble() }.average().takeUnless(Double::isNaN)
            }

        val hrvByDay = hrvRmssdSamples
            .groupBy { it.time.atZone(zoneId).toLocalDate() }
            .mapValues { (_, daySamples) ->
                daySamples.map { it.value }.average().takeUnless(Double::isNaN)
            }

        return daysDescending.map { day ->
            val dayStart = day.atStartOfDay(zoneId).toInstant()
            val dayEnd = day.plusDays(1).atStartOfDay(zoneId).toInstant()

            val sleepMinutes = sleepSessions.sumOf { session ->
                if (session.endTime <= session.startTime) {
                    return@sumOf 0L
                }

                val overlapStart = maxOf(session.startTime, dayStart)
                val overlapEnd = minOf(session.endTime, dayEnd)
                if (overlapEnd <= overlapStart) {
                    0L
                } else {
                    Duration.between(overlapStart, overlapEnd).toMinutes()
                }
            }.takeIf { it > 0L }

            DailyRecoverySummaryEntity(
                date = day.toString(),
                restingHrAvgBpm = restingByDay[day],
                hrvRmssdAvgMs = hrvByDay[day],
                sleepDurationMinutes = sleepMinutes,
                lastSyncedAtEpochMillis = syncedAt.toEpochMilli()
            )
        }
    }
}
