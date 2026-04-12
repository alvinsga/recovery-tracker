package com.example.recoverytracker.ui.home

import com.example.recoverytracker.data.analysis.InsightBundle
import com.example.recoverytracker.data.analysis.BehaviorInputType
import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.LocalDate

enum class AnalysisWindowOption(val label: String) {
    DAYS_7("7 days"),
    DAYS_30("30 days"),
    SINCE_START_DATE("Since start date")
}

data class BehaviorDraft(
    val behaviorValues: Map<String, BehaviorValueDraft> = emptyMap()
) {
    companion object {
        const val INITIAL_DEFAULT_LATE_MEAL_TIME_MINUTES = 20 * 60
        const val INITIAL_DEFAULT_CAFFEINE_TIME_MINUTES = 12 * 60
        const val INITIAL_DEFAULT_ZONE_TWO_CARDIO_MINUTES = 30
    }
}

data class BehaviorLibraryDefinition(
    val id: String,
    val name: String,
    val inputType: BehaviorInputType,
    val iconEmoji: String? = null
)

data class BehaviorValueDraft(
    val enabled: Boolean = false,
    val numericInput: String = "",
    val timeMinutes: Int? = null
)

sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class NeedsHealthConnect(
        val message: String
    ) : HomeUiState

    data class Ready(
        val recoverySummaries: List<DailyRecoverySummaryEntity>,
        val insights: InsightBundle,
        val yesterdayBehavior: DailyBehaviorLogEntity?,
        val selectedLogDate: LocalDate,
        val behaviorDraft: BehaviorDraft,
        val behaviorLibrary: List<BehaviorLibraryDefinition>,
        val trackedBehaviorIds: Set<String>,
        val minGroupSize: Int,
        val hrvWeight: Double,
        val rhrWeight: Double,
        val sleepWeight: Double,
        val sleepTargetHours: Double,
        val defaultLateMealTimeMinutes: Int,
        val defaultCaffeineTimeMinutes: Int,
        val analysisStartDate: LocalDate,
        val behaviorAssociationsWindow: AnalysisWindowOption,
        val doseResponseWindow: AnalysisWindowOption,
        val riskLikelihoodWindow: AnalysisWindowOption,
        val grantedPermissions: Set<String>,
        val requiredPermissions: Set<String>,
        val rawData: RawDataUiModel? = null,
        val isRawDataLoading: Boolean = false,
        val rawDataError: String? = null,
        val isRefreshing: Boolean = false,
        val isSavingBehavior: Boolean = false,
        val transientMessage: String? = null
    ) : HomeUiState

    data class Error(
        val message: String
    ) : HomeUiState
}
