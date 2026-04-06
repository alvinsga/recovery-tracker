package com.example.recoverytracker.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recoverytracker.data.health.HealthConnectAvailability
import com.example.recoverytracker.data.repository.RecoveryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repository: RecoveryRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val requiredPermissions: Set<String> = repository.requiredPermissions()

    private var summariesCollectionJob: Job? = null

    init {
        checkHealthConnectAndLoad()
    }

    fun checkHealthConnectAndLoad() {
        viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            when (repository.getAvailability()) {
                HealthConnectAvailability.AVAILABLE -> {
                    val grantedPermissions = repository.getGrantedPermissions()
                    if (!repository.hasAllPermissions(grantedPermissions)) {
                        stopSummaryCollection()
                        val missingPermissions = repository.requiredPermissions() - grantedPermissions
                        _uiState.value = HomeUiState.NeedsPermissions(
                            message = "Grant Health Connect permissions to continue.\nMissing:\n${missingPermissions.joinToString("\n")}"
                        )
                        return@launch
                    }

                    startSummaryCollectionIfNeeded()
                    refreshData()
                }

                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED -> {
                    stopSummaryCollection()
                    _uiState.value = HomeUiState.NeedsHealthConnect(
                        message = "Health Connect needs an update before this app can read data."
                    )
                }

                HealthConnectAvailability.UNAVAILABLE -> {
                    stopSummaryCollection()
                    _uiState.value = HomeUiState.NeedsHealthConnect(
                        message = "Health Connect is unavailable on this device."
                    )
                }
            }
        }
    }

    fun onPermissionsResult(@Suppress("UNUSED_PARAMETER") grantedPermissions: Set<String>) {
        checkHealthConnectAndLoad()
    }

    fun refresh() {
        viewModelScope.launch {
            refreshData()
        }
    }

    private fun startSummaryCollectionIfNeeded() {
        if (summariesCollectionJob != null) return

        summariesCollectionJob = viewModelScope.launch {
            repository.observeLast3Days().collect { summaries ->
                val refreshing = (_uiState.value as? HomeUiState.Ready)?.isRefreshing ?: false
                _uiState.value = HomeUiState.Ready(
                    summaries = summaries,
                    isRefreshing = refreshing
                )
            }
        }
    }

    private fun stopSummaryCollection() {
        summariesCollectionJob?.cancel()
        summariesCollectionJob = null
    }

    private suspend fun refreshData() {
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(isRefreshing = true)
            } else {
                HomeUiState.Loading
            }
        }

        val result = repository.refreshLast3Days()
        if (result.isFailure) {
            val message = result.exceptionOrNull()?.localizedMessage
                ?: "Could not refresh Health Connect data."
            _uiState.update { current ->
                when (current) {
                    is HomeUiState.Ready -> current.copy(isRefreshing = false)
                    else -> HomeUiState.Error(message)
                }
            }
            return
        }

        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(isRefreshing = false)
            } else {
                current
            }
        }
    }
}
