package com.example.recoverytracker.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.recoverytracker.data.local.DailyRecoverySummaryEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    summaries: List<DailyRecoverySummaryEntity>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Recovery Tracker") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Button(
                onClick = onRefresh,
                enabled = !isRefreshing
            ) {
                Text(if (isRefreshing) "Refreshing..." else "Refresh")
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(summaries, key = { it.date }) { summary ->
                    DaySummaryCard(summary = summary)
                }
            }
        }
    }
}

@Composable
private fun DaySummaryCard(summary: DailyRecoverySummaryEntity) {
    val formatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
    val displayDate = remember(summary.date) {
        runCatching { LocalDate.parse(summary.date).format(formatter) }.getOrDefault(summary.date)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = displayDate,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            MetricLine(label = "Resting HR", value = formatBpm(summary.restingHrAvgBpm))
            MetricLine(label = "HRV RMSSD", value = formatHrv(summary.hrvRmssdAvgMs))
            MetricLine(label = "Sleep", value = formatSleep(summary.sleepDurationMinutes))
        }
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Text(
        text = "$label: $value",
        style = MaterialTheme.typography.bodyMedium
    )
}

private fun formatBpm(value: Double?): String {
    return value?.let { "${"%.1f".format(Locale.US, it)} bpm" } ?: "No data"
}

private fun formatHrv(value: Double?): String {
    return value?.let { "${"%.1f".format(Locale.US, it)} ms" } ?: "No data"
}

private fun formatSleep(minutes: Long?): String {
    if (minutes == null) return "No data"
    val hours = minutes / 60
    val mins = minutes % 60
    return "${hours}h ${mins}m"
}
