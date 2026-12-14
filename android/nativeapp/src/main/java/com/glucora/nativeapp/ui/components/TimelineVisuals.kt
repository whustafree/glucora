package com.glucora.nativeapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glucora.nativeapp.data.DoseAdherenceEntity
import com.glucora.nativeapp.data.FoodLogEntryEntity
import com.glucora.nativeapp.data.GlucoseEntryEntity
import com.glucora.nativeapp.data.MedicationEntity
import com.glucora.nativeapp.data.ReminderEntity
import com.glucora.nativeapp.util.doseKey
import com.glucora.nativeapp.util.formatGlucose
import com.glucora.nativeapp.util.formatTime
import com.glucora.nativeapp.util.parseIso
import com.glucora.nativeapp.util.startOfDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private const val DAY_MS = 24L * 60L * 60L * 1000L
private const val NEARBY_MS = 90L * 60L * 1000L

private enum class EventKind { GLUCOSE, FOOD, MED, ACTIVITY }

private data class TimelineEvent(
    val id: String,
    val time: Long,
    val kind: EventKind,
    val icon: String,
    val title: String,
    val detail: String,
)

private fun dayKey(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

private fun shiftDay(day: Long, delta: Int): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = day }
    cal.add(Calendar.DAY_OF_MONTH, delta)
    return cal.timeInMillis
}

private fun clockMillis(dayStart: Long, clock: String): Long? {
    val parts = clock.trim().split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    val cal = Calendar.getInstance().apply {
        timeInMillis = dayStart
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/** All scheduled doses of one medication that fall within the selected day. */
private fun scheduledDoses(med: MedicationEntity, dayStart: Long): List<Long> {
    if (!med.enabled) return emptyList()
    val end = dayStart + DAY_MS
    if (med.scheduleMode == "fixed" && !med.times.isNullOrEmpty()) {
        return med.times
            .mapNotNull { clockMillis(dayStart, it) }
            .filter { it >= dayStart && it < end }
            .distinct()
            .sorted()
    }
    val anchor = clockMillis(dayStart, med.startTime) ?: return emptyList()
    val step = (med.frequencyHours * 3_600_000L).toLong()
    if (step <= 0) return emptyList()

    var cursor = anchor
    var guard = 0
    while (cursor >= end && guard < 30) {
        cursor -= step
        guard++
    }
    val result = mutableListOf<Long>()
    while (cursor < end && result.size < 24) {
        if (cursor >= dayStart) result.add(cursor)
        cursor += step
    }
    return result
}

private fun mealLabel(meal: String?, t: (String) -> String): String {
    if (meal.isNullOrBlank()) return ""
    val key = when (meal.lowercase(Locale.US)) {
        "ayunas", "fasting" -> "fasting"
        "breakfast", "desayuno" -> "breakfast"
        "lunch", "almuerzo", "comida" -> "lunch"
        "dinner", "cena" -> "dinner"
        "snack", "merienda" -> "snack"
        else -> return meal
    }
    return t(key)
}

/**
 * Unified day timeline: glucose, food, medication doses and activity for one
 * day. Events close to the selected chart reading are highlighted so the
 * food → glucose relationship is visible.
 */
@Composable
fun DayTimeline(
    entries: List<GlucoseEntryEntity>,
    foods: List<FoodLogEntryEntity>,
    medications: List<MedicationEntity>,
    reminders: List<ReminderEntity>,
    adherence: List<DoseAdherenceEntity>,
    selectedDay: Long,
    onDayChange: (Long) -> Unit,
    highlightedReadingDate: String?,
    unit: String,
    t: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val events = buildEvents(
        entries = entries,
        foods = foods,
        medications = medications,
        reminders = reminders,
        adherence = adherence,
        selectedDay = selectedDay,
        unit = unit,
        t = t,
    )
    val readingMillis = highlightedReadingDate?.let { parseIso(it) }
    val nearbyCount = if (readingMillis == null) {
        0
    } else {
        events.count { abs(it.time - readingMillis) <= NEARBY_MS }
    }
    val dayLabel = SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(selectedDay))

    SectionCard(title = t("timeline_title"), modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(dayLabel, style = MaterialTheme.typography.titleSmall)
                if (readingMillis != null) {
                    Text(
                        text = "$nearbyCount ${t("events_near_reading")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            TextButton(onClick = { onDayChange(shiftDay(selectedDay, -1)) }) { Text("‹") }
            TextButton(onClick = { onDayChange(startOfDay(System.currentTimeMillis())) }) {
                Text(t("today"))
            }
            TextButton(onClick = { onDayChange(shiftDay(selectedDay, 1)) }) { Text("›") }
        }

        Spacer(Modifier.height(4.dp))

        if (events.isEmpty()) {
            EmptyState(t("timeline_empty"))
        } else {
            events.forEach { event ->
                val highlighted = readingMillis != null &&
                    abs(event.time - readingMillis) <= NEARBY_MS
                val (accent, kindLabel) = when (event.kind) {
                    EventKind.GLUCOSE -> MaterialTheme.colorScheme.primary to t("kind_glucose")
                    EventKind.FOOD -> Color(0xFFF59E0B) to t("kind_food")
                    EventKind.MED -> MaterialTheme.colorScheme.secondary to t("kind_med")
                    EventKind.ACTIVITY -> Color(0xFFA855F7) to t("kind_activity")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .background(
                            if (highlighted) accent.copy(alpha = 0.14f) else Color.Transparent,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatTime(event.time),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(44.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(event.icon, fontSize = 16.sp)
                    }
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = kindLabel + if (highlighted) " · ${t("timeline_nearby")}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                        Text(event.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        if (event.detail.isNotBlank()) {
                            Text(
                                event.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun buildEvents(
    entries: List<GlucoseEntryEntity>,
    foods: List<FoodLogEntryEntity>,
    medications: List<MedicationEntity>,
    reminders: List<ReminderEntity>,
    adherence: List<DoseAdherenceEntity>,
    selectedDay: Long,
    unit: String,
    t: (String) -> String,
): List<TimelineEvent> {
    return remember(entries, foods, medications, reminders, adherence, selectedDay, unit, t) {
        val key = dayKey(selectedDay)
        val result = mutableListOf<TimelineEvent>()

        entries.filter { dayKey(parseIso(it.date)) == key }.forEach { entry ->
            val detail = listOfNotNull(
                mealLabel(entry.meal, t).takeIf { it.isNotBlank() },
                entry.insulin?.let { "${it.toInt()} U" },
                entry.notes?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            result.add(
                TimelineEvent(
                    id = "glucose-${entry.id}",
                    time = parseIso(entry.date),
                    kind = EventKind.GLUCOSE,
                    icon = "🩸",
                    title = formatGlucose(entry.value, unit),
                    detail = detail,
                )
            )
        }

        foods.filter { dayKey(parseIso(it.date)) == key }.forEach { food ->
            val detail = listOfNotNull(
                mealLabel(food.mealType, t).takeIf { it.isNotBlank() },
                food.carbs?.let { "${it.toInt()} g" },
                food.notes?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            result.add(
                TimelineEvent(
                    id = "food-${food.id}",
                    time = parseIso(food.date),
                    kind = EventKind.FOOD,
                    icon = "🍽️",
                    title = food.foods,
                    detail = detail,
                )
            )
        }

        val statusByKey = adherence.associateBy { it.doseKey }
        medications.forEach { med ->
            scheduledDoses(med, selectedDay).forEach { doseAt ->
                val statusText = when (statusByKey[doseKey(med.id, doseAt)]?.status) {
                    "taken" -> t("taken")
                    "skipped" -> t("skipped")
                    else -> t("pending")
                }
                result.add(
                    TimelineEvent(
                        id = "med-${med.id}-$doseAt",
                        time = doseAt,
                        kind = EventKind.MED,
                        icon = "💊",
                        title = "${med.name} · ${med.dosage}",
                        detail = statusText,
                    )
                )
            }
        }

        val jsDay = Calendar.getInstance().apply { timeInMillis = selectedDay }
            .get(Calendar.DAY_OF_WEEK) - 1
        reminders.filter { it.enabled && it.type in setOf("exercise", "water") }
            .filter { reminder ->
                val days = reminder.days
                days == null || days.isEmpty() || jsDay in days
            }
            .forEach { reminder ->
                val time = clockMillis(selectedDay, reminder.time) ?: return@forEach
                result.add(
                    TimelineEvent(
                        id = "activity-${reminder.id}-$selectedDay",
                        time = time,
                        kind = EventKind.ACTIVITY,
                        icon = if (reminder.type == "exercise") "🏃" else "💧",
                        title = reminder.title,
                        detail = reminder.description.orEmpty(),
                    )
                )
            }

        result.sortWith(compareBy<TimelineEvent> { it.time }.thenBy { it.id })
        result
    }
}

private data class HeatCell(
    val readings: Int,
    val taken: Int,
    val skipped: Int,
    val level: Int,
)

private fun levelFor(readings: Int, taken: Int, skipped: Int): Int {
    if (readings + taken + skipped == 0) return 0
    if (readings == 0 && taken == 0) return 1
    return minOf(4, 2 + (readings + taken) / 2)
}

/** GitHub-style 12-week consistency grid for readings and dose adherence. */
@Composable
fun ConsistencyHeatmap(
    entries: List<GlucoseEntryEntity>,
    adherence: List<DoseAdherenceEntity>,
    t: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val data = remember(entries, adherence) {
        val mondayOffset = (Calendar.getInstance().apply {
            timeInMillis = startOfDay(System.currentTimeMillis())
        }.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val monday = startOfDay(System.currentTimeMillis()) - mondayOffset * DAY_MS
        val start = monday - 11 * 7 * DAY_MS

        val readingsByDay = mutableMapOf<String, Int>()
        entries.forEach { entry ->
            val key = dayKey(parseIso(entry.date))
            readingsByDay[key] = (readingsByDay[key] ?: 0) + 1
        }
        val takenByDay = mutableMapOf<String, Int>()
        val skippedByDay = mutableMapOf<String, Int>()
        adherence.forEach { record ->
            val key = dayKey(parseIso(record.at))
            if (record.status == "taken") {
                takenByDay[key] = (takenByDay[key] ?: 0) + 1
            } else {
                skippedByDay[key] = (skippedByDay[key] ?: 0) + 1
            }
        }

        val monthFormat = SimpleDateFormat("MMM", Locale.getDefault())
        val cells = mutableListOf<HeatCell>()
        val monthLabels = mutableListOf<String>()
        var previousMonth = -1
        repeat(12 * 7) { index ->
            val millis = start + index * DAY_MS
            val key = dayKey(millis)
            val readings = readingsByDay[key] ?: 0
            val taken = takenByDay[key] ?: 0
            val skipped = skippedByDay[key] ?: 0
            cells.add(HeatCell(readings, taken, skipped, levelFor(readings, taken, skipped)))
            if (index % 7 == 0) {
                val month = Calendar.getInstance().apply { timeInMillis = millis }
                    .get(Calendar.MONTH)
                monthLabels.add(
                    if (month != previousMonth) {
                        previousMonth = month
                        monthFormat.format(Date(millis)).take(3)
                    } else {
                        ""
                    }
                )
            }
        }
        val totalTaken = cells.sumOf { it.taken }
        val totalSkipped = cells.sumOf { it.skipped }
        val adherencePercent = if (totalTaken + totalSkipped > 0) {
            round(totalTaken * 100.0 / (totalTaken + totalSkipped)).toInt()
        } else {
            0
        }
        HeatmapData(
            cells = cells,
            monthLabels = monthLabels,
            activeDays = cells.count { it.level > 0 },
            totalReadings = cells.sumOf { it.readings },
            adherencePercent = adherencePercent,
        )
    }

    val colors = listOf(
        MaterialTheme.colorScheme.surfaceVariant,
        MaterialTheme.colorScheme.primaryContainer,
        Color(0xFF60A5FA),
        Color(0xFF34D399),
        Color(0xFF059669),
    )

    SectionCard(title = t("consistency_title"), modifier = modifier) {
        Text(
            text = t("last_12_weeks"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatChip(t("active_days"), data.activeDays.toString())
            StatChip(t("readings"), data.totalReadings.toString())
            StatChip(t("adherence"), "${data.adherencePercent}%")
        }
        Spacer(Modifier.height(10.dp))

        Row(Modifier.width(142.dp)) {
            data.monthLabels.forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    fontSize = 8.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Canvas(Modifier.width(142.dp).height(82.dp)) {
            val cell = 10.dp.toPx()
            val gap = 2.dp.toPx()
            val radius = 2.dp.toPx()
            data.cells.forEachIndexed { index, item ->
                val column = index / 7
                val row = index % 7
                drawRoundRect(
                    color = colors[item.level],
                    topLeft = Offset(column * (cell + gap), row * (cell + gap)),
                    size = Size(cell, cell),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            Text(t("less"), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.size(6.dp))
            colors.forEach { color ->
                Box(
                    Modifier
                        .size(10.dp)
                        .background(color, RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.size(2.dp))
            }
            Spacer(Modifier.size(4.dp))
            Text(t("more"), style = MaterialTheme.typography.labelSmall)
        }
    }
}

private data class HeatmapData(
    val cells: List<HeatCell>,
    val monthLabels: List<String>,
    val activeDays: Int,
    val totalReadings: Int,
    val adherencePercent: Int,
)
