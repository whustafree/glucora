package com.glucora.nativeapp.util

import com.glucora.nativeapp.data.GlucoseEntryEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sqrt

/**
 * Native counterpart of the web `utils/healthScore.ts`.
 *
 * All dates are handled with `Calendar`/`SimpleDateFormat` (no `java.time`, so
 * the minimum SDK stays at 24). Values are always mg/dL, matching the stored
 * entities; unit conversion is only applied by the UI when rendering.
 */

enum class HealthTrend { IMPROVING, STABLE, WORSENING }

enum class HealthConsistency { EXCELLENT, GOOD, REGULAR, VARIABLE }

data class WeekTrendPoint(
    val label: String,
    val average: Int,
    val entries: Int,
)

data class HealthAssessment(
    /** 0-100, mirrors the web score. */
    val score: Int,
    /** String key resolved with `t()` by the UI. */
    val labelKey: String,
    val emoji: String,
    val trend: HealthTrend,
    val consistency: HealthConsistency,
    val readingsInRange: Int,
    val totalReadings: Int,
    val inRangePercentage: Int,
    val averageGlucose: Int,
    val readingsPerDay: Double,
    /** Oldest to newest, used by the compact week bar chart. */
    val weekTrend: List<WeekTrendPoint>,
)

private const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L

private fun localDayKey(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

/** Calculates the web "Health Score" essentials from the last 14 days of data. */
fun calculateHealthScore(
    entries: List<GlucoseEntryEntity>,
    nowMillis: Long = System.currentTimeMillis(),
): HealthAssessment {
    if (entries.isEmpty()) {
        return HealthAssessment(
            score = 0,
            labelKey = "score_no_data",
            emoji = "📊",
            trend = HealthTrend.STABLE,
            consistency = HealthConsistency.REGULAR,
            readingsInRange = 0,
            totalReadings = 0,
            inRangePercentage = 0,
            averageGlucose = 0,
            readingsPerDay = 0.0,
            weekTrend = weeklyTrend(entries, nowMillis),
        )
    }

    val lastWeek = entries.filter { parseIso(it.date) >= nowMillis - WEEK_MS }
    val previousWeek = entries.filter {
        val at = parseIso(it.date)
        at >= nowMillis - 2 * WEEK_MS && at < nowMillis - WEEK_MS
    }

    // 70-140 mg/dL is the "ideal" band used by the web implementation.
    val inRange = lastWeek.count { it.value >= 70.0 && it.value <= 140.0 }
    val total = lastWeek.size
    val inRangePercentage = if (total > 0) round(inRange * 100.0 / total).toInt() else 0
    val averageGlucose = if (total > 0) round(lastWeek.sumOf { it.value } / total).toInt() else 0

    val consistency = calculateConsistency(lastWeek, averageGlucose.toDouble())
    val trend = calculateTrend(lastWeek, previousWeek, averageGlucose.toDouble())
    val uniqueDays = lastWeek.map { localDayKey(parseIso(it.date)) }.distinct().size
    val readingsPerDay = if (uniqueDays > 0) round(total * 10.0 / uniqueDays) / 10.0 else 0.0

    var score = round(inRangePercentage * 40.0 / 100.0).toInt()

    val deviation = abs(averageGlucose - 90)
    score += when {
        deviation <= 10 -> 30
        deviation <= 20 -> 25
        deviation <= 30 -> 20
        deviation <= 50 -> 12
        deviation <= 70 -> 5
        else -> 0
    }

    score += when (consistency) {
        HealthConsistency.EXCELLENT -> 15
        HealthConsistency.GOOD -> 10
        HealthConsistency.REGULAR -> 5
        HealthConsistency.VARIABLE -> 0
    }

    score += when {
        readingsPerDay >= 3 -> 15
        readingsPerDay >= 2 -> 12
        readingsPerDay >= 1 -> 8
        else -> 3
    }.coerceAtMost(15)

    score = score.coerceIn(0, 100)

    val labelKey = when {
        score >= 90 -> "score_excellent"
        score >= 75 -> "score_very_good"
        score >= 60 -> "score_good"
        score >= 40 -> "score_regular"
        score >= 20 -> "score_needs_attention"
        else -> "score_needs_review"
    }
    val emoji = when {
        score >= 90 -> "🏆"
        score >= 75 -> "🌟"
        score >= 60 -> "👍"
        score >= 40 -> "📊"
        score >= 20 -> "⚠️"
        else -> "🔴"
    }

    return HealthAssessment(
        score = score,
        labelKey = labelKey,
        emoji = emoji,
        trend = trend,
        consistency = consistency,
        readingsInRange = inRange,
        totalReadings = total,
        inRangePercentage = inRangePercentage,
        averageGlucose = averageGlucose,
        readingsPerDay = readingsPerDay,
        weekTrend = weeklyTrend(entries, nowMillis),
    )
}

private fun calculateConsistency(
    entries: List<GlucoseEntryEntity>,
    average: Double,
): HealthConsistency {
    if (entries.size < 2) return HealthConsistency.REGULAR
    val variance = entries.sumOf { (it.value - average) * (it.value - average) } / entries.size
    val deviation = sqrt(variance)
    return when {
        deviation <= 15 -> HealthConsistency.EXCELLENT
        deviation <= 25 -> HealthConsistency.GOOD
        deviation <= 40 -> HealthConsistency.REGULAR
        else -> HealthConsistency.VARIABLE
    }
}

private fun calculateTrend(
    currentWeek: List<GlucoseEntryEntity>,
    previousWeek: List<GlucoseEntryEntity>,
    currentAverage: Double,
): HealthTrend {
    if (previousWeek.isEmpty()) return HealthTrend.STABLE
    val previousAverage = previousWeek.sumOf { it.value } / previousWeek.size
    val diff = currentAverage - previousAverage
    return when {
        diff <= -5 -> HealthTrend.IMPROVING
        diff >= 5 -> HealthTrend.WORSENING
        else -> HealthTrend.STABLE
    }
}

/** Seven day averages, oldest first, for the compact mini chart. */
fun weeklyTrend(
    entries: List<GlucoseEntryEntity>,
    nowMillis: Long = System.currentTimeMillis(),
): List<WeekTrendPoint> {
    val labelFormat = SimpleDateFormat("EEE", Locale.getDefault())
    val base = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val dayKeys = entries.map { localDayKey(parseIso(it.date)) to it.value }

    return (6 downTo 0).map { back ->
        val day = Calendar.getInstance().apply {
            timeInMillis = base.timeInMillis
            add(Calendar.DAY_OF_MONTH, -back)
        }
        val key = localDayKey(day.timeInMillis)
        val values = dayKeys.filter { it.first == key }.map { it.second }
        WeekTrendPoint(
            label = labelFormat.format(Date(day.timeInMillis)),
            average = if (values.isEmpty()) 0 else round(values.average()).toInt(),
            entries = values.size,
        )
    }
}
