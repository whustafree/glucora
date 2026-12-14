package com.glucora.nativeapp.util

import com.glucora.nativeapp.data.GlucoseEntryEntity
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import com.glucora.nativeapp.data.MedicationEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private val isoFormat: SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

fun nowIso(): String = isoFormat.format(Date())

fun isoOf(millis: Long): String = isoFormat.format(Date(millis))

/** Tolerant ISO parser for web exports (with/without milliseconds and offset). */
fun parseIso(value: String?): Long {
    if (value.isNullOrBlank()) return System.currentTimeMillis()
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
    )
    for (pattern in patterns) {
        try {
            val format = SimpleDateFormat(pattern, Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            val parsed = format.parse(value)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {
            // Try the next pattern.
        }
    }
    return System.currentTimeMillis()
}

fun formatDateTime(iso: String?): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(parseIso(iso)))

fun formatTime(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

fun formatWeekday(millis: Long): String =
    SimpleDateFormat("EEE", Locale.getDefault()).format(Date(millis))

fun startOfDay(millis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

data class UpcomingDose(
    val key: String,
    val medId: String,
    val medName: String,
    val dosage: String,
    val doseAt: Long,
)

private fun parseClock(value: String): Pair<Int, Int>? {
    val match = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$").matchEntire(value.trim()) ?: return null
    return match.groupValues[1].toInt() to match.groupValues[2].toInt()
}

/** Mirrors the web `getUpcomingDoses()` behaviour (fixed times or interval). */
fun upcomingDoses(
    med: MedicationEntity,
    count: Int = 5,
    from: Long = System.currentTimeMillis(),
): List<UpcomingDose> {
    if (!med.enabled) return emptyList()
    val result = mutableListOf<Long>()

    if (med.scheduleMode == "fixed" && !med.times.isNullOrEmpty()) {
        val parsed = med.times.mapNotNull { parseClock(it) }
        if (parsed.isEmpty()) return emptyList()
        val daysNeeded = kotlin.math.ceil(count.toDouble() / parsed.size).toInt() + 1
        val cal = Calendar.getInstance()
        for (offset in 0..daysNeeded) {
            for (time in parsed) {
                cal.timeInMillis = from
                cal.add(Calendar.DAY_OF_MONTH, offset)
                cal.set(Calendar.HOUR_OF_DAY, time.first)
                cal.set(Calendar.MINUTE, time.second)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (cal.timeInMillis > from) result.add(cal.timeInMillis)
            }
            if (result.size >= count) break
        }
    } else {
        val first = parseClock(med.startTime) ?: return emptyList()
        val stepMs = (med.frequencyHours * 3_600_000L).toLong()
        if (stepMs <= 0) return emptyList()
        val cal = Calendar.getInstance()
        cal.timeInMillis = from
        cal.set(Calendar.HOUR_OF_DAY, first.first)
        cal.set(Calendar.MINUTE, first.second)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        var value = cal.timeInMillis
        var guard = 0
        while (value <= from && guard < 10_000) {
            value += stepMs
            guard++
        }
        repeat(count) {
            result.add(value)
            value += stepMs
        }
    }

    return result.sorted().take(count).map { doseAt ->
        UpcomingDose(
            key = doseKey(med.id, doseAt),
            medId = med.id,
            medName = med.name,
            dosage = med.dosage,
            doseAt = doseAt,
        )
    }
}

fun doseKey(medId: String, doseAt: Long): String = "$medId@${isoOf(doseAt)}"

enum class GlucoseStatus { CRITICAL_LOW, LOW, IN_RANGE, HIGH, VERY_HIGH, UNKNOWN }

fun classifyGlucose(value: Double, targets: GlucoseTargetsEntity, afterMeal: Boolean): GlucoseStatus {
    if (!value.isFinite() || value <= 0) return GlucoseStatus.UNKNOWN
    if (value < 54) return GlucoseStatus.CRITICAL_LOW
    if (value < targets.fastingMin) return GlucoseStatus.LOW
    val max = if (afterMeal) targets.afterMealMax else targets.fastingMax
    if (value <= max) return GlucoseStatus.IN_RANGE
    if (value <= 250) return GlucoseStatus.HIGH
    return GlucoseStatus.VERY_HIGH
}

fun statusKey(status: GlucoseStatus): String = when (status) {
    GlucoseStatus.CRITICAL_LOW -> "status_critical_low"
    GlucoseStatus.LOW -> "status_low"
    GlucoseStatus.IN_RANGE -> "status_in_range"
    GlucoseStatus.HIGH -> "status_high"
    GlucoseStatus.VERY_HIGH -> "status_very_high"
    GlucoseStatus.UNKNOWN -> "status_unknown"
}

fun toMmol(value: Double): Double = value / 18.0182

fun toMgdl(value: Double): Double = value * 18.0182

fun convertToMgdl(value: Double, unit: String): Double =
    if (unit == "mmol") toMgdl(value) else value

fun formatGlucose(valueMgdl: Double, unit: String): String =
    if (unit == "mmol") {
        String.format(Locale.getDefault(), "%.1f", toMmol(valueMgdl))
    } else {
        Math.round(valueMgdl).toString()
    }

fun unitLabel(unit: String): String = if (unit == "mmol") "mmol/L" else "mg/dL"

fun parseNumber(input: String): Double? = input.trim().replace(',', '.').toDoubleOrNull()

fun safeRequestCode(seed: String, index: Int): Int = abs(seed.hashCode() % 100_000) + index

fun dailyAverages(entries: List<GlucoseEntryEntity>, days: Int = 7): List<Pair<String, Double>> {
    val today = startOfDay(System.currentTimeMillis())
    val dayMs = 86_400_000L
    return (days - 1 downTo 0).map { offset ->
        val start = today - offset * dayMs
        val end = start + dayMs
        val indices = entries.indices.filter { parseIso(entries[it].date) in start until end }
        val average = if (indices.isEmpty()) 0.0 else indices.map { entries[it].value }.average()
        formatWeekday(start) to average
    }
}
