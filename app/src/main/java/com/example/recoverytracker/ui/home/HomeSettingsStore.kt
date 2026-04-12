package com.example.recoverytracker.ui.home

import android.content.Context
import android.content.SharedPreferences
import com.example.recoverytracker.data.analysis.BehaviorInputType
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate

data class PersistedHomeSettings(
    val analysisStartDate: LocalDate,
    val behaviorAssociationsWindow: AnalysisWindowOption,
    val doseResponseWindow: AnalysisWindowOption,
    val riskLikelihoodWindow: AnalysisWindowOption,
    val minGroupSize: Int,
    val hrvWeight: Double,
    val rhrWeight: Double,
    val sleepWeight: Double,
    val sleepTargetHours: Double,
    val defaultLateMealTimeMinutes: Int,
    val defaultCaffeineTimeMinutes: Int,
    val behaviorLibrary: List<BehaviorLibraryDefinition>,
    val trackedBehaviorIds: Set<String>
)

class HomeSettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(defaults: PersistedHomeSettings): PersistedHomeSettings {
        val rawStartDate = prefs.getString(KEY_ANALYSIS_START_DATE, null)
        val parsedStartDate = rawStartDate?.let { raw ->
            runCatching { LocalDate.parse(raw) }.getOrNull()
        }
        val behaviorWindow = prefs.getString(KEY_BEHAVIOR_ASSOCIATIONS_WINDOW, null)
            ?.toAnalysisWindowOptionOrNull()
            ?: defaults.behaviorAssociationsWindow
        val doseWindow = prefs.getString(KEY_DOSE_RESPONSE_WINDOW, null)
            ?.toAnalysisWindowOptionOrNull()
            ?: defaults.doseResponseWindow
        val riskWindow = prefs.getString(KEY_RISK_LIKELIHOOD_WINDOW, null)
            ?.toAnalysisWindowOptionOrNull()
            ?: defaults.riskLikelihoodWindow
        val behaviorLibrary = prefs.getStringSet(KEY_BEHAVIOR_LIBRARY, null)
            ?.mapNotNull { raw -> decodeBehaviorDefinition(raw) }
            ?.distinctBy { it.id }
            ?.ifEmpty { defaults.behaviorLibrary }
            ?: defaults.behaviorLibrary
        val behaviorIds = behaviorLibrary.map { it.id }.toSet()
        val trackedBehaviorIds = when (val stored = prefs.getStringSet(KEY_TRACKED_BEHAVIOR_IDS, null)) {
            null -> defaults.trackedBehaviorIds.intersect(behaviorIds).ifEmpty { behaviorIds }
            else -> stored.filter { behaviorIds.contains(it) }.toSet()
        }

        return PersistedHomeSettings(
            analysisStartDate = parsedStartDate ?: defaults.analysisStartDate,
            behaviorAssociationsWindow = behaviorWindow,
            doseResponseWindow = doseWindow,
            riskLikelihoodWindow = riskWindow,
            minGroupSize = prefs.getInt(KEY_MIN_GROUP_SIZE, defaults.minGroupSize),
            hrvWeight = prefs.getString(KEY_HRV_WEIGHT, null)?.toDoubleOrNull() ?: defaults.hrvWeight,
            rhrWeight = prefs.getString(KEY_RHR_WEIGHT, null)?.toDoubleOrNull() ?: defaults.rhrWeight,
            sleepWeight = prefs.getString(KEY_SLEEP_WEIGHT, null)?.toDoubleOrNull() ?: defaults.sleepWeight,
            sleepTargetHours = prefs.getString(KEY_SLEEP_TARGET_HOURS, null)?.toDoubleOrNull()
                ?: defaults.sleepTargetHours,
            defaultLateMealTimeMinutes = prefs.getInt(
                KEY_DEFAULT_LATE_MEAL_TIME_MINUTES,
                defaults.defaultLateMealTimeMinutes
            ),
            defaultCaffeineTimeMinutes = prefs.getInt(
                KEY_DEFAULT_CAFFEINE_TIME_MINUTES,
                defaults.defaultCaffeineTimeMinutes
            ),
            behaviorLibrary = behaviorLibrary,
            trackedBehaviorIds = trackedBehaviorIds
        )
    }

    fun save(settings: PersistedHomeSettings) {
        prefs.edit()
            .putString(KEY_ANALYSIS_START_DATE, settings.analysisStartDate.toString())
            .putString(KEY_BEHAVIOR_ASSOCIATIONS_WINDOW, settings.behaviorAssociationsWindow.name)
            .putString(KEY_DOSE_RESPONSE_WINDOW, settings.doseResponseWindow.name)
            .putString(KEY_RISK_LIKELIHOOD_WINDOW, settings.riskLikelihoodWindow.name)
            .putInt(KEY_MIN_GROUP_SIZE, settings.minGroupSize)
            .putString(KEY_HRV_WEIGHT, settings.hrvWeight.toString())
            .putString(KEY_RHR_WEIGHT, settings.rhrWeight.toString())
            .putString(KEY_SLEEP_WEIGHT, settings.sleepWeight.toString())
            .putString(KEY_SLEEP_TARGET_HOURS, settings.sleepTargetHours.toString())
            .putInt(KEY_DEFAULT_LATE_MEAL_TIME_MINUTES, settings.defaultLateMealTimeMinutes)
            .putInt(KEY_DEFAULT_CAFFEINE_TIME_MINUTES, settings.defaultCaffeineTimeMinutes)
            .putStringSet(KEY_BEHAVIOR_LIBRARY, settings.behaviorLibrary.map { encodeBehaviorDefinition(it) }.toSet())
            .putStringSet(KEY_TRACKED_BEHAVIOR_IDS, settings.trackedBehaviorIds)
            .apply()
    }

    private fun String.toAnalysisWindowOptionOrNull(): AnalysisWindowOption? {
        return runCatching { AnalysisWindowOption.valueOf(this) }.getOrNull()
    }

    private fun decodeBehaviorDefinition(raw: String): BehaviorLibraryDefinition? {
        val parts = raw.split('|')
        if (parts.size < 3) return null
        val id = parts[0].trim()
        if (id.isBlank()) return null
        val name = parts[1].trim()
        if (name.isBlank()) return null
        val inputType = runCatching { BehaviorInputType.valueOf(parts[2]) }.getOrNull()
            ?: BehaviorInputType.TOGGLE
        val iconEmoji = parts.getOrNull(3)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { encoded ->
                runCatching {
                    URLDecoder.decode(encoded, StandardCharsets.UTF_8.name())
                }.getOrNull()
            }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return BehaviorLibraryDefinition(
            id = id,
            name = name,
            inputType = inputType,
            iconEmoji = iconEmoji
        )
    }

    private fun encodeBehaviorDefinition(definition: BehaviorLibraryDefinition): String {
        val encodedIcon = definition.iconEmoji
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { icon ->
                URLEncoder.encode(icon, StandardCharsets.UTF_8.name())
            }
            .orEmpty()
        return "${definition.id.trim()}|${definition.name.trim()}|${definition.inputType.name}|$encodedIcon"
    }

    private companion object {
        const val PREFS_NAME = "home_settings"
        const val KEY_ANALYSIS_START_DATE = "analysis_start_date"
        const val KEY_BEHAVIOR_ASSOCIATIONS_WINDOW = "behavior_associations_window"
        const val KEY_DOSE_RESPONSE_WINDOW = "dose_response_window"
        const val KEY_RISK_LIKELIHOOD_WINDOW = "risk_likelihood_window"
        const val KEY_MIN_GROUP_SIZE = "min_group_size"
        const val KEY_HRV_WEIGHT = "hrv_weight"
        const val KEY_RHR_WEIGHT = "rhr_weight"
        const val KEY_SLEEP_WEIGHT = "sleep_weight"
        const val KEY_SLEEP_TARGET_HOURS = "sleep_target_hours"
        const val KEY_DEFAULT_LATE_MEAL_TIME_MINUTES = "default_late_meal_time_minutes"
        const val KEY_DEFAULT_CAFFEINE_TIME_MINUTES = "default_caffeine_time_minutes"
        const val KEY_BEHAVIOR_LIBRARY = "behavior_library_v2"
        const val KEY_TRACKED_BEHAVIOR_IDS = "tracked_behavior_ids_v2"
    }
}
