package com.example.recoverytracker.data.analysis

import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

private data class LinkedDay(
    val recoveryDate: LocalDate,
    val recovery: DailyRecoverySummaryEntity,
    val behavior: DailyBehaviorLogEntity?
)

private data class RegressionPredictor(
    val behavior: BehaviorDefinition,
    val label: String,
    val valueExtractor: (DailyBehaviorLogEntity?) -> Double,
    val exposureExtractor: (DailyBehaviorLogEntity?) -> Boolean
)

private data class RegressionRow(
    val recoveryDate: LocalDate,
    val features: DoubleArray,
    val outcome: Double,
    val exposures: BooleanArray
)

private data class BinaryRegressionRow(
    val recoveryDate: LocalDate,
    val features: DoubleArray,
    val event: Double,
    val exposures: BooleanArray
)

private data class AdjustedContinuousContrast(
    val exposedAverage: Double,
    val unexposedAverage: Double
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
    private const val REGRESSION_CONTROL_FEATURES = 7 // time trend + 6 day-of-week dummies
    private const val REGRESSION_RIDGE_LAMBDA = 1.0
    private const val LOGISTIC_MAX_ITERATIONS = 40
    private const val LOGISTIC_CONVERGENCE_EPS = 1e-6
    private const val LOGISTIC_MIN_WEIGHT = 1e-6
    private const val LINEAR_MODEL_LABEL = "Linear"
    private const val LOGISTIC_MODEL_LABEL = "Logistic-style"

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
        val predictors = regressionPredictors(behaviorDefinitions)
        if (predictors.isEmpty()) return emptyList()

        val rowsByMetric = RecoveryMetric.entries.associateWith { metric ->
            buildContinuousRegressionRows(
                linkedDays = linkedDays,
                metric = metric,
                predictors = predictors
            )
        }
        val coefficientsByMetric = rowsByMetric.mapValues { (_, rows) ->
            if (rows.isEmpty()) null else fitRidgeLinear(rows)
        }

        return behaviorDefinitions.flatMapIndexed { predictorIndex, behavior ->
            RecoveryMetric.entries.map { metric ->
                val rows = rowsByMetric[metric].orEmpty()
                val featureIndex = predictorIndex + 1
                val exposureCounts = exposureCounts(rows = rows, predictorIndex = predictorIndex)
                val enough = exposureCounts.first >= minGroupSize && exposureCounts.second >= minGroupSize

                if (!enough) {
                    return@map BehaviorMetricComparison(
                        behavior = behavior,
                        metric = metric,
                        exposedAverage = null,
                        unexposedAverage = null,
                        percentDifference = null,
                        exposedCount = exposureCounts.first,
                        unexposedCount = exposureCounts.second,
                        enoughData = false
                    )
                }

                val coefficients = coefficientsByMetric[metric]
                if (coefficients == null || !hasFeatureVariationContinuous(rows, featureIndex)) {
                    return@map BehaviorMetricComparison(
                        behavior = behavior,
                        metric = metric,
                        exposedAverage = null,
                        unexposedAverage = null,
                        percentDifference = null,
                        exposedCount = exposureCounts.first,
                        unexposedCount = exposureCounts.second,
                        enoughData = false
                    )
                }

                val adjustedContrast = adjustedContinuousContrast(
                    rows = rows,
                    coefficients = coefficients,
                    predictorIndex = predictorIndex,
                    featureIndex = featureIndex
                ) ?: return@map BehaviorMetricComparison(
                    behavior = behavior,
                    metric = metric,
                    exposedAverage = null,
                    unexposedAverage = null,
                    percentDifference = null,
                    exposedCount = exposureCounts.first,
                    unexposedCount = exposureCounts.second,
                    enoughData = false
                )

                val exposedAvg = adjustedContrast.exposedAverage
                val unexposedAvg = adjustedContrast.unexposedAverage
                val percentDiff = if (unexposedAvg == 0.0) null else {
                    ((exposedAvg - unexposedAvg) / unexposedAvg) * 100.0
                }

                BehaviorMetricComparison(
                    behavior = behavior,
                    metric = metric,
                    exposedAverage = exposedAvg,
                    unexposedAverage = unexposedAvg,
                    percentDifference = percentDiff,
                    exposedCount = exposureCounts.first,
                    unexposedCount = exposureCounts.second,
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
        val predictors = regressionPredictors(behaviorDefinitions)
        if (predictors.isEmpty()) return emptyList()
        val impactRows = buildImpactRegressionRows(
            linkedDays = linkedDays,
            recoveryImpactByDate = recoveryImpactByDate,
            predictors = predictors
        )
        val coefficients = fitRidgeLinear(impactRows)

        return behaviorDefinitions.mapIndexed { predictorIndex, behavior ->
            val featureIndex = predictorIndex + 1
            val exposureCounts = exposureCounts(rows = impactRows, predictorIndex = predictorIndex)
            val enoughData = exposureCounts.first >= minGroupSize && exposureCounts.second >= minGroupSize

            if (!enoughData) {
                return@mapIndexed BehaviorImpactSummary(
                    behavior = behavior,
                    impactScore = null,
                    exposedAverageScore = null,
                    unexposedAverageScore = null,
                    exposedCount = exposureCounts.first,
                    unexposedCount = exposureCounts.second,
                    enoughData = false
                )
            }

            if (coefficients == null || !hasFeatureVariationContinuous(impactRows, featureIndex)) {
                return@mapIndexed BehaviorImpactSummary(
                    behavior = behavior,
                    impactScore = null,
                    exposedAverageScore = null,
                    unexposedAverageScore = null,
                    exposedCount = exposureCounts.first,
                    unexposedCount = exposureCounts.second,
                    enoughData = false
                )
            }

            val adjustedContrast = adjustedContinuousContrast(
                rows = impactRows,
                coefficients = coefficients,
                predictorIndex = predictorIndex,
                featureIndex = featureIndex
            ) ?: return@mapIndexed BehaviorImpactSummary(
                behavior = behavior,
                impactScore = null,
                exposedAverageScore = null,
                unexposedAverageScore = null,
                exposedCount = exposureCounts.first,
                unexposedCount = exposureCounts.second,
                enoughData = false
            )

            val exposedAvg = adjustedContrast.exposedAverage
            val unexposedAvg = adjustedContrast.unexposedAverage
            val impact = exposedAvg - unexposedAvg

            BehaviorImpactSummary(
                behavior = behavior,
                impactScore = impact,
                exposedAverageScore = exposedAvg,
                unexposedAverageScore = unexposedAvg,
                exposedCount = exposureCounts.first,
                unexposedCount = exposureCounts.second,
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
        val predictors = regressionPredictors(behaviorDefinitions)
        if (predictors.isEmpty()) return emptyList()

        val minimumRowsForModel = maxOf(
            minGroupSize * 2,
            8
        )
        val signals = mutableListOf<RegressionSignal>()

        RecoveryMetric.entries.forEach { metric ->
            val continuousRows = buildContinuousRegressionRows(
                linkedDays = linkedDaysForDoseResponse,
                metric = metric,
                predictors = predictors
            )
            if (continuousRows.size >= minimumRowsForModel) {
                val coefficients = fitRidgeLinear(continuousRows)
                if (coefficients != null) {
                    predictors.forEachIndexed { predictorIndex, predictor ->
                        val featureIndex = predictorIndex + 1
                        if (!hasPredictorSupportContinuous(continuousRows, predictorIndex, minGroupSize)) return@forEachIndexed
                        if (!hasFeatureVariationContinuous(continuousRows, featureIndex)) return@forEachIndexed
                        if (featureIndex !in coefficients.indices) return@forEachIndexed
                        val slope = coefficients[featureIndex]
                        if (!slope.isFinite()) return@forEachIndexed
                        val direction = if (slope >= 0.0) "higher" else "lower"
                        signals += RegressionSignal(
                            modelLabel = LINEAR_MODEL_LABEL,
                            message = "${predictor.label} was associated with ${abs(slope).format(2)} ${metric.unit} $direction ${metric.shortLabel} per +1 unit (n=${continuousRows.size}).",
                            sampleSize = continuousRows.size
                        )
                    }
                }
            }

            val riskBaseline = riskLikelihoodBaseline(linkedDaysForRiskLikelihood, metric)
            if (riskBaseline != null) {
                val binaryRows = buildBinaryRegressionRows(
                    linkedDays = linkedDaysForRiskLikelihood,
                    metric = metric,
                    predictors = predictors,
                    riskBaseline = riskBaseline
                )
                val eventCount = binaryRows.count { it.event > 0.5 }
                if (
                    binaryRows.size >= minimumRowsForModel &&
                    eventCount in 1 until binaryRows.size
                ) {
                    val coefficients = fitRidgeLogistic(binaryRows)
                    if (coefficients != null) {
                        predictors.forEachIndexed { predictorIndex, predictor ->
                            val featureIndex = predictorIndex + 1
                            if (!hasPredictorSupportBinary(binaryRows, predictorIndex, minGroupSize)) return@forEachIndexed
                            if (!hasFeatureVariationBinary(binaryRows, featureIndex)) return@forEachIndexed
                            if (featureIndex !in coefficients.indices) return@forEachIndexed
                            val coefficient = coefficients[featureIndex]
                            if (!coefficient.isFinite()) return@forEachIndexed
                            val oddsRatio = exp(coefficient)
                            if (!oddsRatio.isFinite()) return@forEachIndexed
                            val effectWord = if (oddsRatio >= 1.0) "higher" else "lower"
                            signals += RegressionSignal(
                                modelLabel = LOGISTIC_MODEL_LABEL,
                                message = "${predictor.behavior.displayName} exposure showed ${oddsRatio.format(2)}x $effectWord odds of unfavorable ${metric.shortLabel} (n=${binaryRows.size}).",
                                sampleSize = binaryRows.size
                            )
                        }
                    }
                }
            }
        }

        return signals
            .sortedWith(
                compareByDescending<RegressionSignal> { it.sampleSize }
                    .thenBy { it.modelLabel }
                    .thenBy { it.message }
            )
    }

    private fun regressionPredictors(
        behaviorDefinitions: List<BehaviorDefinition>
    ): List<RegressionPredictor> {
        return behaviorDefinitions.map { behavior ->
            RegressionPredictor(
                behavior = behavior,
                label = regressionPredictorLabel(behavior),
                valueExtractor = { log -> behaviorPredictorValue(behavior, log) },
                exposureExtractor = { log -> behaviorExposure(behavior, log) }
            )
        }
    }

    private fun regressionPredictorLabel(behavior: BehaviorDefinition): String {
        return when (behavior.id) {
            builtInBehaviorId(BehaviorType.ALCOHOL) -> "Alcohol units"
            builtInBehaviorId(BehaviorType.LATE_MEAL) -> "Meal time (hour)"
            builtInBehaviorId(BehaviorType.CAFFEINE) -> "Last caffeine time (hour)"
            builtInBehaviorId(BehaviorType.ZONE_TWO_CARDIO) -> "Zone 2 cardio (minutes)"
            else -> when (behavior.inputType) {
                BehaviorInputType.TOGGLE -> "${behavior.displayName} (on vs off)"
                BehaviorInputType.NUMBER -> "${behavior.displayName} (unit)"
                BehaviorInputType.TIME -> "${behavior.displayName} (hour)"
            }
        }
    }

    private fun buildContinuousRegressionRows(
        linkedDays: List<LinkedDay>,
        metric: RecoveryMetric,
        predictors: List<RegressionPredictor>
    ): List<RegressionRow> {
        val startEpochDay = linkedDays.minOfOrNull { it.recoveryDate.toEpochDay() } ?: return emptyList()

        return linkedDays.mapNotNull { linked ->
            val outcome = metricValue(metric, linked.recovery) ?: return@mapNotNull null
            val dayBeforeRecoveryLog = linked.behavior

            val predictorValues = DoubleArray(predictors.size)
            val exposures = BooleanArray(predictors.size)
            predictors.forEachIndexed { index, predictor ->
                predictorValues[index] = predictor.valueExtractor(dayBeforeRecoveryLog)
                exposures[index] = predictor.exposureExtractor(dayBeforeRecoveryLog)
            }

            RegressionRow(
                recoveryDate = linked.recoveryDate,
                features = buildFeatureVector(
                    predictorValues = predictorValues,
                    trendDays = (linked.recoveryDate.toEpochDay() - startEpochDay).toDouble(),
                    dayOfWeekValue = linked.recoveryDate.dayOfWeek.value
                ),
                outcome = outcome,
                exposures = exposures
            )
        }
    }

    private fun buildBinaryRegressionRows(
        linkedDays: List<LinkedDay>,
        metric: RecoveryMetric,
        predictors: List<RegressionPredictor>,
        riskBaseline: Double
    ): List<BinaryRegressionRow> {
        val startEpochDay = linkedDays.minOfOrNull { it.recoveryDate.toEpochDay() } ?: return emptyList()

        return linkedDays.mapNotNull { linked ->
            val outcome = metricValue(metric, linked.recovery) ?: return@mapNotNull null
            val dayBeforeRecoveryLog = linked.behavior

            val predictorValues = DoubleArray(predictors.size)
            val exposures = BooleanArray(predictors.size)
            predictors.forEachIndexed { index, predictor ->
                predictorValues[index] = predictor.valueExtractor(dayBeforeRecoveryLog)
                exposures[index] = predictor.exposureExtractor(dayBeforeRecoveryLog)
            }

            val unfavorable = when (metric) {
                RecoveryMetric.RESTING_HR -> outcome > riskBaseline
                RecoveryMetric.HRV, RecoveryMetric.SLEEP_DURATION -> outcome < riskBaseline
            }

            BinaryRegressionRow(
                recoveryDate = linked.recoveryDate,
                features = buildFeatureVector(
                    predictorValues = predictorValues,
                    trendDays = (linked.recoveryDate.toEpochDay() - startEpochDay).toDouble(),
                    dayOfWeekValue = linked.recoveryDate.dayOfWeek.value
                ),
                event = if (unfavorable) 1.0 else 0.0,
                exposures = exposures
            )
        }
    }

    private fun buildFeatureVector(
        predictorValues: DoubleArray,
        trendDays: Double,
        dayOfWeekValue: Int
    ): DoubleArray {
        val features = DoubleArray(1 + predictorValues.size + REGRESSION_CONTROL_FEATURES)
        features[0] = 1.0
        predictorValues.forEachIndexed { index, value ->
            features[index + 1] = value
        }

        var cursor = 1 + predictorValues.size
        features[cursor++] = trendDays
        // Monday..Saturday dummies with Sunday as reference category.
        for (day in 1..6) {
            features[cursor++] = if (dayOfWeekValue == day) 1.0 else 0.0
        }
        return features
    }

    private fun buildImpactRegressionRows(
        linkedDays: List<LinkedDay>,
        recoveryImpactByDate: Map<LocalDate, Double?>,
        predictors: List<RegressionPredictor>
    ): List<RegressionRow> {
        val startEpochDay = linkedDays.minOfOrNull { it.recoveryDate.toEpochDay() } ?: return emptyList()

        return linkedDays.mapNotNull { linked ->
            val outcome = recoveryImpactByDate[linked.recoveryDate] ?: return@mapNotNull null
            val dayBeforeRecoveryLog = linked.behavior

            val predictorValues = DoubleArray(predictors.size)
            val exposures = BooleanArray(predictors.size)
            predictors.forEachIndexed { index, predictor ->
                predictorValues[index] = predictor.valueExtractor(dayBeforeRecoveryLog)
                exposures[index] = predictor.exposureExtractor(dayBeforeRecoveryLog)
            }

            RegressionRow(
                recoveryDate = linked.recoveryDate,
                features = buildFeatureVector(
                    predictorValues = predictorValues,
                    trendDays = (linked.recoveryDate.toEpochDay() - startEpochDay).toDouble(),
                    dayOfWeekValue = linked.recoveryDate.dayOfWeek.value
                ),
                outcome = outcome,
                exposures = exposures
            )
        }
    }

    private fun exposureCounts(
        rows: List<RegressionRow>,
        predictorIndex: Int
    ): Pair<Int, Int> {
        var exposedCount = 0
        var unexposedCount = 0
        rows.forEach { row ->
            if (row.exposures[predictorIndex]) exposedCount++ else unexposedCount++
        }
        return exposedCount to unexposedCount
    }

    private fun adjustedContinuousContrast(
        rows: List<RegressionRow>,
        coefficients: DoubleArray,
        predictorIndex: Int,
        featureIndex: Int
    ): AdjustedContinuousContrast? {
        if (rows.isEmpty()) return null
        if (featureIndex !in rows.first().features.indices) return null
        if (featureIndex !in coefficients.indices) return null

        val exposedPredictorValues = rows
            .filter { row -> row.exposures[predictorIndex] }
            .map { row -> row.features[featureIndex] }
        val unexposedPredictorValues = rows
            .filter { row -> !row.exposures[predictorIndex] }
            .map { row -> row.features[featureIndex] }

        val exposedSetting = exposedPredictorValues.average().takeUnless(Double::isNaN) ?: return null
        val unexposedSetting = unexposedPredictorValues.average().takeUnless(Double::isNaN) ?: return null

        var exposedPredictionTotal = 0.0
        var unexposedPredictionTotal = 0.0
        rows.forEach { row ->
            val exposedFeatures = row.features.copyOf()
            exposedFeatures[featureIndex] = exposedSetting
            exposedPredictionTotal += dot(coefficients, exposedFeatures)

            val unexposedFeatures = row.features.copyOf()
            unexposedFeatures[featureIndex] = unexposedSetting
            unexposedPredictionTotal += dot(coefficients, unexposedFeatures)
        }

        return AdjustedContinuousContrast(
            exposedAverage = exposedPredictionTotal / rows.size.toDouble(),
            unexposedAverage = unexposedPredictionTotal / rows.size.toDouble()
        )
    }

    private fun hasPredictorSupportContinuous(
        rows: List<RegressionRow>,
        predictorIndex: Int,
        minGroupSize: Int
    ): Boolean {
        var exposedCount = 0
        var unexposedCount = 0
        rows.forEach { row ->
            if (row.exposures[predictorIndex]) exposedCount++ else unexposedCount++
        }
        return exposedCount >= minGroupSize && unexposedCount >= minGroupSize
    }

    private fun hasPredictorSupportBinary(
        rows: List<BinaryRegressionRow>,
        predictorIndex: Int,
        minGroupSize: Int
    ): Boolean {
        var exposedCount = 0
        var unexposedCount = 0
        rows.forEach { row ->
            if (row.exposures[predictorIndex]) exposedCount++ else unexposedCount++
        }
        return exposedCount >= minGroupSize && unexposedCount >= minGroupSize
    }

    private fun hasFeatureVariationContinuous(rows: List<RegressionRow>, featureIndex: Int): Boolean {
        val firstRow = rows.firstOrNull() ?: return false
        if (featureIndex !in firstRow.features.indices) return false
        val first = firstRow.features[featureIndex]
        return rows.any { abs(it.features[featureIndex] - first) > 1e-9 }
    }

    private fun hasFeatureVariationBinary(rows: List<BinaryRegressionRow>, featureIndex: Int): Boolean {
        val firstRow = rows.firstOrNull() ?: return false
        if (featureIndex !in firstRow.features.indices) return false
        val first = firstRow.features[featureIndex]
        return rows.any { abs(it.features[featureIndex] - first) > 1e-9 }
    }

    private fun fitRidgeLinear(rows: List<RegressionRow>): DoubleArray? {
        val featureCount = rows.firstOrNull()?.features?.size ?: return null
        val xtx = Array(featureCount) { DoubleArray(featureCount) }
        val xty = DoubleArray(featureCount)

        rows.forEach { row ->
            val x = row.features
            val y = row.outcome
            for (i in 0 until featureCount) {
                xty[i] += x[i] * y
                for (j in i until featureCount) {
                    xtx[i][j] += x[i] * x[j]
                }
            }
        }

        for (i in 0 until featureCount) {
            for (j in 0 until i) {
                xtx[i][j] = xtx[j][i]
            }
        }
        for (i in 1 until featureCount) {
            xtx[i][i] += REGRESSION_RIDGE_LAMBDA
        }

        return solveLinearSystem(xtx, xty)
    }

    private fun fitRidgeLogistic(rows: List<BinaryRegressionRow>): DoubleArray? {
        val featureCount = rows.firstOrNull()?.features?.size ?: return null
        var coefficients = DoubleArray(featureCount)

        repeat(LOGISTIC_MAX_ITERATIONS) {
            val xtwx = Array(featureCount) { DoubleArray(featureCount) }
            val xtwz = DoubleArray(featureCount)

            rows.forEach { row ->
                val x = row.features
                val eta = dot(coefficients, x)
                val probability = logisticSigmoid(eta)
                val weight = (probability * (1.0 - probability)).coerceAtLeast(LOGISTIC_MIN_WEIGHT)
                val workingResponse = eta + (row.event - probability) / weight

                for (i in 0 until featureCount) {
                    xtwz[i] += x[i] * weight * workingResponse
                    for (j in i until featureCount) {
                        xtwx[i][j] += x[i] * weight * x[j]
                    }
                }
            }

            for (i in 0 until featureCount) {
                for (j in 0 until i) {
                    xtwx[i][j] = xtwx[j][i]
                }
            }
            for (i in 1 until featureCount) {
                xtwx[i][i] += REGRESSION_RIDGE_LAMBDA
            }

            val next = solveLinearSystem(xtwx, xtwz) ?: return null
            var maxDelta = 0.0
            for (index in coefficients.indices) {
                val delta = abs(next[index] - coefficients[index])
                if (delta > maxDelta) maxDelta = delta
            }
            coefficients = next
            if (maxDelta < LOGISTIC_CONVERGENCE_EPS) {
                return coefficients
            }
        }

        return coefficients
    }

    private fun solveLinearSystem(
        matrix: Array<DoubleArray>,
        rhs: DoubleArray
    ): DoubleArray? {
        val size = rhs.size
        if (matrix.size != size || matrix.any { row -> row.size != size }) return null

        val augmented = Array(size) { row ->
            DoubleArray(size + 1).also { target ->
                for (col in 0 until size) {
                    target[col] = matrix[row][col]
                }
                target[size] = rhs[row]
            }
        }

        for (pivotCol in 0 until size) {
            var pivotRow = pivotCol
            var pivotAbs = abs(augmented[pivotRow][pivotCol])
            for (candidate in (pivotCol + 1) until size) {
                val candidateAbs = abs(augmented[candidate][pivotCol])
                if (candidateAbs > pivotAbs) {
                    pivotAbs = candidateAbs
                    pivotRow = candidate
                }
            }
            if (pivotAbs < 1e-9) return null

            if (pivotRow != pivotCol) {
                val temp = augmented[pivotCol]
                augmented[pivotCol] = augmented[pivotRow]
                augmented[pivotRow] = temp
            }

            val pivot = augmented[pivotCol][pivotCol]
            for (col in pivotCol..size) {
                augmented[pivotCol][col] /= pivot
            }

            for (row in 0 until size) {
                if (row == pivotCol) continue
                val factor = augmented[row][pivotCol]
                if (factor == 0.0) continue
                for (col in pivotCol..size) {
                    augmented[row][col] -= factor * augmented[pivotCol][col]
                }
            }
        }

        return DoubleArray(size) { index -> augmented[index][size] }
    }

    private fun logisticSigmoid(value: Double): Double {
        return if (value >= 0.0) {
            1.0 / (1.0 + exp(-value))
        } else {
            val expValue = exp(value)
            expValue / (1.0 + expValue)
        }
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (i in a.indices) {
            sum += a[i] * b[i]
        }
        return sum
    }

    private fun riskLikelihoodBaseline(
        linkedDays: List<LinkedDay>,
        metric: RecoveryMetric
    ): Double? {
        val values = linkedDays.mapNotNull { linked -> metricValue(metric, linked.recovery) }
        return values.average().takeUnless(Double::isNaN)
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

    private fun parseDate(raw: String): LocalDate? = runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun behaviorPredictorValue(
        behavior: BehaviorDefinition,
        log: DailyBehaviorLogEntity?
    ): Double {
        val encoded = encodedBehaviorValue(behavior, log) ?: return 0.0
        return when (behavior.inputType) {
            BehaviorInputType.TOGGLE -> encoded.toBooleanStoredValue().let { if (it) 1.0 else 0.0 }
            BehaviorInputType.NUMBER -> encoded.toNumberStoredValue() ?: 0.0
            BehaviorInputType.TIME -> (encoded.toTimeStoredValue()?.toDouble() ?: 0.0) / 60.0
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
