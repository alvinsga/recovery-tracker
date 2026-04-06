package com.example.recoverytracker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.provider.Settings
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
import androidx.compose.runtime.remember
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
    private companion object {
        const val TAG = "RecoveryTracker"
    }

    private val viewModel: HomeViewModel by viewModels {
        HomeViewModelFactory(
            repository = ServiceLocator.provideRecoveryRepository(applicationContext)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RecoveryTrackerTheme {
                val context = this
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val openHealthConnectSettings: () -> Unit = remember {
                    {
                        runCatching {
                            val launchIntent = context.packageManager
                                .getLaunchIntentForPackage("com.google.android.apps.healthdata")
                                ?: error("Health Connect app launch intent not found")
                            context.startActivity(launchIntent)
                        }.onFailure { firstError ->
                            Log.w(TAG, "Could not launch Health Connect app", firstError)
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:com.google.android.apps.healthdata")
                                    )
                                )
                            }.onFailure { secondError ->
                                Log.w(TAG, "Could not open Health Connect app settings", secondError)
                            }
                        }
                        Unit
                    }
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = PermissionController.createRequestPermissionResultContract()
                ) { grantedPermissions ->
                    Log.d(TAG, "Permission result: $grantedPermissions")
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

                        is HomeUiState.NeedsPermissions -> OnboardingScreen(
                            title = "Permissions Required",
                            message = currentState.message,
                            primaryActionLabel = "Grant Permissions",
                            onPrimaryAction = {
                                Log.d(TAG, "Requesting Health Connect permissions: ${viewModel.requiredPermissions}")
                                permissionLauncher.launch(viewModel.requiredPermissions)
                            },
                            secondaryActionLabel = "Open Health Connect Settings",
                            onSecondaryAction = openHealthConnectSettings
                        )

                        is HomeUiState.Ready -> HomeScreen(
                            summaries = currentState.summaries,
                            isRefreshing = currentState.isRefreshing,
                            onRefresh = viewModel::refresh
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
