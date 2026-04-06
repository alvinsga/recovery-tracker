package com.example.recoverytracker.data.analysis

import java.time.LocalDate
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class RecoveryMetric(
    val displayName: String,
    val shortLabel: String,
    val unit: String
) {
    RESTING_HR(displayName = "Resting heart rate", shortLabel = "resting heart rate", unit = "bpm"),
    HRV(displayName = "HRV", shortLabel = "HRV", unit = "ms"),
    SLEEP_DURATION(displayName = "Sleep duration", shortLabel = "sleep duration", unit = "hours")
}

enum class BehaviorType(val displayName: String) {
    ALCOHOL("Alcohol"),
    LATE_MEAL("Late meal"),
    HIGH_SUGAR("High sugar"),
    CAFFEINE("Caffeine"),
    CANNABIS("Cannabis"),
    MEDITATION("Meditation"),
    ZONE_TWO_CARDIO("Zone 2 cardio"),
    HYDRATION("Hydration"),
    SCREEN_USED_BEFORE_BED("Screen used before bed"),
    MAGNESIUM("Magnesium"),
    TRAVEL("Travel")
}

enum class BehaviorInputType {
    TOGGLE,
    NUMBER,
    TIME
}

data class BehaviorDefinition(
    val id: String,
    val displayName: String,
    val inputType: BehaviorInputType
)

private const val BUILTIN_PREFIX = "builtin:"
private const val CUSTOM_PREFIX = "custom:"

fun builtInBehaviorId(type: BehaviorType): String = "$BUILTIN_PREFIX${type.name.lowercase(Locale.US)}"

fun customBehaviorId(name: String): String {
    val encoded = URLEncoder.encode(name.trim(), StandardCharsets.UTF_8.name())
    return "$CUSTOM_PREFIX$encoded"
}

fun customBehaviorNameFromId(id: String): String? {
    if (!id.startsWith(CUSTOM_PREFIX)) return null
    val encoded = id.removePrefix(CUSTOM_PREFIX)
    if (encoded.isBlank()) return null
    return runCatching {
        URLDecoder.decode(encoded, StandardCharsets.UTF_8.name())
    }.getOrNull()?.takeIf { it.isNotBlank() }
}

fun builtInBehaviorDefinition(type: BehaviorType): BehaviorDefinition {
    val inputType = when (type) {
        BehaviorType.ALCOHOL -> BehaviorInputType.NUMBER
        BehaviorType.LATE_MEAL, BehaviorType.CAFFEINE -> BehaviorInputType.TIME
        BehaviorType.ZONE_TWO_CARDIO -> BehaviorInputType.NUMBER
        else -> BehaviorInputType.TOGGLE
    }
    return BehaviorDefinition(
        id = builtInBehaviorId(type),
        displayName = type.displayName,
        inputType = inputType
    )
}

data class MetricSnapshot(
    val metric: RecoveryMetric,
    val latestDate: LocalDate?,
    val latestValue: Double?,
    val sevenDayAverage: Double?,
    val sevenDayAbsoluteDiff: Double?,
    val sevenDayPercentDiff: Double?,
    val thirtyDayAverage: Double?,
    val thirtyDayAbsoluteDiff: Double?,
    val thirtyDayPercentDiff: Double?
)

data class BehaviorMetricComparison(
    val behavior: BehaviorDefinition,
    val metric: RecoveryMetric,
    val exposedAverage: Double?,
    val unexposedAverage: Double?,
    val percentDifference: Double?,
    val exposedCount: Int,
    val unexposedCount: Int,
    val enoughData: Boolean
)

data class BehaviorImpactSummary(
    val behavior: BehaviorDefinition,
    val impactScore: Double?,
    val exposedAverageScore: Double?,
    val unexposedAverageScore: Double?,
    val exposedCount: Int,
    val unexposedCount: Int,
    val enoughData: Boolean
)

data class TopInsight(
    val behavior: BehaviorDefinition,
    val metric: RecoveryMetric,
    val message: String,
    val strength: Double
)

data class RegressionSignal(
    val modelLabel: String,
    val message: String,
    val sampleSize: Int
)

data class InsightBundle(
    val topInsights: List<TopInsight>,
    val metricSnapshots: List<MetricSnapshot>,
    val behaviorComparisons: List<BehaviorMetricComparison>,
    val behaviorImpactSummaries: List<BehaviorImpactSummary>,
    val regressionSignals: List<RegressionSignal>
)
