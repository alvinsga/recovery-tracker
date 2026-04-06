package com.example.recoverytracker.ui.home

import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity

sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class NeedsHealthConnect(
        val message: String
    ) : HomeUiState

    data class NeedsPermissions(
        val message: String
    ) : HomeUiState

    data class Ready(
        val summaries: List<DailyRecoverySummaryEntity>,
        val isRefreshing: Boolean = false
    ) : HomeUiState

    data class Error(
        val message: String
    ) : HomeUiState
}
