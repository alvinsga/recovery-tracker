package com.example.recoverytracker

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recoverytracker.di.ServiceLocator
import com.example.recoverytracker.ui.home.HomeScreen
import com.example.recoverytracker.ui.home.HomeUiState
import com.example.recoverytracker.ui.home.HomeViewModel
import com.example.recoverytracker.ui.home.HomeViewModelFactory
import com.example.recoverytracker.ui.onboarding.OnboardingScreen
import com.example.recoverytracker.ui.theme.RecoveryTrackerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels {
        HomeViewModelFactory(
            repository = ServiceLocator.provideRecoveryRepository(applicationContext),
            homeSettingsStore = ServiceLocator.provideHomeSettingsStore(applicationContext)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RecoveryTrackerTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = PermissionController.createRequestPermissionResultContract()
                ) { grantedPermissions ->
                    viewModel.onPermissionsResult(grantedPermissions)
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { _ ->
                    when (val currentState = uiState) {
                        HomeUiState.Loading -> LoadingScreen()
                        is HomeUiState.NeedsHealthConnect -> OnboardingScreen(
                            title = "Health Connect Required",
                            message = currentState.message,
                            primaryActionLabel = "Retry",
                            onPrimaryAction = viewModel::checkHealthConnectAndLoad
                        )

                        is HomeUiState.Ready -> HomeScreen(
                            state = currentState,
                            onRefresh = viewModel::refresh,
                            onRequestPermissions = {
                                permissionLauncher.launch(viewModel.requiredPermissions)
                            },
                            onDismissMessage = viewModel::dismissMessage,
                            onSelectLogDate = viewModel::selectLogDate,
                            onMoveLogDate = viewModel::moveLogDateBy,
                            onBehaviorSelectedChange = viewModel::setBehaviorSelected,
                            onBehaviorNumericChange = viewModel::setBehaviorNumericInput,
                            onBehaviorTimeChange = viewModel::setBehaviorTimeMinutes,
                            onLogTabSelected = viewModel::showTodayLogDate,
                            onLogTabExit = viewModel::flushPendingBehaviorSave,
                            onSelectAnalysisStartDate = viewModel::setAnalysisStartDate,
                            onBehaviorAssociationsWindowChange = viewModel::setBehaviorAssociationsWindow,
                            onDoseResponseWindowChange = viewModel::setDoseResponseWindow,
                            onRiskLikelihoodWindowChange = viewModel::setRiskLikelihoodWindow,
                            onMinGroupSizeChange = viewModel::setMinGroupSize,
                            onHrvWeightChange = viewModel::setHrvWeight,
                            onRhrWeightChange = viewModel::setRhrWeight,
                            onSleepWeightChange = viewModel::setSleepWeight,
                            onSleepTargetHoursChange = viewModel::setSleepTargetHours,
                            onDefaultLateMealTimeMinutesChange = viewModel::setDefaultLateMealTimeMinutes,
                            onDefaultCaffeineTimeMinutesChange = viewModel::setDefaultCaffeineTimeMinutes,
                            onBehaviorTrackedChange = viewModel::setBehaviorTracked,
                            onAddBehavior = viewModel::addBehavior,
                            onRemoveBehavior = viewModel::removeBehavior,
                            onLoadRawData = viewModel::loadRawHealthConnectData
                        )

                        is HomeUiState.Error -> OnboardingScreen(
                            title = "Something Went Wrong",
                            message = currentState.message,
                            primaryActionLabel = "Try Again",
                            onPrimaryAction = viewModel::checkHealthConnectAndLoad
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Scaffold(modifier = Modifier.fillMaxSize()) { _ ->
        CircularProgressIndicator(
            modifier = Modifier
                .fillMaxSize()
                .wrapContentSize(align = Alignment.Center)
        )
    }
}
