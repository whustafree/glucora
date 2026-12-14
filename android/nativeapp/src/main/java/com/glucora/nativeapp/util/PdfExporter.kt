package com.glucora.nativeapp.util

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.glucora.nativeapp.data.FoodLogEntryEntity
import com.glucora.nativeapp.data.GlucoseEntryEntity
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds a small Spanish health report entirely on-device using the platform
 * [PdfDocument] and Canvas APIs. No third-party PDF library is required; the
 * returned bytes can be written to any output stream (e.g. SAF CreateDocument).
 */
object PdfExporter {

    /** Plain snapshot of the data to render — collected by the caller. */
    data class ReportData(
        val glucose: List<GlucoseEntryEntity>,
        val food: List<FoodLogEntryEntity>,
        val targets: GlucoseTargetsEntity?,
        val unit: String = "mgdl",
        val profileName: String? = null,
    )

    private const val PAGE_WIDTH = 595 // A4 width in PDF points
    private const val PAGE_HEIGHT = 842 // A4 height in PDF points
    private const val MARGIN = 48f

    fun buildReportPdf(data: ReportData): ByteArray {
        val document = PdfDocument()
        val output = ByteArrayOutputStream()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 22f
            color = Color.rgb(0x18, 0x4C, 0x43)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 15f
            color = Color.rgb(0x18, 0x4C, 0x43)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 12f
            color = Color.rgb(0x22, 0x22, 0x22)
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10f
            color = Color.rgb(0x55, 0x55, 0x55)
        }

        val now = Date()
        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(now)
        val todayLabel = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(now)

        val goal = data.targets ?: GlucoseTargetsEntity()
        val readings = data.glucose.filter { it.value > 0 && it.value.isFinite() }
        val count = readings.size
        val average = if (count == 0) 0.0 else readings.map { it.value }.average()
        val minimum = readings.minByOrNull { it.value }?.value
        val maximum = readings.maxByOrNull { it.value }?.value
        val inRange = readings.count {
            classifyGlucose(it.value, goal, it.meal != "ayunas") == GlucoseStatus.IN_RANGE
        }
        val inRangePercent = if (count == 0) 0 else inRange * 100 / count
        val latest = data.glucose.maxByOrNull { parseIso(it.date) }

        val totalCarbs = data.food.mapNotNull { it.carbs }.sum()
        val recentFood = data.food.sortedByDescending { parseIso(it.date) }.take(20)

        try {
            var pageNumber = 1
            var page = document.startPage(pageInfo(pageNumber))
            var canvas = page.canvas
            var y = MARGIN

            fun nextPage() {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(pageInfo(pageNumber))
                canvas = page.canvas
                y = MARGIN
            }

            fun line(text: String, paint: Paint, leading: Float = 20f) {
                if (y + leading > PAGE_HEIGHT - MARGIN) nextPage()
                canvas.drawText(text.take(95), MARGIN, y, paint)
                y += leading
            }

            fun section(title: String) {
                y += 12f
                line(title, sectionPaint, 24f)
            }

            // ── Header ──
            line("Glucora", titlePaint, 32f)
            line("Informe de salud", bodyPaint, 20f)
            data.profileName?.takeIf { it.isNotBlank() }?.let { line("Perfil: ${it.take(80)}", bodyPaint) }
            line("Fecha: $todayLabel", bodyPaint)
            line("Generado: $generatedAt", smallPaint, 28f)

            // ── Glucose statistics ──
            section("Estadísticas de glucosa")
            line("Mediciones registradas: $count", bodyPaint)
            line("Promedio: ${formatGlucose(average, data.unit)} ${unitLabel(data.unit)}", bodyPaint)
            minimum?.let { line("Mínimo: ${formatGlucose(it, data.unit)} ${unitLabel(data.unit)}", bodyPaint) }
            maximum?.let { line("Máximo: ${formatGlucose(it, data.unit)} ${unitLabel(data.unit)}", bodyPaint) }
            line("Dentro de meta: $inRangePercent% ($inRange de $count)", bodyPaint)
            latest?.let {
                line(
                    "Última medición: ${formatGlucose(it.value, data.unit)} ${unitLabel(data.unit)} - ${formatDateTime(it.date)}",
                    bodyPaint,
                )
            }

            // ── Targets ──
            section("Metas de glucosa")
            line(
                "En ayunas: ${formatGlucose(goal.fastingMin.toDouble(), data.unit)} - " +
                    "${formatGlucose(goal.fastingMax.toDouble(), data.unit)} ${unitLabel(data.unit)}",
                bodyPaint,
            )
            line(
                "Después de comer: menos de ${formatGlucose(goal.afterMealMax.toDouble(), data.unit)} ${unitLabel(data.unit)}",
                bodyPaint,
            )

            // ── Food log summary ──
            section("Resumen de comidas")
            line("Comidas registradas: ${data.food.size}", bodyPaint)
            line("Carbohidratos totales: ${totalCarbs.toInt()} g", bodyPaint)
            y += 6f
            if (recentFood.isEmpty()) {
                line("No hay comidas registradas.", smallPaint)
            } else {
                recentFood.forEach { entry ->
                    line(
                        "- ${formatDateTime(entry.date)} | ${mealLabel(entry.mealType)}: ${entry.foods}",
                        smallPaint,
                        18f,
                    )
                    entry.carbs?.let { line("   ${it.toInt()} g de carbohidratos", smallPaint, 16f) }
                }
            }

            section("Nota")
            line("Informe generado localmente por Glucora. No sustituye consejo médico.", smallPaint)

            document.finishPage(page)
            document.writeTo(output)
        } finally {
            document.close()
        }

        return output.toByteArray()
    }

    private fun pageInfo(number: Int): PdfDocument.PageInfo =
        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create()

    private fun mealLabel(mealType: String): String = when (mealType) {
        "desayuno" -> "Desayuno"
        "almuerzo" -> "Almuerzo"
        "cena" -> "Cena"
        "colacion" -> "Merienda"
        else -> mealType
    }
}
