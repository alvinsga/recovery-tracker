package com.example.recoverytracker.ui.home

data class RawDataDayRow(
    val date: String,
    val restingHeartRateCount: Int,
    val hrvCount: Int,
    val sleepSessionCount: Int
)

data class RawRecordLine(
    val timeLabel: String,
    val valueLabel: String
)

data class RawSourceLine(
    val sourcePackage: String,
    val count: Int
)

data class RawSourceSection(
    val title: String,
    val sources: List<RawSourceLine>
)

data class RawDataUiModel(
    val rangeLabel: String,
    val totalRestingHeartRateSamples: Int,
    val totalHrvSamples: Int,
    val totalSleepSessions: Int,
    val dailyRows: List<RawDataDayRow>,
    val hrvRecords: List<RawRecordLine>,
    val restingHeartRateRecords: List<RawRecordLine>,
    val sleepSessions: List<RawRecordLine>,
    val sourceSections: List<RawSourceSection>
)
