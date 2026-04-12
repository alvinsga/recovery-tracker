package com.example.recoverytracker.data.analysis

import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.LocalDate
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightAnalyzerTest {
    @Test
    fun `analyze links behavior D-1 to recovery day D`() {
        val today = LocalDate.of(2026, 4, 6)
        val recovery = listOf(
            recovery("2026-04-06", hrv = 40.0),
            recovery("2026-04-05", hrv = 42.0),
            recovery("2026-04-04", hrv = 44.0),
            recovery("2026-04-03", hrv = 52.0),
            recovery("2026-04-02", hrv = 54.0),
            recovery("2026-04-01", hrv = 56.0)
        )
        val behaviors = listOf(
            behavior("2026-04-05", alcoholEnabled = true),
            behavior("2026-04-04", alcoholEnabled = true),
            behavior("2026-04-03", alcoholEnabled = true),
            behavior("2026-04-02", alcoholEnabled = false),
            behavior("2026-04-01", alcoholEnabled = false),
            behavior("2026-03-31", alcoholEnabled = false)
        )

        val result = InsightAnalyzer.analyze(recovery, behaviors, today)
        val alcoholHrv = result.behaviorComparisons.first {
            it.behavior.id == builtInBehaviorId(BehaviorType.ALCOHOL) && it.metric == RecoveryMetric.HRV
        }

        assertTrue(alcoholHrv.enoughData)
        assertEquals(3, alcoholHrv.exposedCount)
        assertEquals(3, alcoholHrv.unexposedCount)
        assertNotNull(alcoholHrv.percentDifference)
        assertTrue((alcoholHrv.percentDifference ?: 0.0) < 0.0)
    }

    @Test
    fun `analyze uses not enough data when either side smaller than three`() {
        val today = LocalDate.of(2026, 4, 6)
        val recovery = listOf(
            recovery("2026-04-06", restingHr = 60.0),
            recovery("2026-04-05", restingHr = 62.0),
            recovery("2026-04-04", restingHr = 64.0),
            recovery("2026-04-03", restingHr = 66.0)
        )
        val behaviors = listOf(
            behavior("2026-04-05", highSugar = true),
            behavior("2026-04-04", highSugar = true),
            behavior("2026-04-03", highSugar = false),
            behavior("2026-04-02", highSugar = false)
        )

        val result = InsightAnalyzer.analyze(recovery, behaviors, today)
        val sugarRhr = result.behaviorComparisons.first {
            it.behavior.id == builtInBehaviorId(BehaviorType.HIGH_SUGAR) && it.metric == RecoveryMetric.RESTING_HR
        }

        assertFalse(sugarRhr.enoughData)
        assertEquals(2, sugarRhr.exposedCount)
        assertEquals(2, sugarRhr.unexposedCount)
        assertEquals(null, sugarRhr.percentDifference)
    }

    @Test
    fun `analyze computes latest versus previous seven-day average`() {
        val today = LocalDate.of(2026, 4, 8)
        val recovery = listOf(
            recovery("2026-04-08", hrv = 70.0),
            recovery("2026-04-07", hrv = 60.0),
            recovery("2026-04-06", hrv = 60.0),
            recovery("2026-04-05", hrv = 60.0),
            recovery("2026-04-04", hrv = 60.0),
            recovery("2026-04-03", hrv = 60.0),
            recovery("2026-04-02", hrv = 60.0),
            recovery("2026-04-01", hrv = 60.0)
        )

        val result = InsightAnalyzer.analyze(recovery, emptyList(), today)
        val hrvSnapshot = result.metricSnapshots.first { it.metric == RecoveryMetric.HRV }

        assertEquals(70.0, hrvSnapshot.latestValue ?: Double.NaN, 0.0001)
        assertEquals(60.0, hrvSnapshot.sevenDayAverage ?: Double.NaN, 0.0001)
        assertEquals(10.0, hrvSnapshot.sevenDayAbsoluteDiff ?: Double.NaN, 0.0001)
        assertEquals(16.6666, hrvSnapshot.sevenDayPercentDiff ?: Double.NaN, 0.01)
        assertEquals(60.0, hrvSnapshot.thirtyDayAverage ?: Double.NaN, 0.0001)
        assertEquals(10.0, hrvSnapshot.thirtyDayAbsoluteDiff ?: Double.NaN, 0.0001)
        assertEquals(16.6666, hrvSnapshot.thirtyDayPercentDiff ?: Double.NaN, 0.01)
    }

    @Test
    fun `analyze emits regression signals with sufficient data`() {
        val today = LocalDate.of(2026, 4, 10)
        val recovery = (0..11).map { dayOffset ->
            recovery(
                date = today.minusDays(dayOffset.toLong()).toString(),
                hrv = 70.0 - dayOffset
            )
        }
        val behaviors = (1..12).map { offset ->
            val date = today.minusDays(offset.toLong()).toString()
            behavior(
                date = date,
                alcoholEnabled = offset % 2 == 0,
                alcoholUnits = offset.toDouble(),
                caffeine = offset % 3 == 0,
                caffeineTimeMinutes = 12 * 60 + offset
            )
        }

        val result = InsightAnalyzer.analyze(recovery, behaviors, today)
        assertTrue(result.regressionSignals.isNotEmpty())
    }

    @Test
    fun `analyze regression signals isolate behavior effect when correlated predictors co-occur`() {
        val today = LocalDate.of(2026, 7, 31)
        val behaviorRows = (1..90).map { offset ->
            val day = today.minusDays(offset.toLong())
            val highSugar = offset % 2 == 0
            val hydration = highSugar || offset % 5 == 0
            behavior(
                date = day.toString(),
                highSugar = highSugar,
                hydration = hydration
            )
        }
        val recoveryRows = (0..89).map { dayOffset ->
            val behaviorOffset = dayOffset + 1
            val highSugarPreviousDay = behaviorOffset % 2 == 0
            recovery(
                date = today.minusDays(dayOffset.toLong()).toString(),
                hrv = 65.0 + if (highSugarPreviousDay) -8.0 else 0.0,
                restingHr = 60.0,
                sleepMinutes = 8 * 60L
            )
        }

        val result = InsightAnalyzer.analyze(
            recoverySummaries = recoveryRows,
            behaviorLogs = behaviorRows,
            today = today,
            behaviorDefinitions = listOf(
                builtInBehaviorDefinition(BehaviorType.HIGH_SUGAR),
                builtInBehaviorDefinition(BehaviorType.HYDRATION)
            )
        )

        val sugarEffect = signedLinearEffect(
            result = result,
            predictorContains = "High sugar",
            metric = RecoveryMetric.HRV
        )
        val hydrationEffect = signedLinearEffect(
            result = result,
            predictorContains = "Hydration",
            metric = RecoveryMetric.HRV
        )

        assertFalse(sugarEffect.isNaN())
        assertFalse(hydrationEffect.isNaN())
        assertTrue(sugarEffect < -2.0)
        assertTrue(abs(hydrationEffect) < abs(sugarEffect) * 0.6)
    }

    @Test
    fun `analyze D-1 signals capture next-day effect across long window`() {
        val today = LocalDate.of(2026, 7, 31)
        val behaviorRows = (1..90).map { offset ->
            val highSugar = offset % 3 == 0
            behavior(
                date = today.minusDays(offset.toLong()).toString(),
                highSugar = highSugar
            )
        }
        val recoveryRows = (0..89).map { dayOffset ->
            val behaviorOffset = dayOffset + 1
            val highSugarPreviousDay = behaviorOffset % 3 == 0
            recovery(
                date = today.minusDays(dayOffset.toLong()).toString(),
                hrv = 72.0 + if (highSugarPreviousDay) -6.0 else 0.0,
                restingHr = 60.0,
                sleepMinutes = 8 * 60L
            )
        }

        val result = InsightAnalyzer.analyze(
            recoverySummaries = recoveryRows,
            behaviorLogs = behaviorRows,
            today = today,
            behaviorDefinitions = listOf(
                builtInBehaviorDefinition(BehaviorType.HIGH_SUGAR)
            )
        )
        val highSugarEffect = signedLinearEffect(
            result = result,
            predictorContains = "High sugar",
            metric = RecoveryMetric.HRV
        )
        assertFalse(highSugarEffect.isNaN())
        assertTrue(highSugarEffect < -2.0)
    }

    @Test
    fun `analyze treats missing behavior days as unexposed false`() {
        val today = LocalDate.of(2026, 4, 6)
        val recovery = listOf(
            recovery("2026-04-06", restingHr = 70.0),
            recovery("2026-04-05", restingHr = 72.0),
            recovery("2026-04-04", restingHr = 74.0),
            recovery("2026-04-03", restingHr = 60.0),
            recovery("2026-04-02", restingHr = 62.0),
            recovery("2026-04-01", restingHr = 64.0)
        )
        val behaviors = listOf(
            behavior("2026-04-05", highSugar = true),
            behavior("2026-04-04", highSugar = true),
            behavior("2026-04-03", highSugar = true)
            // Missing behavior rows for 2026-04-02, 2026-04-01, 2026-03-31 => should default to false.
        )

        val result = InsightAnalyzer.analyze(recovery, behaviors, today)
        val sugarRhr = result.behaviorComparisons.first {
            it.behavior.id == builtInBehaviorId(BehaviorType.HIGH_SUGAR) && it.metric == RecoveryMetric.RESTING_HR
        }

        assertTrue(sugarRhr.enoughData)
        assertEquals(3, sugarRhr.exposedCount)
        assertEquals(3, sugarRhr.unexposedCount)
    }

    @Test
    fun `analyze computes behavior impact summaries using recovery impact score`() {
        val today = LocalDate.of(2026, 4, 10)
        val startDate = LocalDate.of(2026, 3, 1)

        val poorRecoveryDays = setOf(
            LocalDate.of(2026, 4, 5),
            LocalDate.of(2026, 4, 7),
            LocalDate.of(2026, 4, 9)
        )
        val comparisonDays = setOf(
            LocalDate.of(2026, 4, 5),
            LocalDate.of(2026, 4, 6),
            LocalDate.of(2026, 4, 7),
            LocalDate.of(2026, 4, 8),
            LocalDate.of(2026, 4, 9),
            LocalDate.of(2026, 4, 10)
        )

        val recovery = generateSequence(startDate) { date ->
            if (date.isBefore(today)) date.plusDays(1) else null
        }.takeWhile { !it.isAfter(today) }
            .map { date ->
                if (date in poorRecoveryDays) {
                    recovery(
                        date = date.toString(),
                        restingHr = 70.0,
                        hrv = 40.0,
                        sleepMinutes = 7 * 60L
                    )
                } else if (date in comparisonDays) {
                    recovery(
                        date = date.toString(),
                        restingHr = 55.0,
                        hrv = 60.0,
                        sleepMinutes = 9 * 60L
                    )
                } else {
                    recovery(
                        date = date.toString(),
                        restingHr = 60.0,
                        hrv = 50.0,
                        sleepMinutes = 8 * 60L
                    )
                }
            }
            .toList()

        val behaviors = comparisonDays.map { recoveryDay ->
            val behaviorDate = recoveryDay.minusDays(1)
            val exposed = recoveryDay in poorRecoveryDays
            behavior(
                date = behaviorDate.toString(),
                alcoholEnabled = exposed
            )
        }

        val result = InsightAnalyzer.analyze(
            recoverySummaries = recovery,
            behaviorLogs = behaviors,
            today = today,
            behaviorAssociationsStartDate = LocalDate.of(2026, 4, 4)
        )

        val alcoholImpact = result.behaviorImpactSummaries.first {
            it.behavior.id == builtInBehaviorId(BehaviorType.ALCOHOL)
        }
        assertTrue(alcoholImpact.enoughData)
        assertEquals(3, alcoholImpact.exposedCount)
        assertEquals(4, alcoholImpact.unexposedCount)
        assertTrue((alcoholImpact.impactScore ?: 0.0) < 0.0)

        val sugarImpact = result.behaviorImpactSummaries.first {
            it.behavior.id == builtInBehaviorId(BehaviorType.HIGH_SUGAR)
        }
        assertFalse(sugarImpact.enoughData)
    }

    private fun recovery(
        date: String,
        restingHr: Double? = null,
        hrv: Double? = null,
        sleepMinutes: Long? = null
    ): DailyRecoverySummaryEntity {
        return DailyRecoverySummaryEntity(
            date = date,
            restingHrAvgBpm = restingHr,
            hrvRmssdAvgMs = hrv,
            sleepDurationMinutes = sleepMinutes,
            lastSyncedAtEpochMillis = 0L
        )
    }

    private fun behavior(
        date: String,
        alcoholEnabled: Boolean? = null,
        alcoholUnits: Double? = null,
        lateMealEnabled: Boolean? = null,
        mealTimeMinutes: Int? = null,
        highSugar: Boolean? = null,
        caffeine: Boolean? = null,
        caffeineTimeMinutes: Int? = null,
        cannabis: Boolean? = null,
        hydration: Boolean? = null
    ): DailyBehaviorLogEntity {
        val states = mutableMapOf<String, String>()
        if (alcoholEnabled == true) {
            states[builtInBehaviorId(BehaviorType.ALCOHOL)] = "n${alcoholUnits ?: 1.0}"
        }
        if (lateMealEnabled == true) {
            states[builtInBehaviorId(BehaviorType.LATE_MEAL)] = "t${mealTimeMinutes ?: 0}"
        }
        if (highSugar == true) {
            states[builtInBehaviorId(BehaviorType.HIGH_SUGAR)] = "b1"
        }
        if (caffeine == true) {
            states[builtInBehaviorId(BehaviorType.CAFFEINE)] = "t${caffeineTimeMinutes ?: (12 * 60)}"
        }
        if (cannabis == true) {
            states[builtInBehaviorId(BehaviorType.CANNABIS)] = "b1"
        }
        if (hydration == true) {
            states[builtInBehaviorId(BehaviorType.HYDRATION)] = "b1"
        }

        return DailyBehaviorLogEntity(
            date = date,
            customBehaviorStates = states.encodeCustomBehaviorStates(),
            updatedAtEpochMillis = 0L
        )
    }

    private fun signedLinearEffect(
        result: InsightBundle,
        predictorContains: String,
        metric: RecoveryMetric
    ): Double {
        val signal = result.regressionSignals.firstOrNull { signal ->
            signal.modelLabel == "Linear" &&
                signal.message.contains(predictorContains, ignoreCase = true) &&
                signal.message.contains(metric.shortLabel, ignoreCase = true)
        } ?: return Double.NaN

        val match = Regex("associated with (\\d+(?:\\.\\d+)?) [a-zA-Z]+ (higher|lower) ")
            .find(signal.message) ?: return Double.NaN
        val magnitude = match.groupValues[1].toDoubleOrNull() ?: return Double.NaN
        val direction = match.groupValues[2].lowercase(Locale.US)
        return if (direction == "higher") magnitude else -magnitude
    }
}

private fun Map<String, String>.encodeCustomBehaviorStates(): String? {
    if (isEmpty()) return null
    return entries
        .sortedBy { it.key.lowercase(Locale.US) }
        .joinToString("&") { (key, value) ->
            val encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8.name())
            "$encodedKey=$value"
        }
        .ifBlank { null }
}
