package com.example.recoverytracker.data.aggregation

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryAggregatorTest {
    private val zoneId: ZoneId = ZoneId.of("UTC")
    private val day3: LocalDate = LocalDate.of(2026, 4, 6)
    private val day2: LocalDate = day3.minusDays(1)
    private val day1: LocalDate = day3.minusDays(2)
    private val days = listOf(day3, day2, day1)

    @Test
    fun `buildDailySummaries handles empty inputs`() {
        val summaries = RecoveryAggregator.buildDailySummaries(
            daysDescending = days,
            zoneId = zoneId,
            restingHeartRateSamples = emptyList(),
            hrvRmssdSamples = emptyList(),
            sleepSessions = emptyList(),
            syncedAt = Instant.parse("2026-04-06T10:00:00Z")
        )

        assertEquals(3, summaries.size)
        summaries.forEach { summary ->
            assertNull(summary.restingHrAvgBpm)
            assertNull(summary.hrvRmssdAvgMs)
            assertNull(summary.sleepDurationMinutes)
        }
    }

    @Test
    fun `buildDailySummaries averages resting hr and hrv per day`() {
        val summaries = RecoveryAggregator.buildDailySummaries(
            daysDescending = days,
            zoneId = zoneId,
            restingHeartRateSamples = listOf(
                InstantLongSample(Instant.parse("2026-04-06T08:00:00Z"), 50),
                InstantLongSample(Instant.parse("2026-04-06T12:00:00Z"), 60),
                InstantLongSample(Instant.parse("2026-04-05T08:00:00Z"), 70)
            ),
            hrvRmssdSamples = listOf(
                InstantDoubleSample(Instant.parse("2026-04-06T08:00:00Z"), 40.0),
                InstantDoubleSample(Instant.parse("2026-04-06T12:00:00Z"), 44.0)
            ),
            sleepSessions = emptyList(),
            syncedAt = Instant.parse("2026-04-06T10:00:00Z")
        )

        assertEquals(55.0, summaries[0].restingHrAvgBpm ?: Double.NaN, 0.0001)
        assertEquals(42.0, summaries[0].hrvRmssdAvgMs ?: Double.NaN, 0.0001)
        assertEquals(70.0, summaries[1].restingHrAvgBpm ?: Double.NaN, 0.0001)
        assertNull(summaries[1].hrvRmssdAvgMs)
    }

    @Test
    fun `buildDailySummaries splits sleep across midnight`() {
        val summaries = RecoveryAggregator.buildDailySummaries(
            daysDescending = days,
            zoneId = zoneId,
            restingHeartRateSamples = emptyList(),
            hrvRmssdSamples = emptyList(),
            sleepSessions = listOf(
                InstantRangeSample(
                    startTime = Instant.parse("2026-04-05T23:00:00Z"),
                    endTime = Instant.parse("2026-04-06T01:30:00Z")
                )
            ),
            syncedAt = Instant.parse("2026-04-06T10:00:00Z")
        )

        assertEquals(90L, summaries[0].sleepDurationMinutes)
        assertEquals(60L, summaries[1].sleepDurationMinutes)
        assertNull(summaries[2].sleepDurationMinutes)
    }

    @Test
    fun `buildDailySummaries counts only provided sleep intervals`() {
        val summaries = RecoveryAggregator.buildDailySummaries(
            daysDescending = days,
            zoneId = zoneId,
            restingHeartRateSamples = emptyList(),
            hrvRmssdSamples = emptyList(),
            sleepSessions = listOf(
                InstantRangeSample(
                    startTime = Instant.parse("2026-04-06T00:00:00Z"),
                    endTime = Instant.parse("2026-04-06T01:00:00Z")
                ),
                InstantRangeSample(
                    startTime = Instant.parse("2026-04-06T03:00:00Z"),
                    endTime = Instant.parse("2026-04-06T06:00:00Z")
                )
            ),
            syncedAt = Instant.parse("2026-04-06T10:00:00Z")
        )

        assertEquals(240L, summaries[0].sleepDurationMinutes)
        assertNull(summaries[1].sleepDurationMinutes)
        assertNull(summaries[2].sleepDurationMinutes)
    }
}
