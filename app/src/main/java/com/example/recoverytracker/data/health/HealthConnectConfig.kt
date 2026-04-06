package com.example.recoverytracker.data.health

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord

object HealthConnectConfig {
    val readRestingHeartRatePermission: String =
        HealthPermission.getReadPermission(RestingHeartRateRecord::class)
    val readHrvRmssdPermission: String =
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class)
    val readSleepPermission: String =
        HealthPermission.getReadPermission(SleepSessionRecord::class)

    val requiredReadPermissions: Set<String> = setOf(
        readRestingHeartRatePermission,
        readHrvRmssdPermission,
        readSleepPermission
    )
}

enum class HealthConnectAvailability {
    AVAILABLE,
    PROVIDER_UPDATE_REQUIRED,
    UNAVAILABLE
}
