package com.glucora.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.auth.AuthState
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import com.glucora.nativeapp.ui.components.ConsistencyHeatmap
import com.glucora.nativeapp.ui.components.DayTimeline
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.GlucoseChart7Day
import com.glucora.nativeapp.ui.components.GlucoseHero
import com.glucora.nativeapp.ui.components.GlucoseTrend
import com.glucora.nativeapp.ui.components.HealthScoreCard
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import com.glucora.nativeapp.util.calculateHealthScore
import com.glucora.nativeapp.util.classifyGlucose
import com.glucora.nativeapp.util.formatTime
import com.glucora.nativeapp.util.parseIso
import com.glucora.nativeapp.util.startOfDay
import com.glucora.nativeapp.util.upcomingDoses

/**
 * Dashboard with visual parity with the web app: "Hoy" hero, 7-day chart,
 * unified day timeline, 12-week heatmap and health score. The chart and the
 * timeline share [selectedReadingDate] for food → glucose correlation.
 */
@Composable
fun DashboardScreen(onOpen: (String) -> Unit) {
    val t = rememberStrings()
    val repo = AppContainer.repository
    val entries by repo.glucoseEntries.collectAsState(initial = emptyList())
    val meds by repo.medications.collectAsState(initial = emptyList())
    val foods by repo.foodLog.collectAsState(initial = emptyList())
    val adherence by repo.adherence.collectAsState(initial = emptyList())
    val reminders by repo.reminders.collectAsState(initial = emptyList())
    val syncState by repo.syncState.collectAsState(initial = emptyList())
    val targets by repo.targets.collectAsState(initial = null)
    val unit by AppContainer.settings.unit.collectAsState(initial = "mgdl")
    val authState by AppContainer.auth.state.collectAsState(initial = AuthState())

    // Shared state: the tapped chart reading and the day shown by the timeline.
    var selectedReadingDate by remember { mutableStateOf<String?>(null) }
    var selectedDay by remember { mutableStateOf(startOfDay(System.currentTimeMillis())) }

    val goal = targets ?: GlucoseTargetsEntity()
    val sorted = entries.sortedByDescending { parseIso(it.date) }
    val latest = sorted.firstOrNull()
    val previous = sorted.getOrNull(1)
    val status = latest?.let { classifyGlucose(it.value, goal, afterMeal = false) }
    val delta = if (latest != null && previous != null) latest.value - previous.value else 0.0
    val trend = when {
        delta > 0 -> GlucoseTrend.UP
        delta < 0 -> GlucoseTrend.DOWN
        else -> GlucoseTrend.FLAT
    }
    val assessment = remember(entries) { calculateHealthScore(entries) }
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Signed-out users keep working locally, but are reminded that the same
        // Firebase data is available in the cloud. Local-only demo users opted out.
        if (!authState.signedIn && !authState.isDemo) {
            SectionCard(t("local_only_banner")) {
                PrimaryButton(t("connect_cloud")) { onOpen("settings") }
            }
        }

        if (latest == null) {
            SectionCard(t("last_glucose")) {
                EmptyState(t("no_data"))
                Spacer(Modifier.height(12.dp))
                PrimaryButton(t("view_glucose")) { onOpen("glucose") }
            }
        } else {
            GlucoseHero(
                value = latest.value,
                unit = unit,
                targets = goal,
                status = status,
                trend = trend,
                trendDelta = delta,
                syncOk = syncState.isNotEmpty(),
                t = t,
                onLog = { onOpen("glucose") },
                onAdjust = { onOpen("settings") },
            )
        }

        if (entries.isNotEmpty()) {
            HealthScoreCard(assessment = assessment, unit = unit, t = t)
        }

        GlucoseChart7Day(
            entries = sorted,
            targets = goal,
            unit = unit,
            t = t,
            selectedDate = selectedReadingDate,
            onSelect = { entry ->
                val next = if (selectedReadingDate == entry.date) null else entry.date
                selectedReadingDate = next
                if (next != null) selectedDay = startOfDay(parseIso(entry.date))
            },
        )

        DayTimeline(
            entries = entries,
            foods = foods,
            medications = meds,
            reminders = reminders,
            adherence = adherence,
            selectedDay = selectedDay,
            onDayChange = { selectedDay = it },
            highlightedReadingDate = selectedReadingDate,
            unit = unit,
            t = t,
        )

        ConsistencyHeatmap(entries = entries, adherence = adherence, t = t)

        SectionCard(t("next_dose")) {
            if (nextDose == null) {
                EmptyState(t("no_doses"))
            } else {
                Text(
                    "${nextDose.medName} · ${nextDose.dosage}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${t("dose_time")}: ${formatTime(nextDose.doseAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(t("view_meds")) { onOpen("medications") }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
