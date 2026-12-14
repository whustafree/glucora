package com.glucora.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import com.glucora.nativeapp.util.classifyGlucose
import com.glucora.nativeapp.util.dailyAverages
import com.glucora.nativeapp.util.formatGlucose
import com.glucora.nativeapp.util.formatTime
import com.glucora.nativeapp.util.statusKey
import com.glucora.nativeapp.util.unitLabel
import com.glucora.nativeapp.util.upcomingDoses

@Composable
fun DashboardScreen(onOpen: (String) -> Unit) {
    val t = rememberStrings()
    val repo = AppContainer.repository
    val entries by repo.glucoseEntries.collectAsState(initial = emptyList())
    val meds by repo.medications.collectAsState(initial = emptyList())
    val adherence by repo.adherence.collectAsState(initial = emptyList())
    val syncState by repo.syncState.collectAsState(initial = emptyList())
    val targets by repo.targets.collectAsState(initial = null)
    val unit by AppContainer.settings.unit.collectAsState(initial = "mgdl")

    val goal = targets ?: GlucoseTargetsEntity()
    val latest = entries.firstOrNull()
    val status = latest?.let { classifyGlucose(it.value, goal, it.meal != "ayunas") }
    val nextDose = meds
        .flatMap { upcomingDoses(it, 5) }
        .filter { dose -> adherence.none { a -> a.doseKey == dose.key && a.status != "pending" } }
        .sortedBy { it.doseAt }
        .firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(t("last_glucose")) {
            if (latest == null) {
                EmptyState(t("no_data"))
            } else {
                Text(
                    text = "${formatGlucose(latest.value, unit)} ${unitLabel(unit)}",
                    style = MaterialTheme.typography.displayMedium,
                    color = when (status?.name) {
                        "IN_RANGE" -> MaterialTheme.colorScheme.primary
                        "CRITICAL_LOW", "VERY_HIGH" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                status?.let { Text(t(statusKey(it)), style = MaterialTheme.typography.titleMedium) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${t("target_range")}: ${formatGlucose(goal.fastingMin.toDouble(), unit)}–" +
                        "${formatGlucose(goal.fastingMax.toDouble(), unit)} · " +
                        "< ${formatGlucose(goal.afterMealMax.toDouble(), unit)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (syncState.isEmpty()) t("sync_pending") else t("sync_ok"),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (syncState.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("view_glucose")) { onOpen("glucose") }
        }

        SectionCard(t("week_chart")) {
            val days = dailyAverages(entries)
            val maxAverage = days.maxOf { it.second }.coerceAtLeast(1.0)
            Row(
                modifier = Modifier.fillMaxWidth().height(140.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                days.forEach { (label, value) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height((value / maxAverage * 100).dp.coerceAtLeast(2.dp))
                                .background(
                                    if (value == 0.0) MaterialTheme.colorScheme.surfaceVariant
                                    else MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(4.dp),
                                )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        SectionCard(t("next_dose")) {
            if (nextDose == null) {
                EmptyState(t("no_doses"))
            } else {
                Text("${nextDose.medName} · ${nextDose.dosage}", style = MaterialTheme.typography.titleMedium)
                Text("${t("dose_time")}: ${formatTime(nextDose.doseAt)}", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("view_meds")) { onOpen("medications") }
        }
    }
}
