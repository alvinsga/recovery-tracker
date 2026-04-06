package com.example.recoverytracker.data.analysis

import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ln

private data class LinkedDay(
    val recoveryDate: LocalDate,
    val recovery: DailyRecoverySummaryEntity,
    val behavior: DailyBehaviorLogEntity?
)

object InsightAnalyzer {
    private const val DEFAULT_MIN_GROUP_SIZE = 3
    private const val ROLLING_BASELINE_DAYS = 30
    private const val DEFAULT_HRV_WEIGHT = 0.5
    private const val DEFAULT_RHR_WEIGHT = 0.3
    private const val DEFAULT_SLEEP_WEIGHT = 0.2
    private const val DEFAULT_SLEEP_TARGET_HOURS = 8.0
    private const val IMPACT_SCORE_CLAMP_MIN = -25.0
    private const val IMPACT_SCORE_CLAMP_MAX = 25.0

    fun analyze(
        recoverySummaries: List<DailyRecoverySummaryEntity>,
        behaviorLogs: List<DailyBehaviorLogEntity>,
        today: LocalDate,
        analysisStartDate: LocalDate = today.minusDays(29),
        behaviorAssociationsStartDate: LocalDate = analysisStartDate,
        doseResponseStartDate: LocalDate = analysisStartDate,
        riskLikelihoodStartDate: LocalDate = analysisStartDate,
        minGroupSize: Int = DEFAULT_MIN_GROUP_SIZE,
        hrvWeight: Double = DEFAULT_HRV_WEIGHT,
        rhrWeight: Double = DEFAULT_RHR_WEIGHT,
        sleepWeight: Double = DEFAULT_SLEEP_WEIGHT,
        sleepTargetHours: Double = DEFAULT_SLEEP_TARGET_HOURS,
        behaviorDefinitions: List<BehaviorDefinition> = BehaviorType.entries.map(::builtInBehaviorDefinition)
    ): InsightBundle {
        val recoveryByDate = recoverySummaries
            .mapNotNull { summary ->
                parseDate(summary.date)?.let { date -> date to summary }
            }
            .toMap()
        val behaviorByDate = behaviorLogs
            .mapNotNull { log ->
                parseDate(log.date)?.let { date -> date to log }
            }
            .toMap()

        val linkedDaysForComparisons = linkedDaysInRange(
            recoveryByDate = recoveryByDate,
            behaviorByDate = behaviorByDate,
            startDate = behaviorAssociationsStartDate.coerceAtMost(today),
            endDate = today
        )
        val linkedDaysForDoseResponse = linkedDaysInRange(
            recoveryByDate = recoveryByDate,
            behaviorByDate = behaviorByDate,
            startDate = doseResponseStartDate.coerceAtMost(today),
            endDate = today
        )
        val linkedDaysForRiskLikelihood = linkedDaysInRange(
            recoveryByDate = recoveryByDate,
            behaviorByDate = behaviorByDate,
            startDate = riskLikelihoodStartDate.coerceAtMost(today),
            endDate = today
        )

        val comparisons = buildComparisons(
            linkedDays = linkedDaysForComparisons,
            minGroupSize = minGroupSize,
            behaviorDefinitions = behaviorDefinitions
        )
        val behaviorImpactSummaries = buildBehaviorImpactSummaries(
            linkedDays = linkedDaysForComparisons,
            recoveryByDate = recoveryByDate,
            minGroupSize = minGroupSize,
            hrvWeight = hrvWeight,
            rhrWeight = rhrWeight,
            sleepWeight = sleepWeight,
            sleepTargetHours = sleepTargetHours,
            behaviorDefinitions = behaviorDefinitions
        )
        val topInsights = buildTopInsights(comparisons)
        val metricSnapshots = buildMetricSnapshots(recoveryByDate)
        val regressionSignals = buildRegressionSignals(
            linkedDaysForDoseResponse = linkedDaysForDoseResponse,
            linkedDaysForRiskLikelihood = linkedDaysForRiskLikelihood,
            minGroupSize = minGroupSize,
            behaviorDefinitions = behaviorDefinitions
        )

        return InsightBundle(
            topInsights = topInsights,
            metricSnapshots = metricSnapshots,
            behaviorComparisons = comparisons,
            behaviorImpactSummaries = behaviorImpactSummaries,
            regressionSignals = regressionSignals
        )
    }

    private fun linkedDaysInRange(
        recoveryByDate: Map<LocalDate, DailyRecoverySummaryEntity>,
        behaviorByDate: Map<LocalDate, DailyBehaviorLogEntity>,
        startDate: LocalDate,
        endDate: LocalDate
    ): List<LinkedDay> {
        return recoveryByDate.entries
            .filter { (date, _) -> date in startDate..endDate }
            .sortedByDescending { it.key }
            .map { (recoveryDate, recovery) ->
                LinkedDay(
                    recoveryDate = recoveryDate,
                    recovery = recovery,
                    behavior = behaviorByDate[recoveryDate.minusDays(1)]
                )
            }
    }

    private fun buildComparisons(
        linkedDays: List<LinkedDay>,
        minGroupSize: Int,
        behaviorDefinitions: List<BehaviorDefinition>
    ): List<BehaviorMetricComparison> {
        return behaviorDefinitions.flatMap { behavior ->
            RecoveryMetric.entries.map { metric ->
                val samples = linkedDays.mapNotNull { linked ->
                    val exposure = behaviorExposure(behavior, linked.behavior)
                    val outcome = metricValue(metric, linked.recovery) ?: return@mapNotNull null
                    exposure to outcome
                }

                val exposedValues = samples.filter { it.first }.map { it.second }
                val unexposedValues = samples.filter { !it.first }.map { it.second }
                val enough = exposedValues.size >= minGroupSize && unexposedValues.size >= minGroupSize

                if (!enough) {
                    return@map BehaviorMetricComparison(
                        behavior = behavior,
                        metric = metric,
                        exposedAverage = null,
                        unexposedAverage = null,
                        percentDifference = null,
                        exposedCount = exposedValues.size,
                        unexposedCount = unexposedValues.size,
                        enoughData = false
                    )
                }

                val exposedAvg = exposedValues.average()
                val unexposedAvg = unexposedValues.average()
                val percentDiff = if (unexposedAvg == 0.0) null else {
                    ((exposedAvg - unexposedAvg) / unexposedAvg) * 100.0
                }

                BehaviorMetricComparison(
                    behavior = behavior,
                    metric = metric,
                    exposedAverage = exposedAvg,
                    unexposedAverage = unexposedAvg,
                    percentDifference = percentDiff,
                    exposedCount = exposedValues.size,
                    unexposedCount = unexposedValues.size,
                    enoughData = true
                )
            }
        }
    }

    private fun buildBehaviorImpactSummaries(
        linkedDays: List<LinkedDay>,
        recoveryByDate: Map<LocalDate, DailyRecoverySummaryEntity>,
        minGroupSize: Int,
        hrvWeight: Double,
        rhrWeight: Double,
        sleepWeight: Double,
        sleepTargetHours: Double,
        behaviorDefinitions: List<BehaviorDefinition>
    ): List<BehaviorImpactSummary> {
        val recoveryImpactByDate = linkedDays.associate { linked ->
            linked.recoveryDate to computeRecoveryImpactScore(
                recoveryDate = linked.recoveryDate,
                recoveryByDate = recoveryByDate,
                hrvWeight = hrvWeight,
                rhrWeight = rhrWeight,
                sleepWeight = sleepWeight,
                sleepTargetHours = sleepTargetHours
            )
        }

        return behaviorDefinitions.map { behavior ->
            val samples = linkedDays.mapNotNull { linked ->
                val score = recoveryImpactByDate[linked.recoveryDate] ?: return@mapNotNull null
                behaviorExposure(behavior, linked.behavior) to score
            }

            val exposedValues = samples.filter { it.first }.map { it.second }
            val unexposedValues = samples.filter { !it.first }.map { it.second }
            val enoughData = exposedValues.size >= minGroupSize && unexposedValues.size >= minGroupSize

            if (!enoughData) {
                return@map BehaviorImpactSummary(
                    behavior = behavior,
                    impactScore = null,
                    exposedAverageScore = null,
                    unexposedAverageScore = null,
                    exposedCount = exposedValues.size,
                    unexposedCount = unexposedValues.size,
                    enoughData = false
                )
            }

            val exposedAvg = exposedValues.average()
            val unexposedAvg = unexposedValues.average()
            val impact = exposedAvg - unexposedAvg

            BehaviorImpactSummary(
                behavior = behavior,
                impactScore = impact,
                exposedAverageScore = exposedAvg,
                unexposedAverageScore = unexposedAvg,
                exposedCount = exposedValues.size,
                unexposedCount = unexposedValues.size,
                enoughData = true
            )
        }.sortedWith(
            compareByDescending<BehaviorImpactSummary> { it.enoughData }
                .thenByDescending { abs(it.impactScore ?: 0.0) }
                .thenBy { it.behavior.displayName }
        )
    }

    private fun computeRecoveryImpactScore(
        recoveryDate: LocalDate,
        recoveryByDate: Map<LocalDate, DailyRecoverySummaryEntity>,
        hrvWeight: Double,
        rhrWeight: Double,
        sleepWeight: Double,
        sleepTargetHours: Double
    ): Double? {
        val summary = recoveryByDate[recoveryDate] ?: return null
        val hrvToday = summary.hrvRmssdAvgMs ?: return null
        val rhrToday = summary.restingHrAvgBpm ?: return null
        val sleepTodayHours = summary.sleepDurationMinutes?.toDouble()?.div(60.0) ?: return null

        val hrvBaseline = rollingBaseline(recoveryByDate, recoveryDate) { it.hrvRmssdAvgMs } ?: return null
        val rhrBaseline = rollingBaseline(recoveryByDate, recoveryDate) { it.restingHrAvgBpm } ?: return null
        if (hrvBaseline == 0.0 || rhrBaseline == 0.0) return null

        val hrvComponent = (hrvToday - hrvBaseline) / hrvBaseline
        val rhrComponent = -((rhrToday - rhrBaseline) / rhrBaseline)
        val safeSleepTargetHours = sleepTargetHours.takeIf { it > 0.0 } ?: return null
        val sleepComponent = (sleepTodayHours - safeSleepTargetHours) / safeSleepTargetHours

        val score = 100.0 * (
            hrvWeight * hrvComponent +
                rhrWeight * rhrComponent +
                sleepWeight * sleepComponent
            )

        return score.coerceIn(IMPACT_SCORE_CLAMP_MIN, IMPACT_SCORE_CLAMP_MAX)
    }

    private fun rollingBaseline(
        recoveryByDate: Map<LocalDate, DailyRecoverySummaryEntity>,
        recoveryDate: LocalDate,
        extractor: (DailyRecoverySummaryEntity) -> Double?
    ): Double? {
        val values = (1..ROLLING_BASELINE_DAYS).mapNotNull { offset ->
            recoveryByDate[recoveryDate.minusDays(offset.toLong())]?.let(extractor)
        }
        return values.average().takeUnless(Double::isNaN)
    }

    private fun buildTopInsights(comparisons: List<BehaviorMetricComparison>): List<TopInsight> {
        return comparisons
            .asSequence()
            .filter { it.enoughData && it.percentDifference != null }
            .map { comparison ->
                val percent = comparison.percentDifference ?: 0.0
                val percentAbs = abs(percent)
                val strength = percentAbs * ln((comparison.exposedCount + comparison.unexposedCount + 1).toDouble())
                TopInsight(
                    behavior = comparison.behavior,
                    metric = comparison.metric,
                    message = formatTopInsight(comparison),
                    strength = strength
                )
            }
            .sortedByDescending { it.strength }
            .take(3)
            .toList()
    }

    private fun buildMetricSnapshots(
        recoveryByDate: Map<LocalDate, DailyRecoverySummaryEntity>
    ): List<MetricSnapshot> {
        return RecoveryMetric.entries.map { metric ->
            val metricPoints = recoveryByDate
                .mapNotNull { (date, summary) ->
                    metricValue(metric, summary)?.let { value -> date to value }
                }
                .sortedByDescending { it.first }

            val latest = metricPoints.firstOrNull()
            if (latest == null) {
                return@map MetricSnapshot(
                    metric = metric,
                    latestDate = null,
                    latestValue = null,
                    sevenDayAverage = null,
                    sevenDayAbsoluteDiff = null,
                    sevenDayPercentDiff = null,
                    thirtyDayAverage = null,
                    thirtyDayAbsoluteDiff = null,
                    thirtyDayPercentDiff = null
                )
            }

            val sevenDayValues = metricPoints
                .filter { (date, _) -> date in latest.first.minusDays(7)..latest.first.minusDays(1) }
                .map { it.second }
            val thirtyDayValues = metricPoints
                .filter { (date, _) -> date in latest.first.minusDays(30)..latest.first.minusDays(1) }
                .map { it.second }

            val sevenDayAvg = sevenDayValues.average().takeUnless(Double::isNaN)
            val sevenDayAbsoluteDiff = sevenDayAvg?.let { latest.second - it }
            val sevenDayPercentDiff = sevenDayAvg
                ?.takeIf { it != 0.0 }
                ?.let { ((latest.second - it) / it) * 100.0 }
            val thirtyDayAvg = thirtyDayValues.average().takeUnless(Double::isNaN)
            val thirtyDayAbsoluteDiff = thirtyDayAvg?.let { latest.second - it }
            val thirtyDayPercentDiff = thirtyDayAvg
                ?.takeIf { it != 0.0 }
                ?.let { ((latest.second - it) / it) * 100.0 }

            MetricSnapshot(
                metric = metric,
                latestDate = latest.first,
                latestValue = latest.second,
                sevenDayAverage = sevenDayAvg,
                sevenDayAbsoluteDiff = sevenDayAbsoluteDiff,
                sevenDayPercentDiff = sevenDayPercentDiff,
                thirtyDayAverage = thirtyDayAvg,
                thirtyDayAbsoluteDiff = thirtyDayAbsoluteDiff,
                thirtyDayPercentDiff = thirtyDayPercentDiff
            )
        }
    }

    private fun buildRegressionSignals(
        linkedDaysForDoseResponse: List<LinkedDay>,
        linkedDaysForRiskLikelihood: List<LinkedDay>,
        minGroupSize: Int,
        behaviorDefinitions: List<BehaviorDefinition>
    ): List<RegressionSignal> {
        val signals = mutableListOf<RegressionSignal>()

        val linearPredictors = behaviorDefinitions
            .filter { it.inputType != BehaviorInputType.TOGGLE }
            .map { definition ->
                val label = when (definition.id) {
                    builtInBehaviorId(BehaviorType.ALCOHOL) -> "Alcohol units"
                    builtInBehaviorId(BehaviorType.LATE_MEAL) -> "Meal time (hour)"
                    builtInBehaviorId(BehaviorType.CAFFEINE) -> "Last caffeine time (hour)"
                    builtInBehaviorId(BehaviorType.ZONE_TWO_CARDIO) -> "Zone 2 cardio (minutes)"
                    else -> "${definition.displayName} (unit)"
                }
                Triple(definition, label, { behavior: DailyBehaviorLogEntity? ->
                    behaviorNumericValue(definition, behavior)
                })
            }

        linearPredictors.forEach { (_, label, extractor) ->
            RecoveryMetric.entries.forEach { metric ->
                val points = linkedDaysForDoseResponse.mapNotNull { linked ->
                    val x = extractor(linked.behavior) ?: return@mapNotNull null
                    val y = metricValue(metric, linked.recovery) ?: return@mapNotNull null
                    x to y
                }
                val slope = linearSlope(points)
                if (slope != null) {
                    val direction = if (slope >= 0) "higher" else "lower"
                    signals += RegressionSignal(
                        modelLabel = "Linear",
                        message = "$label was associated with ${abs(slope).format(2)} ${metric.unit} $direction ${metric.shortLabel} per +1 unit (n=${points.size}).",
                        sampleSize = points.size
                    )
                }
            }
        }

        val riskBaselines = riskLikelihoodBaselines(linkedDaysForRiskLikelihood)
        behaviorDefinitions.forEach { behavior ->
            RecoveryMetric.entries.forEach { metric ->
                val baseline = riskBaselines[metric] ?: return@forEach
                val counts = logisticStyleCounts(linkedDaysForRiskLikelihood, behavior, metric, baseline)
                val exposedTotal = counts.first + counts.second
                val unexposedTotal = counts.third + counts.fourth
                if (exposedTotal < minGroupSize || unexposedTotal < minGroupSize) return@forEach
                val oddsRatio = oddsRatio(
                    exposedEvent = counts.first.toDouble(),
                    exposedNoEvent = counts.second.toDouble(),
                    unexposedEvent = counts.third.toDouble(),
                    unexposedNoEvent = counts.fourth.toDouble()
                )
                val effectWord = if (oddsRatio >= 1.0) "higher" else "lower"
                val total = exposedTotal + unexposedTotal
                signals += RegressionSignal(
                    modelLabel = "Logistic-style",
                    message = "${behavior.displayName} exposure showed ${oddsRatio.format(2)}x $effectWord odds of unfavorable ${metric.shortLabel} (n=$total).",
                    sampleSize = total
                )
            }
        }

        return signals
            .sortedByDescending { it.sampleSize }
            .take(12)
    }

    private fun riskLikelihoodBaselines(
        linkedDays: List<LinkedDay>
    ): Map<RecoveryMetric, Double> {
        return RecoveryMetric.entries.mapNotNull { metric ->
            val values = linkedDays.mapNotNull { linked -> metricValue(metric, linked.recovery) }
            val avg = values.average().takeUnless(Double::isNaN) ?: return@mapNotNull null
            metric to avg
        }.toMap()
    }

    private fun behaviorExposure(behavior: BehaviorDefinition, log: DailyBehaviorLogEntity?): Boolean {
        val encoded = encodedBehaviorValue(behavior, log) ?: return false
        return when (behavior.inputType) {
            BehaviorInputType.TOGGLE -> encoded.toBooleanStoredValue()
            BehaviorInputType.NUMBER -> encoded.toNumberStoredValue() != null
            BehaviorInputType.TIME -> encoded.toTimeStoredValue() != null
        }
    }

    private fun metricValue(
        metric: RecoveryMetric,
        summary: DailyRecoverySummaryEntity
    ): Double? {
        return when (metric) {
            RecoveryMetric.RESTING_HR -> summary.restingHrAvgBpm
            RecoveryMetric.HRV -> summary.hrvRmssdAvgMs
            RecoveryMetric.SLEEP_DURATION -> summary.sleepDurationMinutes?.toDouble()?.div(60.0)
        }
    }

    private fun formatTopInsight(comparison: BehaviorMetricComparison): String {
        val percent = comparison.percentDifference ?: return "Not enough data."
        val magnitude = abs(percent).format(1)
        val directionWord = if (percent >= 0) "higher" else "lower"
        return "${comparison.behavior.displayName} days were associated with $magnitude% $directionWord ${comparison.metric.shortLabel} based on ${comparison.exposedCount} mornings."
    }

    private fun linearSlope(points: List<Pair<Double, Double>>): Double? {
        if (points.size < 6) return null
        val meanX = points.map { it.first }.average()
        val meanY = points.map { it.second }.average()
        val denominator = points.sumOf { (x, _) -> (x - meanX) * (x - meanX) }
        if (denominator == 0.0) return null
        val numerator = points.sumOf { (x, y) -> (x - meanX) * (y - meanY) }
        return numerator / denominator
    }

    private fun logisticStyleCounts(
        linkedDays: List<LinkedDay>,
        behavior: BehaviorDefinition,
        metric: RecoveryMetric,
        baseline: Double
    ): Quadruple<Int, Int, Int, Int> {
        var exposedEvent = 0
        var exposedNoEvent = 0
        var unexposedEvent = 0
        var unexposedNoEvent = 0

        linkedDays.forEach { linked ->
            val exposure = behaviorExposure(behavior, linked.behavior)
            val outcome = metricValue(metric, linked.recovery) ?: return@forEach
            val unfavorable = when (metric) {
                RecoveryMetric.RESTING_HR -> outcome > baseline
                RecoveryMetric.HRV, RecoveryMetric.SLEEP_DURATION -> outcome < baseline
            }
            if (exposure) {
                if (unfavorable) exposedEvent++ else exposedNoEvent++
            } else {
                if (unfavorable) unexposedEvent++ else unexposedNoEvent++
            }
        }

        return Quadruple(exposedEvent, exposedNoEvent, unexposedEvent, unexposedNoEvent)
    }

    private fun oddsRatio(
        exposedEvent: Double,
        exposedNoEvent: Double,
        unexposedEvent: Double,
        unexposedNoEvent: Double
    ): Double {
        val a = exposedEvent + 0.5
        val b = exposedNoEvent + 0.5
        val c = unexposedEvent + 0.5
        val d = unexposedNoEvent + 0.5
        return (a / b) / (c / d)
    }

    private fun parseDate(raw: String): LocalDate? = runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun behaviorNumericValue(
        behavior: BehaviorDefinition,
        log: DailyBehaviorLogEntity?
    ): Double? {
        val encoded = encodedBehaviorValue(behavior, log) ?: return null
        return when (behavior.inputType) {
            BehaviorInputType.TOGGLE -> encoded.toBooleanStoredValue().let { if (it) 1.0 else 0.0 }
            BehaviorInputType.NUMBER -> encoded.toNumberStoredValue()
            BehaviorInputType.TIME -> encoded.toTimeStoredValue()?.toDouble()
        }
    }

    private fun encodedBehaviorValue(
        behavior: BehaviorDefinition,
        log: DailyBehaviorLogEntity?
    ): String? {
        return log?.customBehaviorStates.decodeCustomBehaviorStates()[behavior.id]
    }

    private fun Double.format(decimals: Int): String = "%.${decimals}f".format(this)
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private fun String?.decodeCustomBehaviorStates(): Map<String, String> {
    if (this.isNullOrBlank()) return emptyMap()
    return this.split("&")
        .mapNotNull { token ->
            val index = token.indexOf('=')
            if (index <= 0 || index >= token.length - 1) return@mapNotNull null
            val key = token.substring(0, index)
            val value = token.substring(index + 1)
            val normalizedKey = runCatching {
                java.net.URLDecoder.decode(key, java.nio.charset.StandardCharsets.UTF_8.name())
            }.getOrNull()?.trim().orEmpty()
            if (normalizedKey.isBlank()) return@mapNotNull null
            normalizedKey to value
        }
        .toMap()
}

private fun String.toBooleanStoredValue(): Boolean {
    return this == "b1" || this == "1" || this.equals("true", ignoreCase = true)
}

private fun String.toNumberStoredValue(): Double? {
    return removePrefix("n").toDoubleOrNull()
}

private fun String.toTimeStoredValue(): Int? {
    return removePrefix("t").toIntOrNull()
}
