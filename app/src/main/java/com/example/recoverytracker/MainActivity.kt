package com.example.recoverytracker

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.view.WindowInsetsControllerCompat
import com.example.recoverytracker.di.ServiceLocator
import com.example.recoverytracker.ui.home.HomeScreen
import com.example.recoverytracker.ui.home.HomeUiState
import com.example.recoverytracker.ui.home.HomeViewModel
import com.example.recoverytracker.ui.home.HomeViewModelFactory
import com.example.recoverytracker.ui.onboarding.OnboardingScreen
import com.example.recoverytracker.ui.theme.RecoveryTrackerTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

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
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        setContent {
            RecoveryTrackerTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = PermissionController.createRequestPermissionResultContract()
                ) { grantedPermissions ->
                    viewModel.onPermissionsResult(grantedPermissions)
                }
                val exportDatabaseLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/vnd.sqlite3")
                ) { uri ->
                    if (uri != null) {
                        viewModel.exportDatabase(uri)
                    }
                }
                val importDatabaseLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.importDatabase(uri)
                    }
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
                            onUpdateBehavior = viewModel::updateBehavior,
                            onRemoveBehavior = viewModel::removeBehavior,
                            onLoadRawData = viewModel::loadRawHealthConnectData,
                            onExportDatabase = {
                                val backupDate = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                                exportDatabaseLauncher.launch("recovery-tracker-backup-$backupDate.sqlite")
                            },
                            onImportDatabase = {
                                importDatabaseLauncher.launch(
                                    arrayOf(
                                        "application/vnd.sqlite3",
                                        "application/x-sqlite3",
                                        "application/octet-stream",
                                        "*/*"
                                    )
                                )
                            }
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
