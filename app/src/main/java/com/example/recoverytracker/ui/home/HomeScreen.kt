package com.example.recoverytracker.ui.home

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.recoverytracker.data.analysis.BehaviorMetricComparison
import com.example.recoverytracker.data.analysis.BehaviorImpactSummary
import com.example.recoverytracker.data.analysis.BehaviorInputType
import com.example.recoverytracker.data.analysis.BehaviorType
import com.example.recoverytracker.data.analysis.MetricSnapshot
import com.example.recoverytracker.data.analysis.RecoveryMetric
import com.example.recoverytracker.data.analysis.RegressionSignal
import com.example.recoverytracker.data.analysis.builtInBehaviorId
import com.example.recoverytracker.data.health.HealthConnectConfig
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import com.example.recoverytracker.ui.theme.BadgeBlueBg
import com.example.recoverytracker.ui.theme.BadgeBlueText
import com.example.recoverytracker.ui.theme.Gray100
import com.example.recoverytracker.ui.theme.Gray500
import com.example.recoverytracker.ui.theme.Gray600
import com.example.recoverytracker.ui.theme.MetricCautionAmber
import com.example.recoverytracker.ui.theme.MetricNegativeRed
import com.example.recoverytracker.ui.theme.MetricPositiveGreen
import com.example.recoverytracker.ui.theme.PureWhite
import com.example.recoverytracker.ui.theme.VercelBlack
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val BEHAVIOR_IMPACT_VISUAL_RANGE = 25.0

private enum class DashboardTab(
    val label: String,
    val icon: ImageVector
) {
    HOME("Home", Icons.Outlined.Home),
    LOG("Log", Icons.Outlined.Edit),
    TRENDS("Trends", Icons.Outlined.ShowChart),
    SIGNALS("Signals", Icons.Outlined.ShowChart),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

private enum class SettingsSubPage {
    ROOT,
    ANALYTICS_SETTINGS,
    BEHAVIOR_LIBRARY,
    MODEL_PARAMETERS,
    DATABASE_BACKUP,
    HEALTH_CONNECT_RAW_DATA
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState.Ready,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onDismissMessage: () -> Unit,
    onSelectLogDate: (LocalDate) -> Unit,
    onMoveLogDate: (Long) -> Unit,
    onBehaviorSelectedChange: (String, Boolean) -> Unit,
    onBehaviorNumericChange: (String, String) -> Unit,
    onBehaviorTimeChange: (String, Int) -> Unit,
    onLogTabSelected: () -> Unit,
    onLogTabExit: () -> Unit,
    onSelectAnalysisStartDate: (LocalDate) -> Unit,
    onBehaviorAssociationsWindowChange: (AnalysisWindowOption) -> Unit,
    onDoseResponseWindowChange: (AnalysisWindowOption) -> Unit,
    onRiskLikelihoodWindowChange: (AnalysisWindowOption) -> Unit,
    onMinGroupSizeChange: (String) -> Unit,
    onHrvWeightChange: (String) -> Unit,
    onRhrWeightChange: (String) -> Unit,
    onSleepWeightChange: (String) -> Unit,
    onSleepTargetHoursChange: (String) -> Unit,
    onDefaultLateMealTimeMinutesChange: (Int) -> Unit,
    onDefaultCaffeineTimeMinutesChange: (Int) -> Unit,
    onBehaviorTrackedChange: (String, Boolean) -> Unit,
    onAddBehavior: (String, BehaviorInputType) -> Unit,
    onUpdateBehavior: (String, String, BehaviorInputType, String) -> Unit,
    onRemoveBehavior: (String) -> Unit,
    onLoadRawData: () -> Unit,
    onExportDatabase: () -> Unit,
    onImportDatabase: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(DashboardTab.HOME) }
    val effectiveSelectedTab = if (selectedTab == DashboardTab.SIGNALS) {
        DashboardTab.TRENDS
    } else {
        selectedTab
    }
    val missingPermissions = remember(state.requiredPermissions, state.grantedPermissions) {
        state.requiredPermissions - state.grantedPermissions
    }

    val switchTab: (DashboardTab) -> Unit = { nextTab ->
        if (selectedTab == DashboardTab.LOG && nextTab != DashboardTab.LOG) {
            onLogTabExit()
        }
        if (nextTab == DashboardTab.LOG) {
            onLogTabSelected()
        }
        selectedTab = nextTab
    }

    Scaffold(
        containerColor = PureWhite,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite,
                    titleContentColor = VercelBlack
                ),
                title = { Text("Recovery Tracker", style = MaterialTheme.typography.titleMedium) }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = PureWhite,
                tonalElevation = 0.dp,
                windowInsets = NavigationBarDefaults.windowInsets
            ) {
                DashboardTab.entries
                    .filterNot { it == DashboardTab.SIGNALS }
                    .forEach { tab ->
                    NavigationBarItem(
                        selected = effectiveSelectedTab == tab,
                        onClick = { switchTab(tab) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = VercelBlack,
                            selectedTextColor = VercelBlack,
                            indicatorColor = BadgeBlueBg,
                            unselectedIconColor = Gray500,
                            unselectedTextColor = Gray500
                        ),
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            if (missingPermissions.isNotEmpty()) {
                InfoMessageCard(
                    message = "Some Health Connect permissions are missing. You can still use local logging and insights based on available metrics."
                ) {
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VercelBlack,
                            contentColor = PureWhite
                        )
                    ) { Text("Grant permissions", style = MaterialTheme.typography.labelLarge) }
                }
            }

            state.transientMessage?.let { message ->
                InfoMessageCard(message = message) {
                    TextButton(
                        onClick = onDismissMessage,
                        colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack)
                    ) { Text("Dismiss", style = MaterialTheme.typography.labelLarge) }
                }
            }

            when (effectiveSelectedTab) {
                DashboardTab.HOME -> HomeTabContent(
                    state = state,
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh
                )
                DashboardTab.LOG -> LogTabContent(
                    state = state,
                    onSelectLogDate = onSelectLogDate,
                    onMoveLogDate = onMoveLogDate,
                    onBehaviorSelectedChange = onBehaviorSelectedChange,
                    onBehaviorNumericChange = onBehaviorNumericChange,
                    onBehaviorTimeChange = onBehaviorTimeChange
                )

                DashboardTab.TRENDS -> TrendsTabContent(
                    state = state,
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh
                )
                DashboardTab.SIGNALS -> TrendsTabContent(
                    state = state,
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh
                )
                DashboardTab.SETTINGS -> SettingsTabContent(
                    state = state,
                    onSelectAnalysisStartDate = onSelectAnalysisStartDate,
                    onBehaviorAssociationsWindowChange = onBehaviorAssociationsWindowChange,
                    onDoseResponseWindowChange = onDoseResponseWindowChange,
                    onRiskLikelihoodWindowChange = onRiskLikelihoodWindowChange,
                    onMinGroupSizeChange = onMinGroupSizeChange,
                    onHrvWeightChange = onHrvWeightChange,
                    onRhrWeightChange = onRhrWeightChange,
                    onSleepWeightChange = onSleepWeightChange,
                    onSleepTargetHoursChange = onSleepTargetHoursChange,
                    onDefaultLateMealTimeMinutesChange = onDefaultLateMealTimeMinutesChange,
                    onDefaultCaffeineTimeMinutesChange = onDefaultCaffeineTimeMinutesChange,
                    onBehaviorTrackedChange = onBehaviorTrackedChange,
                    onAddBehavior = onAddBehavior,
                    onUpdateBehavior = onUpdateBehavior,
                    onRemoveBehavior = onRemoveBehavior,
                    onLoadRawData = onLoadRawData,
                    onExportDatabase = onExportDatabase,
                    onImportDatabase = onImportDatabase
                )
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    state: HomeUiState.Ready,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionTitle("Today's Recovery vs Baselines")
            }
            items(state.insights.metricSnapshots, key = { it.metric.name }) { snapshot ->
                val permissionMissing = when (snapshot.metric) {
                    RecoveryMetric.RESTING_HR ->
                        !state.grantedPermissions.contains(HealthConnectConfig.readRestingHeartRatePermission)
                    RecoveryMetric.HRV ->
                        !state.grantedPermissions.contains(HealthConnectConfig.readHrvRmssdPermission)
                    RecoveryMetric.SLEEP_DURATION ->
                        !state.grantedPermissions.contains(HealthConnectConfig.readSleepPermission)
                }
                MetricSnapshotVisualCard(
                    snapshot = snapshot,
                    permissionMissing = permissionMissing,
                    recentValues = metricSeries(
                        metric = snapshot.metric,
                        recoverySummaries = state.recoverySummaries,
                        maxPoints = 30
                    )
                )
            }
        }
    }
}

@Composable
private fun LogTabContent(
    state: HomeUiState.Ready,
    onSelectLogDate: (LocalDate) -> Unit,
    onMoveLogDate: (Long) -> Unit,
    onBehaviorSelectedChange: (String, Boolean) -> Unit,
    onBehaviorNumericChange: (String, String) -> Unit,
    onBehaviorTimeChange: (String, Int) -> Unit
) {
    val context = LocalContext.current
    val trackedBehaviors = state.behaviorLibrary
        .filter { state.trackedBehaviorIds.contains(it.id) }
        .sortedBy { it.name.lowercase(Locale.US) }
    val behaviorRows = remember(trackedBehaviors) { trackedBehaviors.chunked(2) }
    val formatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy") }
    val selectedDateText = remember(state.selectedLogDate) { state.selectedLogDate.format(formatter) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle("Log Behaviors")
        }
        item {
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { onMoveLogDate(-1) },
                        colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack)
                    ) { Text("Previous") }
                    TextButton(onClick = {
                        DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                onSelectLogDate(LocalDate.of(year, month + 1, day))
                            },
                            state.selectedLogDate.year,
                            state.selectedLogDate.monthValue - 1,
                            state.selectedLogDate.dayOfMonth
                        ).show()
                    }, colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack)) {
                        Text(selectedDateText)
                    }
                    TextButton(
                        onClick = { onMoveLogDate(1) },
                        colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack)
                    ) { Text("Next") }
                }
            }
        }

        behaviorRows.forEach { rowBehaviors ->
            item(key = "behavior-row-${rowBehaviors.joinToString("-") { it.id }}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    rowBehaviors.forEach { behavior ->
                        Box(modifier = Modifier.weight(1f)) {
                            BehaviorLogItem(
                                state = state,
                                behavior = behavior,
                                onBehaviorSelectedChange = onBehaviorSelectedChange,
                                onBehaviorNumericChange = onBehaviorNumericChange,
                                onBehaviorTimeChange = onBehaviorTimeChange
                            )
                        }
                    }
                    if (rowBehaviors.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BehaviorLogItem(
    state: HomeUiState.Ready,
    behavior: BehaviorLibraryDefinition,
    onBehaviorSelectedChange: (String, Boolean) -> Unit,
    onBehaviorNumericChange: (String, String) -> Unit,
    onBehaviorTimeChange: (String, Int) -> Unit
) {
    val valueDraft = state.behaviorDraft.behaviorValues[behavior.id] ?: BehaviorValueDraft()
    when (behavior.inputType) {
        BehaviorInputType.TOGGLE -> {
            val selected = valueDraft.enabled
            BehaviorCard(
                title = behavior.name,
                icon = behaviorIcon(behavior),
                selected = selected,
                onToggle = { onBehaviorSelectedChange(behavior.id, !selected) }
            )
        }

        BehaviorInputType.NUMBER -> {
            val value = valueDraft.numericInput
            val selected = value.trim().isNotEmpty()
            BehaviorCard(
                title = behavior.name,
                icon = behaviorIcon(behavior),
                selected = selected,
                onToggle = { onBehaviorSelectedChange(behavior.id, !selected) }
            ) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = value,
                    onValueChange = { onBehaviorNumericChange(behavior.id, it) },
                    label = { Text(numberLabelForBehavior(behavior.id)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(6.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VercelBlack,
                        unfocusedBorderColor = Gray100,
                        focusedLabelColor = VercelBlack,
                        unfocusedLabelColor = Gray600
                    )
                )
            }
        }

        BehaviorInputType.TIME -> {
            val value = valueDraft.timeMinutes
            val selected = value != null
            val defaultTime = defaultTimeForBehavior(state, behavior.id)
            val hideLabel = behavior.id == builtInBehaviorId(BehaviorType.LATE_MEAL) ||
                behavior.id == builtInBehaviorId(BehaviorType.CAFFEINE)
            BehaviorCard(
                title = behavior.name,
                icon = behaviorIcon(behavior),
                selected = selected,
                onToggle = { onBehaviorSelectedChange(behavior.id, !selected) }
            ) {
                TimePickerField(
                    label = if (hideLabel) null else timeLabelForBehavior(behavior.id),
                    valueMinutes = value ?: defaultTime,
                    onTimeSelected = { onBehaviorTimeChange(behavior.id, it) }
                )
            }
        }
    }
}

private fun behaviorIcon(behavior: BehaviorLibraryDefinition): String {
    return behavior.iconEmoji?.trim()?.takeIf { it.isNotEmpty() } ?: "\u2795"
}

private fun numberLabelForBehavior(behaviorId: String): String {
    return when (behaviorId) {
        builtInBehaviorId(BehaviorType.ALCOHOL) -> "Units"
        builtInBehaviorId(BehaviorType.ZONE_TWO_CARDIO) -> "Minutes"
        else -> "Value"
    }
}

private fun timeLabelForBehavior(behaviorId: String): String {
    return when (behaviorId) {
        builtInBehaviorId(BehaviorType.LATE_MEAL) -> "Meal time"
        builtInBehaviorId(BehaviorType.CAFFEINE) -> "Last caffeine time"
        else -> "Time"
    }
}

private fun defaultTimeForBehavior(state: HomeUiState.Ready, behaviorId: String): Int {
    return when (behaviorId) {
        builtInBehaviorId(BehaviorType.LATE_MEAL) -> state.defaultLateMealTimeMinutes
        builtInBehaviorId(BehaviorType.CAFFEINE) -> state.defaultCaffeineTimeMinutes
        else -> 12 * 60
    }
}

@Composable
private fun TrendsTabContent(
    state: HomeUiState.Ready,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val comparisons = state.insights.behaviorComparisons
    val impactSummaries = state.insights.behaviorImpactSummaries
    val rowsByBehavior = remember(comparisons) { comparisons.groupBy { it.behavior } }
    val visibleImpactSummaries = remember(impactSummaries) {
        impactSummaries.filter { it.enoughData }
    }
    val lockedImpactSummaries = remember(impactSummaries) {
        impactSummaries.filterNot { it.enoughData }
    }
    var expandedBehavior by rememberSaveable { mutableStateOf<String?>(null) }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionTitle("Behavior Associations")
            }
            if (visibleImpactSummaries.isNotEmpty()) {
                visibleImpactSummaries.forEach { summary ->
                    item(key = "behavior-${summary.behavior.id}") {
                        val rows = rowsByBehavior[summary.behavior].orEmpty()
                        val isExpanded = expandedBehavior == summary.behavior.id

                        VercelCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(),
                            onClick = {
                                expandedBehavior = if (isExpanded) null else summary.behavior.id
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = summary.behavior.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )

                                BehaviorImpactMiniRow(summary = summary)

                                if (isExpanded) {
                                    rows.forEach { row ->
                                        MetricComparisonPanel(row = row)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (lockedImpactSummaries.isNotEmpty()) {
                item {
                    VercelCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Need at least ${state.minGroupSize} days with behavior = Yes and ${state.minGroupSize} days with behavior = No.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Gray500
                            )
                        }
                    }
                }

                lockedImpactSummaries.forEach { summary ->
                    item(key = "behavior-locked-${summary.behavior.id}") {
                        LockedTrendBehaviorCard(
                            summary = summary,
                            minGroupSize = state.minGroupSize
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PatternSignalsTabContent(
    state: HomeUiState.Ready,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val impactSummaries = state.insights.behaviorImpactSummaries
    val parsedLinearSignals = remember(state.insights.regressionSignals) {
        state.insights.regressionSignals
            .filter { it.modelLabel == "Linear" }
            .mapNotNull { parseLinearSignal(it.message) }
    }
    val parsedLogisticSignals = remember(state.insights.regressionSignals) {
        state.insights.regressionSignals
            .filter { it.modelLabel == "Logistic-style" }
            .mapNotNull { parseLogisticSignal(it.message) }
    }
    val linearByBehavior = remember(parsedLinearSignals) {
        parsedLinearSignals.groupBy { signal -> patternBehaviorNameForPredictor(signal.predictor) }
    }
    val logisticByBehavior = remember(parsedLogisticSignals) {
        parsedLogisticSignals.groupBy { signal -> signal.behavior }
    }
    val behaviorOrder = remember(impactSummaries, linearByBehavior, logisticByBehavior) {
        buildList {
            impactSummaries.forEach { summary -> add(summary.behavior.displayName) }
            (linearByBehavior.keys + logisticByBehavior.keys)
                .sorted()
                .forEach { behaviorName ->
                    if (behaviorName !in this) add(behaviorName)
                }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionTitle("Pattern Signals")
            }

            if (behaviorOrder.isEmpty()) {
                item {
                    EmptyCard("No behavior patterns yet.")
                }
                return@LazyColumn
            }

            behaviorOrder.forEach { behaviorName ->
                item(key = "pattern-$behaviorName") {
                    PatternSignalBehaviorCard(
                        behaviorName = behaviorName,
                        linearSignals = linearByBehavior[behaviorName].orEmpty(),
                        logisticSignals = logisticByBehavior[behaviorName].orEmpty()
                    )
                }
            }
        }
    }
}

@Composable
private fun PatternSignalBehaviorCard(
    modifier: Modifier = Modifier,
    behaviorName: String,
    linearSignals: List<ParsedLinearSignal>,
    logisticSignals: List<ParsedLogisticSignal>
) {
    val hasSignals = linearSignals.isNotEmpty() || logisticSignals.isNotEmpty()
    val metricOrder = remember {
        listOf(RecoveryMetric.SLEEP_DURATION, RecoveryMetric.RESTING_HR, RecoveryMetric.HRV)
    }
    VercelCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .alpha(if (hasSignals) 1f else 0.56f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = behaviorName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                metricOrder.forEach { metric ->
                    PatternSignalMetricMiniCard(
                        modifier = Modifier.weight(1f),
                        metric = metric,
                        linearSignal = linearSignals.firstOrNull { signal -> signal.metric == metric },
                        logisticSignal = logisticSignals.firstOrNull { signal -> signal.metric == metric }
                    )
                }
            }

            if (!hasSignals) {
                Text(
                    text = "No clear pattern signal yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
            }
        }
    }
}

@Composable
private fun PatternSignalMetricMiniCard(
    modifier: Modifier = Modifier,
    metric: RecoveryMetric,
    linearSignal: ParsedLinearSignal?,
    logisticSignal: ParsedLogisticSignal?
) {
    VercelCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = metricCardTitle(metric),
                style = MaterialTheme.typography.labelMedium,
                color = VercelBlack,
                fontWeight = FontWeight.SemiBold
            )
            PatternSignalCompactValueRow(
                icon = linearSignal?.icon ?: "•",
                value = linearSignal?.deltaLabel ?: "—",
                iconColor = linearSignal?.iconColor ?: Gray500
            )
            PatternSignalCompactValueRow(
                icon = logisticSignal?.icon ?: "•",
                value = logisticSignal?.let { signal -> "${signal.odds.format(2)}x" } ?: "—",
                iconColor = logisticSignal?.iconColor ?: Gray500
            )
        }
    }
}

@Composable
private fun PatternSignalCompactValueRow(
    icon: String,
    value: String,
    iconColor: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = icon,
            style = MaterialTheme.typography.labelSmall,
            color = iconColor
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = VercelBlack
        )
    }
}

private fun metricCardTitle(metric: RecoveryMetric): String {
    return when (metric) {
        RecoveryMetric.SLEEP_DURATION -> "Sleep"
        RecoveryMetric.RESTING_HR -> "RHR"
        RecoveryMetric.HRV -> "HRV"
    }
}

@Composable
private fun SettingsTabContent(
    state: HomeUiState.Ready,
    onSelectAnalysisStartDate: (LocalDate) -> Unit,
    onBehaviorAssociationsWindowChange: (AnalysisWindowOption) -> Unit,
    onDoseResponseWindowChange: (AnalysisWindowOption) -> Unit,
    onRiskLikelihoodWindowChange: (AnalysisWindowOption) -> Unit,
    onMinGroupSizeChange: (String) -> Unit,
    onHrvWeightChange: (String) -> Unit,
    onRhrWeightChange: (String) -> Unit,
    onSleepWeightChange: (String) -> Unit,
    onSleepTargetHoursChange: (String) -> Unit,
    onDefaultLateMealTimeMinutesChange: (Int) -> Unit,
    onDefaultCaffeineTimeMinutesChange: (Int) -> Unit,
    onBehaviorTrackedChange: (String, Boolean) -> Unit,
    onAddBehavior: (String, BehaviorInputType) -> Unit,
    onUpdateBehavior: (String, String, BehaviorInputType, String) -> Unit,
    onRemoveBehavior: (String) -> Unit,
    onLoadRawData: () -> Unit,
    onExportDatabase: () -> Unit,
    onImportDatabase: () -> Unit
) {
    var selectedSettingsPage by rememberSaveable { mutableStateOf(SettingsSubPage.ROOT) }
    var showAddBehaviorForm by rememberSaveable { mutableStateOf(false) }
    var newBehaviorName by rememberSaveable { mutableStateOf("") }
    var newBehaviorInputType by rememberSaveable { mutableStateOf(BehaviorInputType.TOGGLE) }
    var pendingEditBehaviorId by rememberSaveable { mutableStateOf<String?>(null) }
    var editBehaviorName by rememberSaveable { mutableStateOf("") }
    var editBehaviorInputType by rememberSaveable { mutableStateOf(BehaviorInputType.TOGGLE.name) }
    var editBehaviorIconEmoji by rememberSaveable { mutableStateOf("") }
    var pendingDeleteBehaviorId by rememberSaveable { mutableStateOf<String?>(null) }
    val startDateLabel = remember(state.analysisStartDate) {
        state.analysisStartDate.format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
    }

    if (selectedSettingsPage == SettingsSubPage.BEHAVIOR_LIBRARY) {
        pendingEditBehaviorId?.let { behaviorId ->
            val behavior = state.behaviorLibrary.firstOrNull { it.id == behaviorId }
            if (behavior == null) {
                pendingEditBehaviorId = null
                return@let
            }
            val selectedInputType = runCatching {
                BehaviorInputType.valueOf(editBehaviorInputType)
            }.getOrElse { behavior.inputType }
            AlertDialog(
                onDismissRequest = { pendingEditBehaviorId = null },
                title = { Text("Edit behavior") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = editBehaviorName,
                            onValueChange = { editBehaviorName = it },
                            label = { Text("Behavior name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VercelBlack,
                                focusedLabelColor = VercelBlack
                            )
                        )
                        OutlinedTextField(
                            value = editBehaviorIconEmoji,
                            onValueChange = { editBehaviorIconEmoji = it },
                            label = { Text("Emoji icon") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VercelBlack,
                                focusedLabelColor = VercelBlack
                            )
                        )
                        Text(
                            text = "Leave empty to use the default icon.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Gray500
                        )
                        Text(
                            text = "Input type",
                            style = MaterialTheme.typography.bodySmall,
                            color = Gray500
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BehaviorInputType.entries.forEach { inputType ->
                                val selected = inputType == selectedInputType
                                TextButton(
                                    onClick = { editBehaviorInputType = inputType.name },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = if (selected) VercelBlack else Gray600
                                    ),
                                    modifier = Modifier.border(
                                        width = 1.dp,
                                        color = if (selected) VercelBlack else Gray100,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                ) {
                                    Text(
                                        text = inputType.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onUpdateBehavior(behavior.id, editBehaviorName, selectedInputType, editBehaviorIconEmoji)
                            pendingEditBehaviorId = null
                        },
                        enabled = editBehaviorName.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VercelBlack,
                            contentColor = PureWhite
                        )
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { pendingEditBehaviorId = null },
                        colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack)
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        pendingDeleteBehaviorId?.let { behaviorId ->
            val behaviorName = state.behaviorLibrary.firstOrNull { it.id == behaviorId }?.name ?: return@let
            AlertDialog(
                onDismissRequest = { pendingDeleteBehaviorId = null },
                title = { Text("Delete behavior?") },
                text = {
                    Text("Delete \"$behaviorName\" permanently? This also removes saved entries for it.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onRemoveBehavior(behaviorId)
                            pendingDeleteBehaviorId = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MetricNegativeRed,
                            contentColor = PureWhite
                        )
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { pendingDeleteBehaviorId = null },
                        colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack)
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    }

    BackHandler(enabled = selectedSettingsPage != SettingsSubPage.ROOT) {
        selectedSettingsPage = SettingsSubPage.ROOT
    }

    when (selectedSettingsPage) {
        SettingsSubPage.ROOT -> SettingsRootPage(
            onOpenAnalyticsSettingsPage = { selectedSettingsPage = SettingsSubPage.ANALYTICS_SETTINGS },
            onOpenBehaviorLibraryPage = { selectedSettingsPage = SettingsSubPage.BEHAVIOR_LIBRARY },
            onOpenModelParametersPage = { selectedSettingsPage = SettingsSubPage.MODEL_PARAMETERS },
            onOpenDatabaseBackupPage = { selectedSettingsPage = SettingsSubPage.DATABASE_BACKUP },
            onOpenHealthConnectRawDataPage = { selectedSettingsPage = SettingsSubPage.HEALTH_CONNECT_RAW_DATA }
        )

        SettingsSubPage.ANALYTICS_SETTINGS -> AnalyticsSettingsPage(
            state = state,
            startDateLabel = startDateLabel,
            onSelectAnalysisStartDate = onSelectAnalysisStartDate,
            onBehaviorAssociationsWindowChange = onBehaviorAssociationsWindowChange,
            onDoseResponseWindowChange = onDoseResponseWindowChange
        )

        SettingsSubPage.BEHAVIOR_LIBRARY -> BehaviorLibrarySettingsPage(
            state = state,
            showAddBehaviorForm = showAddBehaviorForm,
            onShowAddBehaviorFormChange = { showAddBehaviorForm = it },
            newBehaviorName = newBehaviorName,
            onNewBehaviorNameChange = { newBehaviorName = it },
            newBehaviorInputType = newBehaviorInputType,
            onNewBehaviorInputTypeChange = { newBehaviorInputType = it },
            onBehaviorTrackedChange = onBehaviorTrackedChange,
            onAddBehavior = { name, inputType ->
                onAddBehavior(name, inputType)
                showAddBehaviorForm = false
                newBehaviorName = ""
                newBehaviorInputType = BehaviorInputType.TOGGLE
            },
            onEditBehavior = { behavior ->
                pendingEditBehaviorId = behavior.id
                editBehaviorName = behavior.name
                editBehaviorInputType = behavior.inputType.name
                editBehaviorIconEmoji = behavior.iconEmoji.orEmpty()
            },
            onRemoveBehavior = { pendingDeleteBehaviorId = it }
        )

        SettingsSubPage.MODEL_PARAMETERS -> ModelParametersSettingsPage(
            state = state,
            onMinGroupSizeChange = onMinGroupSizeChange,
            onHrvWeightChange = onHrvWeightChange,
            onRhrWeightChange = onRhrWeightChange,
            onSleepWeightChange = onSleepWeightChange,
            onSleepTargetHoursChange = onSleepTargetHoursChange,
            onDefaultLateMealTimeMinutesChange = onDefaultLateMealTimeMinutesChange,
            onDefaultCaffeineTimeMinutesChange = onDefaultCaffeineTimeMinutesChange
        )

        SettingsSubPage.DATABASE_BACKUP -> DatabaseBackupSettingsPage(
            onExportDatabase = onExportDatabase,
            onImportDatabase = onImportDatabase
        )

        SettingsSubPage.HEALTH_CONNECT_RAW_DATA -> HealthConnectRawDataSettingsPage(
            state = state,
            onLoadRawData = onLoadRawData
        )
    }
}
@Composable
private fun SettingsRootPage(
    onOpenAnalyticsSettingsPage: () -> Unit,
    onOpenBehaviorLibraryPage: () -> Unit,
    onOpenModelParametersPage: () -> Unit,
    onOpenDatabaseBackupPage: () -> Unit,
    onOpenHealthConnectRawDataPage: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle("Settings")
            Text(
                text = "Open a page below to manage each settings area.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            SettingsNavigationCard(
                title = "Analytics Settings",
                description = "Set analysis start date and windows used by insights.",
                onClick = onOpenAnalyticsSettingsPage
            )
        }

        item {
            SettingsNavigationCard(
                title = "Behavior Library",
                description = "Add behaviors, hide/show tracked items, and delete old ones.",
                onClick = onOpenBehaviorLibraryPage
            )
        }

        item {
            SettingsNavigationCard(
                title = "Model Parameters",
                description = "Edit thresholds, metric weights, and default behavior times.",
                onClick = onOpenModelParametersPage
            )
        }

        item {
            SettingsNavigationCard(
                title = "Database Backup",
                description = "Export or import your local app database as a standard SQLite file.",
                onClick = onOpenDatabaseBackupPage
            )
        }

        item {
            SettingsNavigationCard(
                title = "Health Connect Raw Data",
                description = "Inspect raw records and source counts from Health Connect.",
                onClick = onOpenHealthConnectRawDataPage
            )
        }
    }
}

@Composable
private fun AnalyticsSettingsPage(
    state: HomeUiState.Ready,
    startDateLabel: String,
    onSelectAnalysisStartDate: (LocalDate) -> Unit,
    onBehaviorAssociationsWindowChange: (AnalysisWindowOption) -> Unit,
    onDoseResponseWindowChange: (AnalysisWindowOption) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle("Analytics Settings")
            Text(
                text = "Set the custom start date and window used by each analysis.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Start date", style = MaterialTheme.typography.labelLarge)
                        TextButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, year, month, day ->
                                        onSelectAnalysisStartDate(LocalDate.of(year, month + 1, day))
                                    },
                                    state.analysisStartDate.year,
                                    state.analysisStartDate.monthValue - 1,
                                    state.analysisStartDate.dayOfMonth
                                ).show()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = VercelBlack),
                            modifier = Modifier.border(
                                width = 1.dp,
                                color = Gray100,
                                shape = RoundedCornerShape(6.dp)
                            )
                        ) {
                            Text(startDateLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    AnalysisWindowSelector(
                        title = "Behavior associations",
                        selected = state.behaviorAssociationsWindow,
                        onSelected = onBehaviorAssociationsWindowChange
                    )
                    AnalysisWindowSelector(
                        title = "Dose-response",
                        selected = state.doseResponseWindow,
                        onSelected = onDoseResponseWindowChange
                    )
                }
            }
        }
    }
}

@Composable
private fun DatabaseBackupSettingsPage(
    onExportDatabase: () -> Unit,
    onImportDatabase: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle("Database Backup")
            Text(
                text = "Export or import your local app database as a standard SQLite (.sqlite) file.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Import replaces all current local logs and summaries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Gray500
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportDatabase,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VercelBlack,
                                contentColor = PureWhite
                            )
                        ) {
                            Text("Export Database")
                        }
                        Button(
                            onClick = onImportDatabase,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VercelBlack,
                                contentColor = PureWhite
                            )
                        ) {
                            Text("Import Database")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthConnectRawDataSettingsPage(
    state: HomeUiState.Ready,
    onLoadRawData: () -> Unit
) {
    val rawData = state.rawData

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle("Health Connect Raw Data")
            Text(
                text = "Use this to verify exactly what records are coming from Health Connect.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Debug data source: Health Connect read API only",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = onLoadRawData,
                        enabled = !state.isRawDataLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VercelBlack,
                            contentColor = PureWhite
                        )
                    ) {
                        Text(if (state.isRawDataLoading) "Loading..." else "Reload Raw API Data")
                    }
                    state.rawDataError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        if (rawData == null) {
            item {
                EmptyCard("Raw data has not been loaded yet.")
            }
            return@LazyColumn
        }

        item {
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Range: ${rawData.rangeLabel}", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatPill("RHR", rawData.totalRestingHeartRateSamples.toString())
                        StatPill("HRV", rawData.totalHrvSamples.toString())
                        StatPill("Sleep", rawData.totalSleepSessions.toString())
                    }
                }
            }
        }

        item { SectionTitle("Daily Record Counts") }
        items(rawData.dailyRows.take(60), key = { it.date }) { row ->
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(row.date, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(96.dp))
                    Text("RHR ${row.restingHeartRateCount}", style = MaterialTheme.typography.bodySmall)
                    Text("HRV ${row.hrvCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Sleep ${row.sleepSessionCount}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { SectionTitle("Latest HRV Records") }
        if (rawData.hrvRecords.isEmpty()) {
            item { EmptyCard("No HRV records found in this range.") }
        } else {
            items(rawData.hrvRecords.take(40), key = { "${it.timeLabel}-${it.valueLabel}" }) { record ->
                RawRecordRow(record = record)
            }
        }

        item { SectionTitle("Latest Resting HR Records") }
        if (rawData.restingHeartRateRecords.isEmpty()) {
            item { EmptyCard("No resting HR records found in this range.") }
        } else {
            items(rawData.restingHeartRateRecords.take(40), key = { "${it.timeLabel}-${it.valueLabel}" }) { record ->
                RawRecordRow(record = record)
            }
        }

        item { SectionTitle("Data Origins (Source Apps)") }
        items(rawData.sourceSections, key = { it.title }) { section ->
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(section.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    if (section.sources.isEmpty()) {
                        Text("No records in this range.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        section.sources.forEach { source ->
                            Text("${source.sourcePackage}: ${source.count}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BehaviorLibrarySettingsPage(
    state: HomeUiState.Ready,
    showAddBehaviorForm: Boolean,
    onShowAddBehaviorFormChange: (Boolean) -> Unit,
    newBehaviorName: String,
    onNewBehaviorNameChange: (String) -> Unit,
    newBehaviorInputType: BehaviorInputType,
    onNewBehaviorInputTypeChange: (BehaviorInputType) -> Unit,
    onBehaviorTrackedChange: (String, Boolean) -> Unit,
    onAddBehavior: (String, BehaviorInputType) -> Unit,
    onEditBehavior: (BehaviorLibraryDefinition) -> Unit,
    onRemoveBehavior: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle("Behavior Library")
                    IconButton(
                        onClick = { onShowAddBehaviorFormChange(!showAddBehaviorForm) },
                        modifier = Modifier
                            .border(
                                width = 1.dp,
                                color = Gray100,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .width(36.dp)
                            .height(36.dp)
                    ) {
                        Icon(
                            imageVector = if (showAddBehaviorForm) Icons.Outlined.Close else Icons.Outlined.Add,
                            contentDescription = if (showAddBehaviorForm) "Hide new behavior form" else "Add new behavior",
                            tint = VercelBlack
                        )
                    }
                }
                Text(
                    text = "Add, edit, hide/show, and delete behaviors from historical logs.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (showAddBehaviorForm) {
            item {
            VercelCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newBehaviorName,
                        onValueChange = onNewBehaviorNameChange,
                        label = { Text("New behavior name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VercelBlack,
                            focusedLabelColor = VercelBlack
                        )
                    )
                    Text(
                        text = "Input type",
                        style = MaterialTheme.typography.bodySmall,
                        color = Gray500
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BehaviorInputType.entries.forEach { inputType ->
                            val selected = inputType == newBehaviorInputType
                            TextButton(
                                onClick = { onNewBehaviorInputTypeChange(inputType) },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = if (selected) VercelBlack else Gray600
                                ),
                                modifier = Modifier.border(
                                    width = 1.dp,
                                    color = if (selected) VercelBlack else Gray100,
                                    shape = RoundedCornerShape(6.dp)
                                )
                            ) {
                                Text(
                                    text = inputType.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { onAddBehavior(newBehaviorName, newBehaviorInputType) },
                        enabled = newBehaviorName.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VercelBlack,
                            contentColor = PureWhite
                        )
                    ) {
                        Text("Create behavior")
                    }
                }
            }
        }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.behaviorLibrary
                    .sortedBy { it.name.lowercase(Locale.US) }
                    .forEach { behavior ->
                        val tracked = state.trackedBehaviorIds.contains(behavior.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = behaviorIcon(behavior),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    text = behavior.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { onBehaviorTrackedChange(behavior.id, !tracked) },
                                    colors = IconButtonDefaults.iconButtonColors(
                                        contentColor = if (tracked) VercelBlack else Gray600
                                    ),
                                    modifier = Modifier.border(
                                        width = 1.dp,
                                        color = if (tracked) VercelBlack else Gray100,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                        .width(34.dp)
                                        .height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (tracked) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (tracked) "Hide behavior" else "Show behavior",
                                        modifier = Modifier.width(18.dp).height(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onEditBehavior(behavior) },
                                    colors = IconButtonDefaults.iconButtonColors(contentColor = VercelBlack),
                                    modifier = Modifier.border(
                                        width = 1.dp,
                                        color = Gray100,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                        .width(34.dp)
                                        .height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit behavior",
                                        modifier = Modifier.width(18.dp).height(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveBehavior(behavior.id) },
                                    colors = IconButtonDefaults.iconButtonColors(contentColor = MetricNegativeRed),
                                    modifier = Modifier.border(
                                        width = 1.dp,
                                        color = Gray100,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                        .width(34.dp)
                                        .height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete behavior",
                                        modifier = Modifier.width(18.dp).height(18.dp)
                                    )
                                }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun ModelParametersSettingsPage(
    state: HomeUiState.Ready,
    onMinGroupSizeChange: (String) -> Unit,
    onHrvWeightChange: (String) -> Unit,
    onRhrWeightChange: (String) -> Unit,
    onSleepWeightChange: (String) -> Unit,
    onSleepTargetHoursChange: (String) -> Unit,
    onDefaultLateMealTimeMinutesChange: (Int) -> Unit,
    onDefaultCaffeineTimeMinutesChange: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle("Model Parameters")
            }
            Text(
                text = "Edit thresholds and defaults used by the analysis engine.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingNumberField(
                    label = "Min group size",
                    value = state.minGroupSize.toString(),
                    onValueChange = onMinGroupSizeChange,
                    keyboardType = KeyboardType.Number
                )
                SettingNumberField(
                    label = "HRV weight",
                    value = state.hrvWeight.format(2),
                    onValueChange = onHrvWeightChange,
                    keyboardType = KeyboardType.Decimal
                )
                SettingNumberField(
                    label = "RHR weight",
                    value = state.rhrWeight.format(2),
                    onValueChange = onRhrWeightChange,
                    keyboardType = KeyboardType.Decimal
                )
                SettingNumberField(
                    label = "Sleep weight",
                    value = state.sleepWeight.format(2),
                    onValueChange = onSleepWeightChange,
                    keyboardType = KeyboardType.Decimal
                )
                SettingNumberField(
                    label = "Sleep target hours",
                    value = state.sleepTargetHours.format(1),
                    onValueChange = onSleepTargetHoursChange,
                    keyboardType = KeyboardType.Decimal
                )
                TimePickerField(
                    label = "Default late meal time",
                    valueMinutes = state.defaultLateMealTimeMinutes,
                    onTimeSelected = onDefaultLateMealTimeMinutesChange
                )
                TimePickerField(
                    label = "Default caffeine time",
                    valueMinutes = state.defaultCaffeineTimeMinutes,
                    onTimeSelected = onDefaultCaffeineTimeMinutesChange
                )
            }
        }
    }
}

@Composable
private fun SettingsNavigationCard(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    VercelCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "Open",
                tint = VercelBlack
            )
        }
    }
}

@Composable
private fun AnalysisWindowSelector(
    title: String,
    selected: AnalysisWindowOption,
    onSelected: (AnalysisWindowOption) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = Gray500)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
            AnalysisWindowOption.entries.forEach { option ->
                val isSelected = selected == option
                TextButton(
                    onClick = { onSelected(option) },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (isSelected) VercelBlack else Gray600
                    ),
                    modifier = Modifier
                        .border(
                            width = 1.dp,
                            color = if (isSelected) VercelBlack else Gray100,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .background(
                            color = if (isSelected) BadgeBlueBg else PureWhite,
                            shape = RoundedCornerShape(6.dp)
                        )
                ) {
                    Text(option.label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun SettingNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = VercelBlack,
            focusedLabelColor = VercelBlack
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun BehaviorImpactMiniRow(summary: BehaviorImpactSummary) {
    if (!summary.enoughData || summary.impactScore == null) {
        Text(
            text = "Not enough data (${summary.exposedCount} yes, ${summary.unexposedCount} no).",
            style = MaterialTheme.typography.bodySmall,
            color = Gray500
        )
        return
    }

    val impactColor = when {
        summary.impactScore > 0.0 -> MetricPositiveGreen
        summary.impactScore < 0.0 -> MetricNegativeRed
        else -> Gray600
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (summary.impactScore < 0.0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("hurts", style = MaterialTheme.typography.bodySmall, color = MetricNegativeRed)
                    Text(
                        text = impactLabel(summary.impactScore),
                        style = MaterialTheme.typography.labelLarge,
                        color = impactColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text("helps", style = MaterialTheme.typography.bodySmall, color = MetricPositiveGreen)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("hurts", style = MaterialTheme.typography.bodySmall, color = MetricNegativeRed)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = impactLabel(summary.impactScore),
                        style = MaterialTheme.typography.labelLarge,
                        color = impactColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("helps", style = MaterialTheme.typography.bodySmall, color = MetricPositiveGreen)
                }
            }
        }
        BehaviorImpactBar(impactScore = summary.impactScore)
    }
}

@Composable
private fun BehaviorImpactBar(
    impactScore: Double,
    positiveColor: Color = MetricPositiveGreen,
    negativeColor: Color = MetricNegativeRed
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val trackHeight = 8.dp.toPx()
        val trackTop = (size.height - trackHeight) / 2f
        val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val halfWidth = size.width / 2f

        drawRoundRect(
            color = Gray100,
            topLeft = Offset(0f, trackTop),
            size = Size(size.width, trackHeight),
            cornerRadius = radius
        )

        val normalized = (impactScore / BEHAVIOR_IMPACT_VISUAL_RANGE).coerceIn(-1.0, 1.0).toFloat()
        if (normalized > 0f) {
            val positiveWidth = halfWidth * normalized
            drawRoundRect(
                color = positiveColor,
                topLeft = Offset(centerX, trackTop),
                size = Size(positiveWidth, trackHeight),
                cornerRadius = radius
            )
        } else if (normalized < 0f) {
            val negativeWidth = halfWidth * kotlin.math.abs(normalized)
            drawRoundRect(
                color = negativeColor,
                topLeft = Offset(centerX - negativeWidth, trackTop),
                size = Size(negativeWidth, trackHeight),
                cornerRadius = radius
            )
        }

        drawLine(
            color = Gray600,
            start = Offset(centerX, trackTop - 1.dp.toPx()),
            end = Offset(centerX, trackTop + trackHeight + 1.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
        drawCircle(
            color = VercelBlack,
            radius = 3.dp.toPx(),
            center = Offset(centerX, centerY)
        )
    }
}

private fun impactLabel(impact: Double): String {
    val rounded = impact.roundToInt()
    val sign = if (rounded > 0) "+" else ""
    return "$sign$rounded%"
}

@Composable
private fun MetricComparisonPanel(row: BehaviorMetricComparison) {
    val metric = row.metric
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = metric.displayName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        if (!row.enoughData || row.percentDifference == null || row.exposedAverage == null || row.unexposedAverage == null) {
            Text(
                text = "Not enough data (${row.exposedCount} exposed, ${row.unexposedCount} unexposed).",
                style = MaterialTheme.typography.bodySmall
            )
            return
        }

        val percentDiff = row.percentDifference
        val absoluteDelta = row.exposedAverage - row.unexposedAverage
        val icon = when {
            percentDiff > 0.0 -> "▲"
            percentDiff < 0.0 -> "▼"
            else -> "●"
        }
        val positiveColor = when (metric) {
            RecoveryMetric.RESTING_HR -> MetricNegativeRed
            RecoveryMetric.HRV, RecoveryMetric.SLEEP_DURATION -> MetricPositiveGreen
        }
        val negativeColor = when (metric) {
            RecoveryMetric.RESTING_HR -> MetricPositiveGreen
            RecoveryMetric.HRV, RecoveryMetric.SLEEP_DURATION -> MetricNegativeRed
        }
        val iconColor = when {
            percentDiff > 0.0 -> positiveColor
            percentDiff < 0.0 -> negativeColor
            else -> Gray500
        }
        val signedPercent = if (percentDiff >= 0.0) {
            "+${abs(percentDiff).format(1)}%"
        } else {
            "-${abs(percentDiff).format(1)}%"
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = icon,
                style = MaterialTheme.typography.bodySmall,
                color = iconColor
            )
            Text(
                text = "${abs(percentDiff).format(1)}% (${metricDeltaLabel(metric, absoluteDelta)})",
                style = MaterialTheme.typography.bodySmall,
                color = VercelBlack
            )
        }
        BehaviorImpactBar(
            impactScore = percentDiff,
            positiveColor = positiveColor,
            negativeColor = negativeColor
        )
    }
}

@Composable
private fun MetricSnapshotVisualCard(
    snapshot: MetricSnapshot,
    permissionMissing: Boolean,
    recentValues: List<Double>
) {
    val statusColor = when {
        snapshot.sevenDayPercentDiff == null -> Gray600
        snapshot.sevenDayPercentDiff >= 0.0 -> VercelBlack
        else -> Gray600
    }
    VercelCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val latestDateLabel = snapshot.latestDate?.format(DateTimeFormatter.ofPattern("d MMMM")).orEmpty()
                Text(
                    text = snapshot.metric.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = latestDateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = Gray500
                )
            }

            if (permissionMissing) {
                Text("No data (permission not granted).", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }

            val latest = snapshot.latestValue
            if (latest == null) {
                Text("No recent data.", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }

            val latestText = metricValueLabel(snapshot.metric, latest)
            Text(
                text = latestText,
                style = MaterialTheme.typography.headlineSmall
            )

            BaselineDeltaRow(
                metric = snapshot.metric,
                label = "7-day baseline",
                average = snapshot.sevenDayAverage,
                percentDiff = snapshot.sevenDayPercentDiff
            )
            BaselineDeltaRow(
                metric = snapshot.metric,
                label = "30-day baseline",
                average = snapshot.thirtyDayAverage,
                percentDiff = snapshot.thirtyDayPercentDiff
            )

            if (recentValues.size >= 2) {
                MiniSparkline(
                    values = recentValues,
                    color = statusColor
                )
            }
        }
    }
}

@Composable
private fun BaselineDeltaRow(
    metric: RecoveryMetric,
    label: String,
    average: Double?,
    percentDiff: Double?
) {
    if (average == null || percentDiff == null) {
        Text(
            text = "$label: Not enough baseline data yet.",
            style = MaterialTheme.typography.bodySmall,
            color = Gray500
        )
        return
    }

    val icon = when {
        percentDiff > 0.0 -> "\u25B2"
        percentDiff < 0.0 -> "\u25BC"
        else -> "\u25CF"
    }
    val relation = when {
        percentDiff > 0.0 -> "above"
        percentDiff < 0.0 -> "below"
        else -> "at"
    }
    val iconColor = baselineIconColor(metric = metric, percentDiff = percentDiff)

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = icon,
            style = MaterialTheme.typography.bodySmall,
            color = iconColor
        )
        Text(
            text = "${abs(percentDiff).format(1)}% $relation $label (${metricValueLabel(metric, average)})",
            style = MaterialTheme.typography.bodySmall,
            color = if (percentDiff == 0.0) Gray500 else VercelBlack
        )
    }
}

@Composable
private fun MiniSparkline(
    values: List<Double>,
    color: Color
) {
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (values.size < 2) return@Canvas
            val max = values.maxOrNull() ?: return@Canvas
            val min = values.minOrNull() ?: return@Canvas
            val span = (max - min).takeIf { it > 0 } ?: 1.0
            val step = size.width / (values.size - 1).coerceAtLeast(1)
            val path = Path()
            values.forEachIndexed { index, value ->
                val x = step * index
                val normalized = ((value - min) / span).toFloat()
                val y = size.height - (normalized * size.height)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            drawLine(
                color = axisColor,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height)
            )
        }
    }
}

@Composable
private fun RegressionSection(
    signals: List<RegressionSignal>,
    behaviorImpactSummaries: List<BehaviorImpactSummary>,
    minGroupSize: Int,
    doseResponseWindowLabel: String,
    riskLikelihoodWindowLabel: String
) {
    SectionTitle("Pattern Signals")
    val lockedBehaviorSummaries = behaviorImpactSummaries.filterNot { it.enoughData }

    val linearSignals = signals.filter { it.modelLabel == "Linear" }.take(4)
    val logisticSignals = signals.filter { it.modelLabel == "Logistic-style" }.take(4)

    DoseResponseCard(
        signals = linearSignals,
        lockedBehaviorSummaries = lockedBehaviorSummaries,
        minGroupSize = minGroupSize,
        windowLabel = doseResponseWindowLabel
    )

    Spacer(modifier = Modifier.height(4.dp))

    RiskLikelihoodCard(
        signals = logisticSignals,
        lockedBehaviorSummaries = lockedBehaviorSummaries,
        minGroupSize = minGroupSize,
        windowLabel = riskLikelihoodWindowLabel
    )
}

@Composable
private fun DoseResponseCard(
    signals: List<RegressionSignal>,
    lockedBehaviorSummaries: List<BehaviorImpactSummary>,
    minGroupSize: Int,
    windowLabel: String
) {
    val parsedSignals = signals.mapNotNull { parseLinearSignal(it.message) }
    val grouped = parsedSignals.groupBy { it.predictor }
    var showInfo by rememberSaveable { mutableStateOf(false) }

    VercelCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Dose-response", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Adjusted change by predictor step (on vs off for toggles)", style = MaterialTheme.typography.bodySmall, color = Gray500)
                    Text("Window: $windowLabel", style = MaterialTheme.typography.labelSmall, color = Gray500)
                }
                IconButton(
                    onClick = { showInfo = !showInfo },
                    modifier = Modifier
                        .border(width = 1.dp, color = Gray100, shape = RoundedCornerShape(6.dp))
                        .height(28.dp)
                        .width(28.dp)
                ) {
                    Text("i", style = MaterialTheme.typography.labelLarge, color = Gray600)
                }
            }

            if (showInfo) {
                VercelCard(containerColor = BadgeBlueBg, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = doseResponseInfoText(parsedSignals),
                        style = MaterialTheme.typography.bodySmall,
                        color = VercelBlack,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (grouped.isEmpty()) {
                Text(
                    "No clear dose-response signal yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
                Text(
                    text = "Keep logging and this section will show which predictors move recovery metrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
                if (lockedBehaviorSummaries.isNotEmpty()) {
                    PatternLockedPreview(
                        summaries = lockedBehaviorSummaries,
                        minGroupSize = minGroupSize
                    )
                }
            } else {
                grouped.forEach { (predictor, predictorSignals) ->
                    Text(predictor, style = MaterialTheme.typography.labelLarge, color = VercelBlack)
                    predictorSignals.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = row.icon,
                                style = MaterialTheme.typography.bodySmall,
                                color = row.iconColor
                            )
                            Text(
                                text = linearSignalText(
                                    deltaLabel = row.deltaLabel,
                                    metricDisplayName = row.metric.displayName,
                                    predictor = predictor
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = VercelBlack
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskLikelihoodCard(
    signals: List<RegressionSignal>,
    lockedBehaviorSummaries: List<BehaviorImpactSummary>,
    minGroupSize: Int,
    windowLabel: String
) {
    val parsedSignals = signals.mapNotNull { parseLogisticSignal(it.message) }
    val grouped = parsedSignals.groupBy { it.behavior }
    var showInfo by rememberSaveable { mutableStateOf(false) }

    VercelCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Risk likelihood", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Adjusted odds of unfavorable outcomes", style = MaterialTheme.typography.bodySmall, color = Gray500)
                    Text("▲ higher risk, ▼ lower risk", style = MaterialTheme.typography.labelSmall, color = Gray500)
                    Text("Window: $windowLabel", style = MaterialTheme.typography.labelSmall, color = Gray500)
                }
                IconButton(
                    onClick = { showInfo = !showInfo },
                    modifier = Modifier
                        .border(width = 1.dp, color = Gray100, shape = RoundedCornerShape(6.dp))
                        .height(28.dp)
                        .width(28.dp)
                ) {
                    Text("i", style = MaterialTheme.typography.labelLarge, color = Gray600)
                }
            }

            if (showInfo) {
                VercelCard(containerColor = BadgeBlueBg, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = riskLikelihoodInfoText(windowLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = VercelBlack,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (grouped.isEmpty()) {
                Text(
                    "No clear risk-likelihood signal yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
                Text(
                    text = "With more logs, this will estimate odds of unfavorable mornings for each behavior.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
                if (lockedBehaviorSummaries.isNotEmpty()) {
                    PatternLockedPreview(
                        summaries = lockedBehaviorSummaries,
                        minGroupSize = minGroupSize
                    )
                }
            } else {
                grouped.forEach { (behavior, behaviorSignals) ->
                    Text(behavior, style = MaterialTheme.typography.labelLarge, color = VercelBlack)
                    behaviorSignals.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = row.icon,
                                style = MaterialTheme.typography.bodySmall,
                                color = row.iconColor
                            )
                            Text(
                                text = "${row.odds.format(2)}x odds of ${unfavorableLabel(row.metric)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = VercelBlack
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockedTrendBehaviorCard(
    summary: BehaviorImpactSummary,
    minGroupSize: Int
) {
    val yesNeeded = (minGroupSize - summary.exposedCount).coerceAtLeast(0)
    val noNeeded = (minGroupSize - summary.unexposedCount).coerceAtLeast(0)
    val guidance = missingRecordGuidance(
        behaviorName = summary.behavior.displayName,
        yesNeeded = yesNeeded,
        noNeeded = noNeeded
    )

    VercelCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.64f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = summary.behavior.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = guidance,
                style = MaterialTheme.typography.bodySmall,
                color = Gray600
            )
        }
    }
}

@Composable
private fun PatternLockedPreview(
    summaries: List<BehaviorImpactSummary>,
    minGroupSize: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        summaries
            .sortedWith(
                compareBy<BehaviorImpactSummary> {
                    (minGroupSize - it.exposedCount).coerceAtLeast(0) +
                        (minGroupSize - it.unexposedCount).coerceAtLeast(0)
                }.thenBy { it.behavior.displayName.lowercase(Locale.US) }
            )
            .take(3)
            .forEach { summary ->
                val yesNeeded = (minGroupSize - summary.exposedCount).coerceAtLeast(0)
                val noNeeded = (minGroupSize - summary.unexposedCount).coerceAtLeast(0)
                VercelCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(0.58f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = summary.behavior.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = VercelBlack
                        )
                        Text(
                            text = missingRecordGuidance(summary.behavior.displayName, yesNeeded, noNeeded),
                            style = MaterialTheme.typography.bodySmall,
                            color = Gray600
                        )
                    }
                }
            }
    }
}

private fun missingRecordGuidance(
    behaviorName: String,
    yesNeeded: Int,
    noNeeded: Int
): String {
    return when {
        yesNeeded <= 0 && noNeeded <= 0 ->
            "$behaviorName is ready for analysis."
        yesNeeded > 0 && noNeeded > 0 ->
            "Log $yesNeeded more ${pluralize("day", yesNeeded)} with $behaviorName and $noNeeded more ${pluralize("day", noNeeded)} without it."
        yesNeeded > 0 ->
            "Only $yesNeeded more ${pluralize("day", yesNeeded)} with $behaviorName needed."
        else ->
            "Only $noNeeded more ${pluralize("day", noNeeded)} without $behaviorName needed."
    }
}

private fun pluralize(word: String, count: Int): String {
    return if (count == 1) word else "${word}s"
}

private data class ParsedLinearSignal(
    val predictor: String,
    val metric: RecoveryMetric,
    val delta: Double,
    val direction: String
) {
    val icon: String
        get() = when (direction) {
            "higher" -> "▲"
            "lower" -> "▼"
            else -> "●"
        }

    val iconColor: Color
        get() = when (metric) {
            RecoveryMetric.RESTING_HR -> {
                if (direction == "lower") MetricPositiveGreen else if (direction == "higher") MetricNegativeRed else Gray600
            }
            RecoveryMetric.HRV, RecoveryMetric.SLEEP_DURATION -> {
                if (direction == "higher") MetricPositiveGreen else if (direction == "lower") MetricNegativeRed else Gray600
            }
        }

    val deltaLabel: String
        get() = when (metric) {
            RecoveryMetric.RESTING_HR -> "${delta.roundToInt()} bpm"
            RecoveryMetric.HRV -> "${delta.format(1)} ms"
            RecoveryMetric.SLEEP_DURATION -> "${delta.format(1)} h"
        }
}

private data class ParsedLogisticSignal(
    val behavior: String,
    val metric: RecoveryMetric,
    val odds: Double,
    val direction: String
) {
    val icon: String
        get() = if (direction == "higher") "▲" else if (direction == "lower") "▼" else "●"
    val iconColor: Color
        get() = if (direction == "higher") MetricNegativeRed else if (direction == "lower") MetricPositiveGreen else Gray600
}

private fun parseLinearSignal(message: String): ParsedLinearSignal? {
    val regex = Regex("^(.+?) was associated with (\\d+(?:\\.\\d+)?) ([a-zA-Z]+) (higher|lower) (.+?) per \\+1 unit")
    val match = regex.find(message) ?: return null
    val predictor = match.groupValues[1].trim()
    val delta = match.groupValues[2].toDoubleOrNull() ?: return null
    val metricRaw = match.groupValues[5].trim()
    val metric = when {
        metricRaw.equals("resting heart rate", ignoreCase = true) -> RecoveryMetric.RESTING_HR
        metricRaw.equals("hrv", ignoreCase = true) -> RecoveryMetric.HRV
        metricRaw.equals("sleep duration", ignoreCase = true) -> RecoveryMetric.SLEEP_DURATION
        else -> return null
    }
    return ParsedLinearSignal(
        predictor = predictor,
        metric = metric,
        delta = delta,
        direction = match.groupValues[4].trim().lowercase(Locale.US)
    )
}

private fun parseLogisticSignal(message: String): ParsedLogisticSignal? {
    val regex = Regex("^(.+?) exposure showed (\\d+(?:\\.\\d+)?)x (higher|lower) odds of unfavorable (.+?) \\(n=\\d+\\)\\.?$")
    val match = regex.find(message) ?: return null
    val behavior = match.groupValues[1].trim()
    val odds = match.groupValues[2].toDoubleOrNull() ?: return null
    val metricRaw = match.groupValues[4].trim()
    val metric = when {
        metricRaw.equals("resting heart rate", ignoreCase = true) -> RecoveryMetric.RESTING_HR
        metricRaw.equals("hrv", ignoreCase = true) -> RecoveryMetric.HRV
        metricRaw.equals("sleep duration", ignoreCase = true) -> RecoveryMetric.SLEEP_DURATION
        else -> return null
    }
    return ParsedLogisticSignal(
        behavior = behavior,
        metric = metric,
        odds = odds,
        direction = match.groupValues[3].trim().lowercase(Locale.US)
    )
}

private fun doseResponseInfoText(parsedSignals: List<ParsedLinearSignal>): String {
    val example = parsedSignals.firstOrNull()?.let { parsed ->
        linearSignalText(
            deltaLabel = parsed.deltaLabel,
            metricDisplayName = parsed.metric.displayName,
            predictor = parsed.predictor
        )
    } ?: "No clear signal yet."
    return "This shows adjusted next-day changes (behavior on D-1 to recovery on D), controlling for other tracked behaviors, day-of-week, and trend. Example: $example"
}

private fun riskLikelihoodInfoText(windowLabel: String): String {
    return "Unfavorable morning means: resting heart rate above baseline, HRV below baseline, or sleep duration below baseline. Baseline is each metric's average within the selected window ($windowLabel). Odds above 1.00x mean higher risk; odds below 1.00x mean lower risk after adjusting for other tracked behaviors, day-of-week, and trend."
}

private fun unfavorableLabel(metric: RecoveryMetric): String {
    return when (metric) {
        RecoveryMetric.RESTING_HR -> "resting heart rate above baseline"
        RecoveryMetric.HRV -> "HRV below baseline"
        RecoveryMetric.SLEEP_DURATION -> "sleep duration below baseline"
    }
}

private fun linearSignalText(
    deltaLabel: String,
    metricDisplayName: String,
    predictor: String
): String {
    val incrementLabel = predictorIncrementLabel(predictor)
    return listOfNotNull(
        "$deltaLabel change in ${metricDisplayName.lowercase(Locale.US)}",
        incrementLabel
    ).joinToString(" ")
}

private fun predictorIncrementLabel(predictor: String): String? {
    return when {
        predictor.contains("(on vs off)", ignoreCase = true) -> null
        predictor.contains("Alcohol units", ignoreCase = true) -> "per +1 alcohol unit"
        predictor.contains("Meal time", ignoreCase = true) -> "per +1 meal-time hour"
        predictor.contains("Last caffeine time", ignoreCase = true) -> "per +1 caffeine-time hour"
        predictor.contains("Zone 2 cardio", ignoreCase = true) -> "per +1 minute of zone 2 cardio"
        else -> "per +1 unit"
    }
}

private fun patternBehaviorNameForPredictor(predictor: String): String {
    return when {
        predictor.contains("Alcohol units", ignoreCase = true) -> BehaviorType.ALCOHOL.displayName
        predictor.contains("Meal time", ignoreCase = true) -> BehaviorType.LATE_MEAL.displayName
        predictor.contains("Last caffeine time", ignoreCase = true) -> BehaviorType.CAFFEINE.displayName
        predictor.contains("Zone 2 cardio", ignoreCase = true) -> BehaviorType.ZONE_TWO_CARDIO.displayName
        else -> predictor.replace(Regex("\\s*\\([^)]*\\)$"), "").trim()
    }
}

private fun analysisWindowLabel(
    option: AnalysisWindowOption,
    startDate: LocalDate
): String {
    return when (option) {
        AnalysisWindowOption.DAYS_7 -> "Last 7 days"
        AnalysisWindowOption.DAYS_30 -> "Last 30 days"
        AnalysisWindowOption.SINCE_START_DATE -> "Since ${startDate.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
    }
}

@Composable
private fun BehaviorCard(
    title: String,
    icon: String,
    selected: Boolean,
    onToggle: () -> Unit,
    detail: @Composable (() -> Unit)? = null
) {
    val containerColor = if (selected) {
        BadgeBlueBg
    } else {
        MaterialTheme.colorScheme.surface
    }

    VercelCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = containerColor
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = icon,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (selected && detail != null) {
                detail()
            }
        }
    }
}

@Composable
private fun VercelCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    val cardModifier = modifier
        .shadow(
            elevation = 8.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.04f),
            spotColor = Color.Black.copy(alpha = 0.04f),
            clip = false
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Card(
        modifier = cardModifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.Black.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(containerColor)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceVariant, shape = shape)
        ) {
            content()
        }
    }
}

@Composable
private fun TimePickerField(
    label: String?,
    valueMinutes: Int,
    onTimeSelected: (Int) -> Unit
) {
    val context = LocalContext.current
    val hour = valueMinutes / 60
    val minute = valueMinutes % 60
    val display = remember(valueMinutes) { "%02d:%02d".format(hour, minute) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (label.isNullOrBlank()) {
            Arrangement.Start
        } else {
            Arrangement.SpaceBetween
        }
    ) {
        if (!label.isNullOrBlank()) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = display,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = VercelBlack,
            modifier = Modifier
                .border(
                    width = 1.dp,
                    color = Gray100,
                    shape = RoundedCornerShape(6.dp)
                )
                .clickable {
                    TimePickerDialog(
                        context,
                        { _, selectedHour, selectedMinute ->
                            onTimeSelected((selectedHour * 60) + selectedMinute)
                        },
                        hour,
                        minute,
                        true
                    ).show()
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MetricSnapshotCard(snapshotText: String) {
    VercelCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Text(
            text = snapshotText,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall,
        color = Gray500
    )
}

@Composable
private fun EmptyCard(message: String) {
    VercelCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Card(
        shape = RoundedCornerShape(999.dp),
        colors = CardDefaults.cardColors(containerColor = BadgeBlueBg)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = BadgeBlueText)
            Text(value, style = MaterialTheme.typography.labelLarge, color = BadgeBlueText)
        }
    }
}

@Composable
private fun RawRecordRow(record: RawRecordLine) {
    VercelCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = record.timeLabel,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = record.valueLabel,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun InfoMessageCard(
    message: String,
    action: @Composable (() -> Unit)? = null
) {
    VercelCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        containerColor = BadgeBlueBg
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = message,
                textAlign = TextAlign.Start,
                style = MaterialTheme.typography.bodyMedium,
                color = VercelBlack
            )
            if (action != null) action()
        }
    }
}

private fun metricSeries(
    metric: RecoveryMetric,
    recoverySummaries: List<DailyRecoverySummaryEntity>,
    maxPoints: Int
): List<Double> {
    return recoverySummaries
        .asReversed()
        .mapNotNull { summary ->
            when (metric) {
                RecoveryMetric.RESTING_HR -> summary.restingHrAvgBpm
                RecoveryMetric.HRV -> summary.hrvRmssdAvgMs
                RecoveryMetric.SLEEP_DURATION -> summary.sleepDurationMinutes?.toDouble()?.div(60.0)
            }
        }
        .takeLast(maxPoints)
}

private fun metricValueLabel(metric: RecoveryMetric, value: Double): String {
    return when (metric) {
        RecoveryMetric.RESTING_HR -> "${value.roundToInt()} bpm"
        RecoveryMetric.HRV -> "${value.format(1)} ms"
        RecoveryMetric.SLEEP_DURATION -> "${value.format(1)} h"
    }
}

private fun metricDeltaLabel(metric: RecoveryMetric, delta: Double): String {
    val sign = when {
        delta > 0.0 -> "+"
        delta < 0.0 -> "-"
        else -> ""
    }
    val magnitude = when (metric) {
        RecoveryMetric.RESTING_HR -> "${abs(delta).roundToInt()} bpm"
        RecoveryMetric.HRV -> "${abs(delta).format(1)} ms"
        RecoveryMetric.SLEEP_DURATION -> "${abs(delta).format(1)} h"
    }
    return "$sign$magnitude"
}

private fun baselineIconColor(
    metric: RecoveryMetric,
    percentDiff: Double
): Color {
    if (percentDiff == 0.0) return Gray500
    return when (metric) {
        RecoveryMetric.RESTING_HR -> {
            if (percentDiff < 0.0) MetricPositiveGreen else MetricNegativeRed
        }
        RecoveryMetric.HRV, RecoveryMetric.SLEEP_DURATION -> {
            if (percentDiff > 0.0) MetricPositiveGreen else MetricNegativeRed
        }
    }
}

private fun Double.format(decimals: Int): String = "%.${decimals}f".format(Locale.US, this)
