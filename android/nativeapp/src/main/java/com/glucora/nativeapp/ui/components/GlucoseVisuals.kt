package com.glucora.nativeapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glucora.nativeapp.data.GlucoseEntryEntity
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import com.glucora.nativeapp.util.GlucoseStatus
import com.glucora.nativeapp.util.formatGlucose
import com.glucora.nativeapp.util.formatTime
import com.glucora.nativeapp.util.parseIso
import com.glucora.nativeapp.util.statusKey
import com.glucora.nativeapp.util.unitLabel
import kotlin.math.abs

/** Direction of the latest reading compared with the previous one. */
enum class GlucoseTrend { UP, DOWN, FLAT }

private data class HeroTone(val ring: Color, val text: Color)

@Composable
private fun toneFor(status: GlucoseStatus?): HeroTone {
    val error = MaterialTheme.colorScheme.error
    return when (status) {
        GlucoseStatus.CRITICAL_LOW -> HeroTone(Color(0xFF1D4ED8), Color(0xFF93C5FD))
        GlucoseStatus.LOW -> HeroTone(Color(0xFF60A5FA), Color(0xFF93C5FD))
        GlucoseStatus.IN_RANGE -> HeroTone(Color(0xFF22C55E), Color(0xFF34D399))
        GlucoseStatus.HIGH -> HeroTone(Color(0xFFF97316), Color(0xFFFB923C))
        GlucoseStatus.VERY_HIGH, null -> HeroTone(error, error)
        GlucoseStatus.UNKNOWN -> HeroTone(
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * "Hoy" hero: a large, glanceable reading inside a status-coloured ring, with
 * the trend delta and the configured goal always visible.
 */
@Composable
fun GlucoseHero(
    value: Double,
    unit: String,
    targets: GlucoseTargetsEntity,
    status: GlucoseStatus?,
    trend: GlucoseTrend,
    trendDelta: Double,
    syncOk: Boolean,
    t: (String) -> String,
    onLog: () -> Unit,
    onAdjust: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = toneFor(status)
    val label = if (status == null) t("status_unknown") else t(statusKey(status))
    val span = (targets.fastingMax - targets.fastingMin).coerceAtLeast(1)
    val ratio = if (status == GlucoseStatus.IN_RANGE) {
        ((value - targets.fastingMin) / span).toFloat().coerceIn(0.08f, 1f)
    } else {
        1f
    }

    val trendArrow = when (trend) {
        GlucoseTrend.UP -> "↑"
        GlucoseTrend.DOWN -> "↓"
        GlucoseTrend.FLAT -> "→"
    }
    val trendColor = when (trend) {
        GlucoseTrend.DOWN -> Color(0xFF059669)
        GlucoseTrend.UP -> Color(0xFFF97316)
        GlucoseTrend.FLAT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val trendText = if (abs(trendDelta) < 0.05) {
        t("trend_steady")
    } else {
        "${if (trendDelta > 0) "+" else "−"}${formatGlucose(abs(trendDelta), unit)}"
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 9.dp.toPx()
                        val inset = stroke / 2
                        val boxSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = tone.ring.copy(alpha = 0.16f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = boxSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = tone.ring,
                            startAngle = -90f,
                            sweepAngle = 360f * ratio,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = boxSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🩸", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = formatGlucose(value, unit),
                            style = MaterialTheme.typography.headlineMedium,
                            color = tone.text,
                        )
                        Text(
                            text = unitLabel(unit),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.size(16.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        text = t("today"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${formatGlucose(value, unit)} ${unitLabel(unit)}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(text = label, style = MaterialTheme.typography.titleSmall, color = tone.text)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "$trendArrow $trendText",
                            style = MaterialTheme.typography.labelMedium,
                            color = trendColor,
                        )
                    }
                    Text(
                        text = "${t("target_range")}: " +
                            "${formatGlucose(targets.fastingMin.toDouble(), unit)}–" +
                            "${formatGlucose(targets.fastingMax.toDouble(), unit)} · " +
                            "< ${formatGlucose(targets.afterMealMax.toDouble(), unit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (syncOk) t("sync_ok") else t("sync_pending"),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (syncOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onAdjust) { Text(t("adjust_targets")) }
                TextButton(onClick = onLog) { Text(t("view_glucose")) }
            }
        }
    }
}

private data class ChartPoint(val entry: GlucoseEntryEntity, val time: Long)

/**
 * Last-7-days glucose bars drawn over a Canvas target band. Tapping a bar
 * reports its reading so the dashboard can highlight nearby timeline events.
 */
@Composable
fun GlucoseChart7Day(
    entries: List<GlucoseEntryEntity>,
    targets: GlucoseTargetsEntity,
    unit: String,
    t: (String) -> String,
    selectedDate: String?,
    onSelect: (GlucoseEntryEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val points = entries
        .filter { parseIso(it.date) >= System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L }
        .map { ChartPoint(it, parseIso(it.date)) }
        .sortedBy { it.time }
        .takeLast(21)
        .distinctBy { it.entry.id }

    SectionCard(title = t("chart_trend7d"), modifier = modifier) {
        if (points.isEmpty()) {
            EmptyState(t("no_data"))
            return@SectionCard
        }

        val values = points.map { it.entry.value }
        val low = targets.fastingMin.toDouble()
        val high = targets.fastingMax.toDouble()
        val minValue = minOf(low, values.minOrNull() ?: low) * 0.85
        val maxValue = maxOf(high, values.maxOrNull() ?: high) * 1.15
        val span = (maxValue - minValue).coerceAtLeast(1.0)
        val inRange = values.count { it >= low && it <= high }
        val inRangePercent = roundPercent(inRange, values.size)
        val average = values.average()
        val chartHeight = 140.dp
        val primary = MaterialTheme.colorScheme.primary
        val labelStep = (points.size / 6).coerceAtLeast(1)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "${t("in_range")}: $inRangePercent%",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF059669),
            )
            Text(
                text = "${t("average")}: ${formatGlucose(average, unit)}",
                style = MaterialTheme.typography.labelMedium,
                color = primary,
            )
        }

        Box(Modifier.fillMaxWidth().height(chartHeight)) {
            Canvas(Modifier.fillMaxSize()) {
                fun yFor(value: Double): Float =
                    (1f - ((value - minValue) / span).toFloat()).coerceIn(0f, 1f) * size.height

                val bandTop = yFor(high)
                val bandBottom = yFor(low)
                drawRect(
                    color = Color(0xFF22C55E).copy(alpha = 0.12f),
                    topLeft = Offset(0f, bandTop),
                    size = Size(size.width, (bandBottom - bandTop).coerceAtLeast(0f)),
                )
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                drawLine(
                    color = Color(0xFF60A5FA),
                    start = Offset(0f, bandBottom),
                    end = Offset(size.width, bandBottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash,
                )
                drawLine(
                    color = Color(0xFFEAB308),
                    start = Offset(0f, bandTop),
                    end = Offset(size.width, bandTop),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash,
                )
                for (index in 0 until points.size - 1) {
                    val x1 = size.width * (index + 0.5f) / points.size
                    val x2 = size.width * (index + 1.5f) / points.size
                    drawLine(
                        color = primary.copy(alpha = 0.45f),
                        start = Offset(x1, yFor(points[index].entry.value)),
                        end = Offset(x2, yFor(points[index + 1].entry.value)),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }

            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                points.forEach { point ->
                    val selected = selectedDate == point.entry.date
                    val fraction = ((point.entry.value - minValue) / span)
                        .toFloat().coerceIn(0.04f, 1f)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height((fraction * 140).dp.coerceAtLeast(3.dp))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (selected) primary else primary.copy(alpha = 0.55f))
                                .clickable { onSelect(point.entry) },
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth()) {
            points.forEachIndexed { index, point ->
                val show = index % labelStep == 0 || index == points.lastIndex
                Text(
                    text = if (show) formatTime(point.time) else "",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = t("tap_bar_hint"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun roundPercent(part: Int, total: Int): Int =
    if (total == 0) 0 else Math.round(part * 100.0 / total).toInt()
