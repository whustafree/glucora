package com.glucora.nativeapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glucora.nativeapp.util.HealthAssessment
import com.glucora.nativeapp.util.HealthConsistency
import com.glucora.nativeapp.util.HealthTrend
import com.glucora.nativeapp.util.formatGlucose
import java.util.Locale

/** Compact health-score card mirroring the web `HealthScoreCard`. */
@Composable
fun HealthScoreCard(
    assessment: HealthAssessment,
    unit: String,
    t: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val scoreColor = when {
        assessment.score >= 90 -> Color(0xFF16A34A)
        assessment.score >= 75 -> Color(0xFF059669)
        assessment.score >= 60 -> MaterialTheme.colorScheme.primary
        assessment.score >= 40 -> Color(0xFFEAB308)
        assessment.score >= 20 -> Color(0xFFF97316)
        else -> MaterialTheme.colorScheme.error
    }
    val trendArrow = when (assessment.trend) {
        HealthTrend.IMPROVING -> "↑"
        HealthTrend.WORSENING -> "↓"
        HealthTrend.STABLE -> "→"
    }
    val trendKey = when (assessment.trend) {
        HealthTrend.IMPROVING -> "trend_improving"
        HealthTrend.WORSENING -> "trend_worsening"
        HealthTrend.STABLE -> "trend_stable"
    }
    val consistencyKey = when (assessment.consistency) {
        HealthConsistency.EXCELLENT -> "consistency_excellent"
        HealthConsistency.GOOD -> "consistency_good"
        HealthConsistency.REGULAR -> "consistency_regular"
        HealthConsistency.VARIABLE -> "consistency_variable"
    }
    val trendColor = when (assessment.trend) {
        HealthTrend.IMPROVING -> Color(0xFF059669)
        HealthTrend.WORSENING -> MaterialTheme.colorScheme.error
        HealthTrend.STABLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val maxAverage = assessment.weekTrend.maxOf { it.average }.coerceAtLeast(1)

    SectionCard(title = t("health_score"), modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2
                    val boxSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = boxSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = scoreColor,
                        startAngle = -90f,
                        sweepAngle = 360f * (assessment.score / 100f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = boxSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                Text(assessment.emoji, fontSize = 24.sp)
            }

            Spacer(Modifier.size(12.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${assessment.score}/100 · ${t(assessment.labelKey)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = scoreColor,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$trendArrow ${t(trendKey)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = trendColor,
                    )
                    Text(
                        text = "${t("consistency")}: ${t(consistencyKey)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    assessment.weekTrend.forEachIndexed { index, point ->
                        val isToday = index == assessment.weekTrend.lastIndex
                        val fraction = if (point.entries == 0) {
                            0.04f
                        } else {
                            (point.average.toFloat() / maxAverage).coerceIn(0.15f, 1f)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.7f)
                                    .height((fraction * 26).dp)
                                    .background(
                                        if (isToday) primary else primary.copy(alpha = 0.45f),
                                        RoundedCornerShape(2.dp),
                                    ),
                            )
                            Text(
                                point.label,
                                fontSize = 8.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatChip(
                label = t("in_range"),
                value = "${assessment.inRangePercentage}%",
                valueColor = Color(0xFF059669),
            )
            StatChip(
                label = t("average"),
                value = formatGlucose(assessment.averageGlucose.toDouble(), unit),
            )
            StatChip(
                label = t("readings_per_day"),
                value = String.format(Locale.getDefault(), "%.1f", assessment.readingsPerDay),
            )
        }

        Spacer(Modifier.height(8.dp))
        val tipKey = when {
            assessment.score >= 75 -> "tip_high_score"
            assessment.score >= 40 -> "tip_mid_score"
            else -> "tip_low_score"
        }
        Text(
            text = "💡 ${t(tipKey)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
