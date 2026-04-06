package com.example.recoverytracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = VercelBlack,
    onPrimary = PureWhite,
    secondary = Gray600,
    onSecondary = PureWhite,
    tertiary = DevelopBlue,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = VercelBlack,
    surface = PureWhite,
    onSurface = VercelBlack,
    surfaceVariant = Gray50,
    onSurfaceVariant = Gray600,
    outline = Gray100,
    outlineVariant = Gray100,
    error = ShipRed
)

@Composable
fun RecoveryTrackerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
