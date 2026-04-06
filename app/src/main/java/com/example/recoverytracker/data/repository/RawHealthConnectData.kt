package com.example.recoverytracker.data.repository

import java.time.Instant
import java.time.LocalDate

data class RawMetricSample(
    val time: Instant,
    val value: Double
)

data class RawSleepSessionSample(
    val startTime: Instant,
    val endTime: Instant
)

data class RawDataOriginCount(
    val sourcePackage: String,
    val count: Int
)

data class RawHealthConnectData(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val restingHeartRateSamples: List<RawMetricSample>,
    val hrvSamples: List<RawMetricSample>,
    val sleepSessions: List<RawSleepSessionSample>,
    val restingHeartRateOrigins: List<RawDataOriginCount>,
    val hrvOrigins: List<RawDataOriginCount>,
    val sleepOrigins: List<RawDataOriginCount>
)
