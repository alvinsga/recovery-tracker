package com.example.recoverytracker.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recoverytracker.data.analysis.BehaviorDefinition
import com.example.recoverytracker.data.analysis.BehaviorInputType
import com.example.recoverytracker.data.analysis.BehaviorType
import com.example.recoverytracker.data.analysis.InsightAnalyzer
import com.example.recoverytracker.data.analysis.InsightBundle
import com.example.recoverytracker.data.analysis.MetricSnapshot
import com.example.recoverytracker.data.analysis.RecoveryMetric
import com.example.recoverytracker.data.analysis.builtInBehaviorDefinition
import com.example.recoverytracker.data.analysis.builtInBehaviorId
import com.example.recoverytracker.data.analysis.customBehaviorId
import com.example.recoverytracker.data.health.HealthConnectAvailability
import com.example.recoverytracker.data.local.DailyBehaviorLogEntity
import com.example.recoverytracker.data.repository.RawHealthConnectData
import com.example.recoverytracker.data.repository.RecoveryRepository
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repository: RecoveryRepository,
    private val homeSettingsStore: HomeSettingsStore,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val clock: Clock = Clock.system(zoneId)
) : ViewModel() {
    private companion object {
        const val INITIAL_MIN_GROUP_SIZE = 3
        const val INITIAL_HRV_WEIGHT = 0.5
        const val INITIAL_RHR_WEIGHT = 0.3
        const val INITIAL_SLEEP_WEIGHT = 0.2
        const val INITIAL_SLEEP_TARGET_HOURS = 8.0
        const val AUTO_SAVE_DEBOUNCE_MILLIS = 450L
    }

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val requiredPermissions: Set<String> = repository.requiredPermissions()

    private val selectedAnalysisStartDate = MutableStateFlow(defaultAnalysisStartDate())
    private val selectedLogDate = MutableStateFlow(defaultLogDate())
    private val behaviorAssociationsWindow = MutableStateFlow(AnalysisWindowOption.SINCE_START_DATE)
    private val doseResponseWindow = MutableStateFlow(AnalysisWindowOption.SINCE_START_DATE)
    private val riskLikelihoodWindow = MutableStateFlow(AnalysisWindowOption.SINCE_START_DATE)
    private val minGroupSize = MutableStateFlow(INITIAL_MIN_GROUP_SIZE)
    private val hrvWeight = MutableStateFlow(INITIAL_HRV_WEIGHT)
    private val rhrWeight = MutableStateFlow(INITIAL_RHR_WEIGHT)
    private val sleepWeight = MutableStateFlow(INITIAL_SLEEP_WEIGHT)
    private val sleepTargetHours = MutableStateFlow(INITIAL_SLEEP_TARGET_HOURS)
    private val defaultLateMealTimeMinutes = MutableStateFlow(BehaviorDraft.INITIAL_DEFAULT_LATE_MEAL_TIME_MINUTES)
    private val defaultCaffeineTimeMinutes = MutableStateFlow(BehaviorDraft.INITIAL_DEFAULT_CAFFEINE_TIME_MINUTES)
    private val initialBehaviorLibrary = defaultBehaviorLibrary()
    private val behaviorLibrary = MutableStateFlow(initialBehaviorLibrary)
    private val trackedBehaviorIds = MutableStateFlow(initialBehaviorLibrary.map { it.id }.toSet())
    private var analyticsCollectionJob: Job? = null
    private var selectedDateCollectionJob: Job? = null
    private var autoSaveJob: Job? = null
    private var selectedDatePersistedBehavior: DailyBehaviorLogEntity? = null

    init {
        loadPersistedSettings()
        checkHealthConnectAndLoad()
    }

    private fun loadPersistedSettings() {
        val defaults = PersistedHomeSettings(
            analysisStartDate = defaultAnalysisStartDate(),
            behaviorAssociationsWindow = AnalysisWindowOption.SINCE_START_DATE,
            doseResponseWindow = AnalysisWindowOption.SINCE_START_DATE,
            riskLikelihoodWindow = AnalysisWindowOption.SINCE_START_DATE,
            minGroupSize = INITIAL_MIN_GROUP_SIZE,
            hrvWeight = INITIAL_HRV_WEIGHT,
            rhrWeight = INITIAL_RHR_WEIGHT,
            sleepWeight = INITIAL_SLEEP_WEIGHT,
            sleepTargetHours = INITIAL_SLEEP_TARGET_HOURS,
            defaultLateMealTimeMinutes = BehaviorDraft.INITIAL_DEFAULT_LATE_MEAL_TIME_MINUTES,
            defaultCaffeineTimeMinutes = BehaviorDraft.INITIAL_DEFAULT_CAFFEINE_TIME_MINUTES,
            behaviorLibrary = initialBehaviorLibrary,
            trackedBehaviorIds = initialBehaviorLibrary.map { it.id }.toSet()
        )
        val persisted = homeSettingsStore.load(defaults)
        val persistedWithIcons = resolveBehaviorIcons(persisted.behaviorLibrary)
        val boundedStartDate = persisted.analysisStartDate.coerceAtMost(today())
        selectedAnalysisStartDate.value = boundedStartDate
        selectedLogDate.value = selectedLogDate.value.coerceAtLeast(boundedStartDate).coerceAtMost(today())
        behaviorAssociationsWindow.value = persisted.behaviorAssociationsWindow
        doseResponseWindow.value = persisted.doseResponseWindow
        riskLikelihoodWindow.value = persisted.riskLikelihoodWindow
        minGroupSize.value = persisted.minGroupSize.coerceAtLeast(1)
        hrvWeight.value = persisted.hrvWeight
        rhrWeight.value = persisted.rhrWeight
        sleepWeight.value = persisted.sleepWeight
        sleepTargetHours.value = persisted.sleepTargetHours.takeIf { it > 0.0 } ?: INITIAL_SLEEP_TARGET_HOURS
        defaultLateMealTimeMinutes.value = persisted.defaultLateMealTimeMinutes.coerceIn(0, (23 * 60) + 59)
        defaultCaffeineTimeMinutes.value = persisted.defaultCaffeineTimeMinutes.coerceIn(0, (23 * 60) + 59)
        behaviorLibrary.value = persistedWithIcons
        trackedBehaviorIds.value = persisted.trackedBehaviorIds
        if (persistedWithIcons != persisted.behaviorLibrary) {
            persistSettings()
        }
    }

    private fun persistSettings() {
        homeSettingsStore.save(
            PersistedHomeSettings(
                analysisStartDate = selectedAnalysisStartDate.value,
                behaviorAssociationsWindow = behaviorAssociationsWindow.value,
                doseResponseWindow = doseResponseWindow.value,
                riskLikelihoodWindow = riskLikelihoodWindow.value,
                minGroupSize = minGroupSize.value,
                hrvWeight = hrvWeight.value,
                rhrWeight = rhrWeight.value,
                sleepWeight = sleepWeight.value,
                sleepTargetHours = sleepTargetHours.value,
                defaultLateMealTimeMinutes = defaultLateMealTimeMinutes.value,
                defaultCaffeineTimeMinutes = defaultCaffeineTimeMinutes.value,
                behaviorLibrary = behaviorLibrary.value,
                trackedBehaviorIds = trackedBehaviorIds.value
            )
        )
    }

    fun checkHealthConnectAndLoad() {
        viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            when (repository.getAvailability()) {
                HealthConnectAvailability.AVAILABLE -> {
                    startCollectionsIfNeeded()
                    loadGrantedPermissions()
                    refresh()
                }

                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED -> {
                    stopCollections()
                    _uiState.value = HomeUiState.NeedsHealthConnect(
                        message = "Health Connect needs an update before this app can read data."
                    )
                }

                HealthConnectAvailability.UNAVAILABLE -> {
                    stopCollections()
                    _uiState.value = HomeUiState.NeedsHealthConnect(
                        message = "Health Connect is unavailable on this device."
                    )
                }
            }
        }
    }

    fun onPermissionsResult(@Suppress("UNUSED_PARAMETER") grantedPermissions: Set<String>) {
        viewModelScope.launch {
            loadGrantedPermissions()
            refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(isRefreshing = true, transientMessage = null)
                } else {
                    current
                }
            }
            val startDate = collectionFetchStartDate()
            val rangeDays = ChronoUnit.DAYS.between(startDate, today()).coerceAtLeast(0) + 1L
            val result = repository.refreshRecentRecovery(days = rangeDays)
            loadGrantedPermissions()
            _uiState.update { current ->
                when (current) {
                    is HomeUiState.Ready -> {
                        val failureMessage = result.exceptionOrNull()?.localizedMessage
                        current.copy(
                            isRefreshing = false,
                            transientMessage = failureMessage
                        )
                    }

                    else -> current
                }
            }
        }
    }

    fun dismissMessage() {
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(transientMessage = null)
            } else {
                current
            }
        }
    }

    fun selectLogDate(date: LocalDate) {
        viewModelScope.launch {
            flushPendingBehaviorSaveInternal()
            val boundedDate = date.coerceAtMost(today()).coerceAtLeast(analysisStartDate())
            selectedLogDate.value = boundedDate
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(
                        selectedLogDate = boundedDate,
                        transientMessage = null
                    )
                } else {
                    current
                }
            }
        }
    }

    fun moveLogDateBy(days: Long) {
        selectLogDate(selectedLogDate.value.plusDays(days))
    }

    fun showTodayLogDate() {
        selectLogDate(today())
    }

    fun setAnalysisStartDate(date: LocalDate) {
        viewModelScope.launch {
            val bounded = date.coerceAtMost(today())
            selectedAnalysisStartDate.value = bounded
            selectedLogDate.value = selectedLogDate.value.coerceAtLeast(bounded)
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(
                        analysisStartDate = bounded,
                        selectedLogDate = selectedLogDate.value,
                        transientMessage = null
                    )
                } else {
                    current
                }
            }
            persistSettings()
            restartAnalyticsCollection(shouldRefresh = true)
        }
    }

    fun setBehaviorAssociationsWindow(option: AnalysisWindowOption) {
        behaviorAssociationsWindow.value = option
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(behaviorAssociationsWindow = option, transientMessage = null)
            } else {
                current
            }
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setDoseResponseWindow(option: AnalysisWindowOption) {
        doseResponseWindow.value = option
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(doseResponseWindow = option, transientMessage = null)
            } else {
                current
            }
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setRiskLikelihoodWindow(option: AnalysisWindowOption) {
        riskLikelihoodWindow.value = option
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(riskLikelihoodWindow = option, transientMessage = null)
            } else {
                current
            }
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setMinGroupSize(value: String) {
        val parsed = value.trim().toIntOrNull() ?: return
        if (parsed < 1) return
        minGroupSize.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(minGroupSize = parsed, transientMessage = null) else current
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setHrvWeight(value: String) {
        val parsed = value.trim().toDoubleOrNull() ?: return
        hrvWeight.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(hrvWeight = parsed, transientMessage = null) else current
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setRhrWeight(value: String) {
        val parsed = value.trim().toDoubleOrNull() ?: return
        rhrWeight.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(rhrWeight = parsed, transientMessage = null) else current
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setSleepWeight(value: String) {
        val parsed = value.trim().toDoubleOrNull() ?: return
        sleepWeight.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(sleepWeight = parsed, transientMessage = null) else current
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setSleepTargetHours(value: String) {
        val parsed = value.trim().toDoubleOrNull() ?: return
        if (parsed <= 0.0) return
        sleepTargetHours.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(sleepTargetHours = parsed, transientMessage = null) else current
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setDefaultLateMealTimeMinutes(parsed: Int) {
        if (parsed !in 0..(23 * 60 + 59)) return
        defaultLateMealTimeMinutes.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(defaultLateMealTimeMinutes = parsed, transientMessage = null) else current
        }
        persistSettings()
    }

    fun setDefaultCaffeineTimeMinutes(parsed: Int) {
        if (parsed !in 0..(23 * 60 + 59)) return
        defaultCaffeineTimeMinutes.value = parsed
        _uiState.update { current ->
            if (current is HomeUiState.Ready) current.copy(defaultCaffeineTimeMinutes = parsed, transientMessage = null) else current
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun setBehaviorSelected(behaviorId: String, selected: Boolean) {
        val definition = behaviorLibrary.value.firstOrNull { it.id == behaviorId } ?: return
        updateDraft { draft ->
            val existing = draft.behaviorValues[behaviorId] ?: BehaviorValueDraft()
            val updated = when (definition.inputType) {
                BehaviorInputType.TOGGLE -> existing.copy(enabled = selected)
                BehaviorInputType.NUMBER -> existing.copy(
                    numericInput = if (selected) {
                        existing.numericInput.takeIf { it.isNotBlank() } ?: defaultNumericInputForBehavior(behaviorId)
                    } else {
                        ""
                    }
                )
                BehaviorInputType.TIME -> existing.copy(
                    timeMinutes = if (selected) {
                        existing.timeMinutes ?: defaultTimeForBehavior(behaviorId)
                    } else {
                        null
                    }
                )
            }
            draft.copy(behaviorValues = draft.behaviorValues + (behaviorId to updated))
        }
    }

    fun setBehaviorNumericInput(behaviorId: String, value: String) {
        if (behaviorLibrary.value.none { it.id == behaviorId }) return
        updateDraft { draft ->
            val existing = draft.behaviorValues[behaviorId] ?: BehaviorValueDraft()
            draft.copy(behaviorValues = draft.behaviorValues + (behaviorId to existing.copy(numericInput = value)))
        }
    }

    fun setBehaviorTimeMinutes(behaviorId: String, value: Int) {
        if (behaviorLibrary.value.none { it.id == behaviorId }) return
        updateDraft { draft ->
            val existing = draft.behaviorValues[behaviorId] ?: BehaviorValueDraft()
            draft.copy(behaviorValues = draft.behaviorValues + (behaviorId to existing.copy(timeMinutes = value)))
        }
    }

    fun clearBehaviorTime(behaviorId: String) {
        if (behaviorLibrary.value.none { it.id == behaviorId }) return
        updateDraft { draft ->
            val existing = draft.behaviorValues[behaviorId] ?: BehaviorValueDraft()
            draft.copy(behaviorValues = draft.behaviorValues + (behaviorId to existing.copy(timeMinutes = null)))
        }
    }

    fun setBehaviorTracked(behaviorId: String, tracked: Boolean) {
        if (behaviorLibrary.value.none { it.id == behaviorId }) return
        val updated = trackedBehaviorIds.value.toMutableSet().apply {
            if (tracked) add(behaviorId) else remove(behaviorId)
        }
        trackedBehaviorIds.value = updated
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(trackedBehaviorIds = updated, transientMessage = null)
            } else {
                current
            }
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun addBehavior(rawName: String, inputType: BehaviorInputType) {
        val normalized = rawName
            .trim()
            .replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) return

        val existing = behaviorLibrary.value.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
        if (existing != null) {
            setBehaviorTracked(existing.id, tracked = true)
            return
        }

        val behaviorId = customBehaviorId(normalized)
        val addedBehavior = BehaviorLibraryDefinition(
            id = behaviorId,
            name = normalized,
            inputType = inputType,
            iconEmoji = defaultBehaviorIconForId(behaviorId)
        )
        val updatedBehaviors = (behaviorLibrary.value + addedBehavior).sortedBy { it.name.lowercase(Locale.US) }
        val updatedTracked = trackedBehaviorIds.value + addedBehavior.id
        behaviorLibrary.value = updatedBehaviors
        trackedBehaviorIds.value = updatedTracked
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(
                    behaviorLibrary = updatedBehaviors,
                    trackedBehaviorIds = updatedTracked,
                    transientMessage = null
                )
            } else {
                current
            }
        }
        persistSettings()
        restartAnalyticsCollection()
    }

    fun updateBehavior(
        behaviorId: String,
        rawName: String,
        inputType: BehaviorInputType,
        rawIconEmoji: String
    ) {
        val existing = behaviorLibrary.value.firstOrNull { it.id == behaviorId } ?: return
        val normalized = rawName
            .trim()
            .replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) return
        val normalizedIconEmoji = normalizeBehaviorIconEmoji(rawIconEmoji) ?: defaultBehaviorIconForId(behaviorId)

        val duplicate = behaviorLibrary.value.firstOrNull {
            it.id != behaviorId && it.name.equals(normalized, ignoreCase = true)
        }
        if (duplicate != null) {
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(transientMessage = "A behavior named \"$normalized\" already exists.")
                } else {
                    current
                }
            }
            return
        }

        val inputTypeChanged = existing.inputType != inputType
        val nameChanged = existing.name != normalized
        val iconChanged = existing.iconEmoji != normalizedIconEmoji
        if (!inputTypeChanged && !nameChanged && !iconChanged) return

        val updatedBehavior = existing.copy(
            name = normalized,
            inputType = inputType,
            iconEmoji = normalizedIconEmoji
        )
        val updatedBehaviors = behaviorLibrary.value
            .map { definition ->
                if (definition.id == behaviorId) updatedBehavior else definition
            }
            .sortedBy { it.name.lowercase(Locale.US) }
        behaviorLibrary.value = updatedBehaviors
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                val migratedDraft = if (inputTypeChanged) {
                    val currentValue = current.behaviorDraft.behaviorValues[behaviorId] ?: BehaviorValueDraft()
                    val migratedValue = migrateBehaviorDraftValue(
                        value = currentValue,
                        behaviorId = behaviorId,
                        previousInputType = existing.inputType,
                        updatedInputType = inputType
                    )
                    current.behaviorDraft.copy(
                        behaviorValues = current.behaviorDraft.behaviorValues + (behaviorId to migratedValue)
                    )
                } else {
                    current.behaviorDraft
                }
                current.copy(
                    behaviorLibrary = updatedBehaviors,
                    behaviorDraft = migratedDraft,
                    transientMessage = null
                )
            } else {
                current
            }
        }
        persistSettings()
        if (inputTypeChanged) {
            scheduleAutoSave()
        }
        restartAnalyticsCollection()
    }

    fun removeBehavior(behaviorId: String) {
        val behavior = behaviorLibrary.value.firstOrNull { it.id == behaviorId } ?: return
        val updatedBehaviors = behaviorLibrary.value.filterNot { it.id == behaviorId }
        val updatedTracked = trackedBehaviorIds.value - behaviorId
        behaviorLibrary.value = updatedBehaviors
        trackedBehaviorIds.value = updatedTracked

        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(
                    behaviorLibrary = updatedBehaviors,
                    trackedBehaviorIds = updatedTracked,
                    behaviorDraft = current.behaviorDraft.copy(
                        behaviorValues = current.behaviorDraft.behaviorValues - behaviorId
                    ),
                    transientMessage = null
                )
            } else {
                current
            }
        }
        persistSettings()
        scheduleAutoSave()

        viewModelScope.launch {
            runCatching {
                purgeBehaviorFromStoredLogs(behaviorId)
            }.onFailure { error ->
                _uiState.update { current ->
                    if (current is HomeUiState.Ready) {
                        current.copy(
                            transientMessage = error.localizedMessage
                                ?: "Could not fully remove historical values for ${behavior.name}."
                        )
                    } else {
                        current
                    }
                }
            }
        }
        restartAnalyticsCollection()
    }

    fun flushPendingBehaviorSave() {
        viewModelScope.launch {
            flushPendingBehaviorSaveInternal()
        }
    }

    fun loadRawHealthConnectData() {
        viewModelScope.launch {
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(
                        isRawDataLoading = true,
                        rawDataError = null
                    )
                } else {
                    current
                }
            }

            val result = repository.readRawHealthConnectData(
                startDate = collectionFetchStartDate(),
                endDate = today()
            )

            _uiState.update { current ->
                if (current !is HomeUiState.Ready) return@update current
                result.fold(
                    onSuccess = { raw ->
                        current.copy(
                            rawData = toRawDataUiModel(raw),
                            isRawDataLoading = false,
                            rawDataError = null
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            isRawDataLoading = false,
                            rawDataError = error.localizedMessage ?: "Could not read raw Health Connect data."
                        )
                    }
                )
            }
        }
    }

    fun exportDatabase(destination: Uri) {
        viewModelScope.launch {
            flushPendingBehaviorSaveInternal()
            val result = repository.exportDatabase(destination)
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(
                        transientMessage = result.fold(
                            onSuccess = { "Database exported as a standard SQLite (.sqlite) file." },
                            onFailure = { it.localizedMessage ?: "Could not export database." }
                        )
                    )
                } else {
                    current
                }
            }
        }
    }

    fun importDatabase(source: Uri) {
        viewModelScope.launch {
            flushPendingBehaviorSaveInternal()
            val result = repository.importDatabase(source)
            if (result.isSuccess) {
                restartAnalyticsCollection()
            }
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(
                        transientMessage = result.fold(
                            onSuccess = { "Database imported successfully from SQLite backup." },
                            onFailure = { it.localizedMessage ?: "Could not import database." }
                        )
                    )
                } else {
                    current
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startCollectionsIfNeeded() {
        if (analyticsCollectionJob == null) {
            analyticsCollectionJob = viewModelScope.launch {
                val endDate = today()
                val recoveryStart = collectionFetchStartDate().coerceAtMost(endDate)
                val behaviorStart = recoveryStart.minusDays(1)
                val behaviorEnd = endDate.minusDays(1)

                combine(
                    repository.observeRecoveryRange(recoveryStart, endDate),
                    repository.observeBehaviorRange(behaviorStart, behaviorEnd)
                ) { recovery, behaviors ->
                    recovery to behaviors
                }.collectLatest { (recovery, behaviors) ->
                    val now = today()
                    val startDate = analysisStartDate().coerceAtMost(now)
                    val behaviorStartDate = resolveWindowStart(
                        option = behaviorAssociationsWindow.value,
                        startDate = startDate,
                        now = now
                    )
                    val doseStartDate = resolveWindowStart(
                        option = doseResponseWindow.value,
                        startDate = startDate,
                        now = now
                    )
                    val riskStartDate = resolveWindowStart(
                        option = riskLikelihoodWindow.value,
                        startDate = startDate,
                        now = now
                    )
                    val selectedBehaviors = selectedBehaviorDefinitions()
                    val insights = InsightAnalyzer.analyze(
                        recoverySummaries = recovery,
                        behaviorLogs = behaviors,
                        today = now,
                        analysisStartDate = startDate,
                        behaviorAssociationsStartDate = behaviorStartDate,
                        doseResponseStartDate = doseStartDate,
                        riskLikelihoodStartDate = riskStartDate,
                        minGroupSize = minGroupSize.value,
                        hrvWeight = hrvWeight.value,
                        rhrWeight = rhrWeight.value,
                        sleepWeight = sleepWeight.value,
                        sleepTargetHours = sleepTargetHours.value,
                        behaviorDefinitions = selectedBehaviors
                    )
                    val yesterdayBehavior = behaviors.firstOrNull { it.date == now.minusDays(1).toString() }

                    _uiState.update { current ->
                        val previousReady = current as? HomeUiState.Ready
                        HomeUiState.Ready(
                            recoverySummaries = recovery,
                            insights = insights,
                            yesterdayBehavior = yesterdayBehavior,
                            selectedLogDate = previousReady?.selectedLogDate ?: selectedLogDate.value,
                            behaviorDraft = previousReady?.behaviorDraft ?: BehaviorDraft(),
                            behaviorLibrary = previousReady?.behaviorLibrary ?: behaviorLibrary.value,
                            trackedBehaviorIds = previousReady?.trackedBehaviorIds ?: trackedBehaviorIds.value,
                            minGroupSize = previousReady?.minGroupSize ?: minGroupSize.value,
                            hrvWeight = previousReady?.hrvWeight ?: hrvWeight.value,
                            rhrWeight = previousReady?.rhrWeight ?: rhrWeight.value,
                            sleepWeight = previousReady?.sleepWeight ?: sleepWeight.value,
                            sleepTargetHours = previousReady?.sleepTargetHours ?: sleepTargetHours.value,
                            defaultLateMealTimeMinutes = previousReady?.defaultLateMealTimeMinutes
                                ?: defaultLateMealTimeMinutes.value,
                            defaultCaffeineTimeMinutes = previousReady?.defaultCaffeineTimeMinutes
                                ?: defaultCaffeineTimeMinutes.value,
                            analysisStartDate = previousReady?.analysisStartDate ?: startDate,
                            behaviorAssociationsWindow = previousReady?.behaviorAssociationsWindow
                                ?: behaviorAssociationsWindow.value,
                            doseResponseWindow = previousReady?.doseResponseWindow ?: doseResponseWindow.value,
                            riskLikelihoodWindow = previousReady?.riskLikelihoodWindow
                                ?: riskLikelihoodWindow.value,
                            grantedPermissions = previousReady?.grantedPermissions ?: emptySet(),
                            requiredPermissions = requiredPermissions,
                            rawData = previousReady?.rawData,
                            isRawDataLoading = previousReady?.isRawDataLoading ?: false,
                            rawDataError = previousReady?.rawDataError,
                            isRefreshing = previousReady?.isRefreshing ?: false,
                            isSavingBehavior = previousReady?.isSavingBehavior ?: false,
                            transientMessage = previousReady?.transientMessage
                        )
                    }
                }
            }
        }

        if (selectedDateCollectionJob == null) {
            selectedDateCollectionJob = viewModelScope.launch {
                selectedLogDate.flatMapLatest { date ->
                    repository.observeBehaviorByDate(date)
                }.collectLatest { stored ->
                    selectedDatePersistedBehavior = stored
                    _uiState.update { current ->
                        if (current is HomeUiState.Ready) {
                            current.copy(
                                selectedLogDate = selectedLogDate.value,
                                behaviorDraft = stored.toDraft(behaviorLibrary.value)
                            )
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    private suspend fun loadGrantedPermissions() {
        val granted = repository.getGrantedPermissions()
        _uiState.update { current ->
            when (current) {
                is HomeUiState.Ready -> current.copy(grantedPermissions = granted)
                else -> HomeUiState.Ready(
                    recoverySummaries = emptyList(),
                    insights = emptyInsights(),
                    yesterdayBehavior = null,
                    selectedLogDate = selectedLogDate.value,
                    behaviorDraft = BehaviorDraft(),
                    behaviorLibrary = behaviorLibrary.value,
                    trackedBehaviorIds = trackedBehaviorIds.value,
                    minGroupSize = minGroupSize.value,
                    hrvWeight = hrvWeight.value,
                    rhrWeight = rhrWeight.value,
                    sleepWeight = sleepWeight.value,
                    sleepTargetHours = sleepTargetHours.value,
                    defaultLateMealTimeMinutes = defaultLateMealTimeMinutes.value,
                    defaultCaffeineTimeMinutes = defaultCaffeineTimeMinutes.value,
                    analysisStartDate = selectedAnalysisStartDate.value,
                    behaviorAssociationsWindow = behaviorAssociationsWindow.value,
                    doseResponseWindow = doseResponseWindow.value,
                    riskLikelihoodWindow = riskLikelihoodWindow.value,
                    grantedPermissions = granted,
                    requiredPermissions = requiredPermissions,
                    rawData = null,
                    isRawDataLoading = false,
                    rawDataError = null
                )
            }
        }
    }

    private fun stopCollections() {
        analyticsCollectionJob?.cancel()
        analyticsCollectionJob = null
        selectedDateCollectionJob?.cancel()
        selectedDateCollectionJob = null
        autoSaveJob?.cancel()
        autoSaveJob = null
    }

    private fun restartAnalyticsCollection(shouldRefresh: Boolean = false) {
        analyticsCollectionJob?.cancel()
        analyticsCollectionJob = null
        startCollectionsIfNeeded()
        if (shouldRefresh) {
            refresh()
        }
    }

    private fun updateDraft(transform: (BehaviorDraft) -> BehaviorDraft) {
        _uiState.update { current ->
            if (current is HomeUiState.Ready) {
                current.copy(
                    behaviorDraft = transform(current.behaviorDraft),
                    transientMessage = null
                )
            } else {
                current
            }
        }
        scheduleAutoSave()
    }

    private fun DailyBehaviorLogEntity?.toDraft(definitions: List<BehaviorLibraryDefinition>): BehaviorDraft {
        val storedStates = this?.customBehaviorStates.decodeCustomBehaviorStates()
        return BehaviorDraft(
            behaviorValues = definitions.associate { definition ->
                val stored = storedStates?.get(definition.id)
                definition.id to when (definition.inputType) {
                    BehaviorInputType.TOGGLE -> BehaviorValueDraft(
                        enabled = stored?.toBooleanStoredValue() ?: false
                    )
                    BehaviorInputType.NUMBER -> BehaviorValueDraft(
                        numericInput = stored?.toNumberStoredValue().orEmpty()
                    )
                    BehaviorInputType.TIME -> BehaviorValueDraft(
                        timeMinutes = stored?.toTimeStoredValue()
                    )
                }
            }
        )
    }

    private fun defaultAnalysisStartDate(): LocalDate = today().minusDays(30)

    private fun defaultLogDate(): LocalDate = today().minusDays(1).coerceAtLeast(analysisStartDate())

    private fun today(): LocalDate = LocalDate.now(clock.withZone(zoneId))

    private fun analysisStartDate(): LocalDate = selectedAnalysisStartDate.value

    private fun collectionFetchStartDate(): LocalDate {
        val thirtyDayStart = today().minusDays(30)
        val startDate = analysisStartDate()
        return if (startDate.isBefore(thirtyDayStart)) startDate else thirtyDayStart
    }

    private fun defaultBehaviorLibrary(): List<BehaviorLibraryDefinition> {
        return BehaviorType.entries.map { type ->
            val builtIn = builtInBehaviorDefinition(type)
            BehaviorLibraryDefinition(
                id = builtIn.id,
                name = type.displayName,
                inputType = builtIn.inputType,
                iconEmoji = defaultBehaviorIconForId(builtIn.id)
            )
        }
    }

    private fun defaultBehaviorIconForId(behaviorId: String): String {
        return when (behaviorId) {
            builtInBehaviorId(BehaviorType.ALCOHOL) -> "\uD83C\uDF77"
            builtInBehaviorId(BehaviorType.LATE_MEAL) -> "\uD83C\uDF7D"
            builtInBehaviorId(BehaviorType.HIGH_SUGAR) -> "\uD83C\uDF6C"
            builtInBehaviorId(BehaviorType.CAFFEINE) -> "\u2615"
            builtInBehaviorId(BehaviorType.CANNABIS) -> "\uD83C\uDF3F"
            builtInBehaviorId(BehaviorType.MEDITATION) -> "\uD83E\uDDD8"
            builtInBehaviorId(BehaviorType.ZONE_TWO_CARDIO) -> "\uD83C\uDFC3"
            builtInBehaviorId(BehaviorType.HYDRATION) -> "\uD83D\uDCA7"
            builtInBehaviorId(BehaviorType.SCREEN_USED_BEFORE_BED) -> "\uD83D\uDCF1"
            builtInBehaviorId(BehaviorType.MAGNESIUM) -> "\uD83D\uDC8A"
            builtInBehaviorId(BehaviorType.TRAVEL) -> "\u2708\uFE0F"
            else -> "\u2795"
        }
    }

    private fun normalizeBehaviorIconEmoji(rawIconEmoji: String): String? {
        return rawIconEmoji.trim().takeIf { it.isNotEmpty() }
    }

    private fun resolveBehaviorIcons(
        behaviorDefinitions: List<BehaviorLibraryDefinition>
    ): List<BehaviorLibraryDefinition> {
        return behaviorDefinitions.map { definition ->
            val icon = definition.iconEmoji?.trim().takeIf { !it.isNullOrEmpty() }
                ?: defaultBehaviorIconForId(definition.id)
            if (icon == definition.iconEmoji) {
                definition
            } else {
                definition.copy(iconEmoji = icon)
            }
        }
    }

    private fun defaultTimeForBehavior(behaviorId: String): Int {
        return when (behaviorId) {
            builtInBehaviorId(BehaviorType.LATE_MEAL) -> defaultLateMealTimeMinutes.value
            builtInBehaviorId(BehaviorType.CAFFEINE) -> defaultCaffeineTimeMinutes.value
            else -> 12 * 60
        }
    }

    private fun defaultNumericInputForBehavior(behaviorId: String): String {
        return when (behaviorId) {
            builtInBehaviorId(BehaviorType.ZONE_TWO_CARDIO) -> BehaviorDraft.INITIAL_DEFAULT_ZONE_TWO_CARDIO_MINUTES.toString()
            else -> "1"
        }
    }

    private fun migrateBehaviorDraftValue(
        value: BehaviorValueDraft,
        behaviorId: String,
        previousInputType: BehaviorInputType,
        updatedInputType: BehaviorInputType
    ): BehaviorValueDraft {
        if (previousInputType == updatedInputType) return value

        return when (updatedInputType) {
            BehaviorInputType.TOGGLE -> BehaviorValueDraft(
                enabled = when (previousInputType) {
                    BehaviorInputType.TOGGLE -> value.enabled
                    BehaviorInputType.NUMBER -> value.numericInput.trim().isNotEmpty()
                    BehaviorInputType.TIME -> value.timeMinutes != null
                }
            )

            BehaviorInputType.NUMBER -> BehaviorValueDraft(
                numericInput = when (previousInputType) {
                    BehaviorInputType.TOGGLE -> {
                        if (value.enabled) defaultNumericInputForBehavior(behaviorId) else ""
                    }
                    BehaviorInputType.NUMBER -> value.numericInput
                    BehaviorInputType.TIME -> value.timeMinutes?.toString().orEmpty()
                }
            )

            BehaviorInputType.TIME -> BehaviorValueDraft(
                timeMinutes = when (previousInputType) {
                    BehaviorInputType.TOGGLE -> {
                        if (value.enabled) defaultTimeForBehavior(behaviorId) else null
                    }
                    BehaviorInputType.NUMBER -> {
                        value.numericInput.trim()
                            .takeIf(String::isNotEmpty)
                            ?.let { defaultTimeForBehavior(behaviorId) }
                    }
                    BehaviorInputType.TIME -> value.timeMinutes
                }
            )
        }
    }

    private fun selectedBehaviorDefinitions(): List<BehaviorDefinition> {
        return behaviorLibrary.value
            .filter { trackedBehaviorIds.value.contains(it.id) }
            .map { definition ->
                BehaviorDefinition(
                    id = definition.id,
                    displayName = definition.name,
                    inputType = definition.inputType
                )
            }
    }

    private fun resolveWindowStart(
        option: AnalysisWindowOption,
        startDate: LocalDate,
        now: LocalDate
    ): LocalDate {
        val rawStart = when (option) {
            AnalysisWindowOption.DAYS_7 -> now.minusDays(6)
            AnalysisWindowOption.DAYS_30 -> now.minusDays(29)
            AnalysisWindowOption.SINCE_START_DATE -> startDate
        }
        return rawStart
            .coerceAtLeast(startDate)
            .coerceAtMost(now)
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DEBOUNCE_MILLIS)
            persistBehaviorFromCurrentState()
        }
    }

    private suspend fun flushPendingBehaviorSaveInternal() {
        autoSaveJob?.cancel()
        autoSaveJob = null
        persistBehaviorFromCurrentState()
    }

    private suspend fun persistBehaviorFromCurrentState() {
        val readyState = _uiState.value as? HomeUiState.Ready ?: return
        val entry = buildBehaviorEntity(readyState)
        if (selectedDatePersistedBehavior == null && entry.isDefaultNoBehavior()) return
        if (entry.hasSameBehaviorValuesAs(selectedDatePersistedBehavior)) return

        runCatching {
            repository.upsertBehavior(entry)
        }.onSuccess {
            selectedDatePersistedBehavior = entry
        }.onFailure { error ->
            _uiState.update { current ->
                if (current is HomeUiState.Ready) {
                    current.copy(
                        transientMessage = error.localizedMessage ?: "Could not auto-save behaviors."
                    )
                } else {
                    current
                }
            }
        }
    }

    private suspend fun purgeBehaviorFromStoredLogs(behaviorId: String) {
        val allEntries = repository.readAllBehaviorLogs()
        if (allEntries.isEmpty()) return

        val updatedEntries = allEntries.mapNotNull { entry ->
            val currentMap = entry.customBehaviorStates.decodeCustomBehaviorStates()
            if (!currentMap.containsKey(behaviorId)) return@mapNotNull null
            entry.copy(
                customBehaviorStates = (currentMap - behaviorId).encodeCustomBehaviorStates(),
                updatedAtEpochMillis = System.currentTimeMillis()
            )
        }

        repository.upsertBehaviorLogs(updatedEntries)
    }

    private fun buildBehaviorEntity(readyState: HomeUiState.Ready): DailyBehaviorLogEntity {
        val encodedStates = readyState.behaviorLibrary
            .mapNotNull { definition ->
                val value = readyState.behaviorDraft.behaviorValues[definition.id] ?: BehaviorValueDraft()
                val encoded = when (definition.inputType) {
                    BehaviorInputType.TOGGLE -> if (value.enabled) "b1" else null
                    BehaviorInputType.NUMBER -> value.numericInput.trim()
                        .takeIf(String::isNotEmpty)
                        ?.toDoubleOrNull()
                        ?.let { "n$it" }
                    BehaviorInputType.TIME -> value.timeMinutes?.let { "t$it" }
                } ?: return@mapNotNull null
                definition.id to encoded
            }
            .toMap()
            .encodeCustomBehaviorStates()
        return DailyBehaviorLogEntity(
            date = readyState.selectedLogDate.toString(),
            alcoholEnabled = null,
            alcoholUnits = null,
            lateMealEnabled = null,
            mealTimeMinutes = null,
            highSugar = null,
            caffeineAfterNoon = null,
            lastCaffeineTimeMinutes = null,
            drugs = null,
            meditation = null,
            zoneTwoCardioMinutes = null,
            hydration = null,
            screenUsedBeforeBed = null,
            magnesium = null,
            travel = null,
            customBehaviorStates = encodedStates,
            updatedAtEpochMillis = System.currentTimeMillis()
        )
    }

    private fun emptyInsights(): InsightBundle = InsightBundle(
        topInsights = emptyList(),
        metricSnapshots = RecoveryMetric.entries.map { metric ->
            MetricSnapshot(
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
        },
        behaviorComparisons = emptyList(),
        behaviorImpactSummaries = emptyList(),
        regressionSignals = emptyList()
    )

    private fun toRawDataUiModel(raw: RawHealthConnectData): RawDataUiModel {
        val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

        val restingByDay = raw.restingHeartRateSamples.groupBy { sample ->
            sample.time.atZone(zoneId).toLocalDate()
        }
        val hrvByDay = raw.hrvSamples.groupBy { sample ->
            sample.time.atZone(zoneId).toLocalDate()
        }
        val sleepByDay = raw.sleepSessions.groupBy { sample ->
            sample.startTime.atZone(zoneId).toLocalDate()
        }

        val days = buildList {
            var cursor = raw.endDate
            while (!cursor.isBefore(raw.startDate)) {
                add(cursor)
                cursor = cursor.minusDays(1)
            }
        }

        val rows = days.map { day ->
            RawDataDayRow(
                date = day.format(dateFormatter),
                restingHeartRateCount = restingByDay[day]?.size ?: 0,
                hrvCount = hrvByDay[day]?.size ?: 0,
                sleepSessionCount = sleepByDay[day]?.size ?: 0
            )
        }

        val hrvRecords = raw.hrvSamples
            .take(120)
            .map { sample ->
                RawRecordLine(
                    timeLabel = LocalDateTime.ofInstant(sample.time, zoneId).format(timestampFormatter),
                    valueLabel = "${sample.value.format(1)} ms"
                )
            }

        val restingRecords = raw.restingHeartRateSamples
            .take(120)
            .map { sample ->
                RawRecordLine(
                    timeLabel = LocalDateTime.ofInstant(sample.time, zoneId).format(timestampFormatter),
                    valueLabel = "${sample.value.format(1)} bpm"
                )
            }

        val sleepRecords = raw.sleepSessions
            .take(120)
            .map { session ->
                val start = LocalDateTime.ofInstant(session.startTime, zoneId).format(timestampFormatter)
                val end = LocalDateTime.ofInstant(session.endTime, zoneId).format(timestampFormatter)
                RawRecordLine(
                    timeLabel = start,
                    valueLabel = "to $end"
                )
            }

        val sourceSections = listOf(
            RawSourceSection(
                title = "HRV sources",
                sources = raw.hrvOrigins.map { RawSourceLine(it.sourcePackage, it.count) }
            ),
            RawSourceSection(
                title = "Resting HR sources",
                sources = raw.restingHeartRateOrigins.map { RawSourceLine(it.sourcePackage, it.count) }
            ),
            RawSourceSection(
                title = "Sleep sources",
                sources = raw.sleepOrigins.map { RawSourceLine(it.sourcePackage, it.count) }
            )
        )

        return RawDataUiModel(
            rangeLabel = "${raw.startDate} to ${raw.endDate}",
            totalRestingHeartRateSamples = raw.restingHeartRateSamples.size,
            totalHrvSamples = raw.hrvSamples.size,
            totalSleepSessions = raw.sleepSessions.size,
            dailyRows = rows,
            hrvRecords = hrvRecords,
            restingHeartRateRecords = restingRecords,
            sleepSessions = sleepRecords,
            sourceSections = sourceSections
        )
    }

}

private fun Double.format(decimals: Int): String = "%.${decimals}f".format(this)

private fun DailyBehaviorLogEntity.hasSameBehaviorValuesAs(other: DailyBehaviorLogEntity?): Boolean {
    if (other == null) return false
    return customBehaviorStates.decodeCustomBehaviorStates() == other.customBehaviorStates.decodeCustomBehaviorStates()
}

private fun DailyBehaviorLogEntity.isDefaultNoBehavior(): Boolean {
    return customBehaviorStates.decodeCustomBehaviorStates().isEmpty()
}

private fun String?.decodeCustomBehaviorStates(): Map<String, String> {
    if (this.isNullOrBlank()) return emptyMap()
    return this.split("&")
        .mapNotNull { token ->
            val index = token.indexOf('=')
            if (index <= 0 || index >= token.length - 1) return@mapNotNull null
            val key = runCatching {
                URLDecoder.decode(token.substring(0, index), StandardCharsets.UTF_8.name())
            }.getOrNull()?.trim().orEmpty()
            if (key.isBlank()) return@mapNotNull null
            key to token.substring(index + 1)
        }
        .toMap()
}

private fun Map<String, String>.encodeCustomBehaviorStates(): String? {
    if (isEmpty()) return null
    return entries
        .sortedBy { it.key.lowercase(Locale.US) }
        .joinToString("&") { (key, value) ->
            val encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8.name())
            "$encodedKey=$value"
        }
        .ifBlank { null }
}

private fun String.toBooleanStoredValue(): Boolean {
    return this == "b1" || this == "1" || this.equals("true", ignoreCase = true)
}

private fun String.toNumberStoredValue(): String? {
    return removePrefix("n").takeIf { it.toDoubleOrNull() != null }
}

private fun String.toTimeStoredValue(): Int? {
    return removePrefix("t").toIntOrNull()
}
