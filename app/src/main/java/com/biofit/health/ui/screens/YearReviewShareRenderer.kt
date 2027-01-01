package com.biofit.health.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.biofit.health.data.YearReviewSummary
import com.biofit.health.data.entity.WeightUnit
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale

/**
 * Renderiza o cartão final "Resumo do Ano" via Canvas nativo (1080x1920 PNG)
 * e compartilha via FileProvider / Intent.ACTION_SEND sem bibliotecas externas.
 */
object YearReviewShareRenderer {

    fun renderAndShare(
        context: Context,
        summary: YearReviewSummary,
        weightUnit: WeightUnit,
        darkTheme: Boolean,
    ): Result<File> {
        return runCatching {
            val bitmap = renderSummaryBitmap(summary, weightUnit, darkTheme)
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(sharedDir, "biofit-retrospectiva-${summary.year}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Minha Retrospectiva ${summary.year} • Biofit-Health")
                putExtra(Intent.EXTRA_TEXT, "Resumo do meu ano de treinos e movimento no Biofit-Health (${summary.year})!")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Compartilhar Retrospectiva ${summary.year}")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            outFile
        }
    }

    fun renderSummaryBitmap(
        summary: YearReviewSummary,
        weightUnit: WeightUnit,
        darkTheme: Boolean,
    ): Bitmap {
        val width = 1080
        val height = 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgTop = if (darkTheme) Color.parseColor("#161114") else Color.parseColor("#FFF7FA")
        val bgBottom = if (darkTheme) Color.parseColor("#2B1B23") else Color.parseColor("#FAD6E2")
        val cardColor = if (darkTheme) Color.parseColor("#211A1E") else Color.parseColor("#FFFFFF")
        val pinkPrimary = Color.parseColor("#F29BB8")
        val onPink = Color.parseColor("#33202A")
        val textPrimary = if (darkTheme) Color.parseColor("#F8EEF2") else Color.parseColor("#33202A")
        val textMuted = if (darkTheme) Color.parseColor("#CBB8C1") else Color.parseColor("#6B525E")

        // Fundo gradiente suave
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), bgTop, bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val numFmt = NumberFormat.getIntegerInstance(Locale("pt", "BR"))

        // Selo superior
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinkPrimary }
        val badgeRect = RectF(72f, 110f, 520f, 184f)
        canvas.drawRoundRect(badgeRect, 36f, 36f, badgePaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onPink
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("BIOFIT-HEALTH • ${summary.year}", 104f, 159f, badgeTextPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 74f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("Retrospectiva", 72f, 290f, titlePaint)
        canvas.drawText("do Ano", 72f, 372f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("Suas conquistas, constância e evolução", 72f, 434f, subtitlePaint)

        // Coleta cartões positivos com dados
        val metrics = mutableListOf<Pair<String, String>>()
        if (summary.totalWorkouts > 0) {
            metrics.add("Treinos concluídos" to numFmt.format(summary.totalWorkouts))
            val hours = summary.totalMinutesTrained / 60L
            val mins = summary.totalMinutesTrained % 60L
            val timeStr = if (hours > 0) "${hours}h ${mins}m" else "${mins} min"
            metrics.add("Tempo treinado" to timeStr)
        }
        if (summary.totalVolumeKg > 0.0) {
            val vol = weightUnit.fromKg(summary.totalVolumeKg)
            val volStr = if (vol >= 1000.0) {
                String.format(Locale("pt", "BR"), "%.1f mil %s", vol / 1000.0, weightUnit.symbol)
            } else {
                "${numFmt.format(vol.toLong())} ${weightUnit.symbol}"
            }
            metrics.add("Volume levantado" to volStr)
        }
        if (summary.personalRecordsBrokenInYear > 0) {
            metrics.add("Recordes pessoais" to numFmt.format(summary.personalRecordsBrokenInYear))
        }
        if (summary.longestWeeklyStreakInYear > 0) {
            val s = summary.longestWeeklyStreakInYear
            metrics.add("Maior sequência" to if (s == 1) "1 semana" else "$s semanas")
        }
        if (summary.totalStepsInYear > 0L) {
            metrics.add("Passos no ano" to numFmt.format(summary.totalStepsInYear))
        }
        if (summary.totalRunDistanceKm > 0.0) {
            val kmStr = String.format(Locale("pt", "BR"), "%.1f km", summary.totalRunDistanceKm)
            metrics.add("Corrida total" to kmStr)
        }
        if (summary.deloadWeeksCount > 0) {
            metrics.add("Semanas de deload" to "${summary.deloadWeeksCount}")
        }

        // Grade 2xN de cartões
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardColor }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 52f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val startY = 500f
        val colWidth = 452f
        val cardHeight = 200f
        val gap = 32f

        metrics.take(6).forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val left = 72f + col * (colWidth + gap)
            val top = startY + row * (cardHeight + gap)
            val rect = RectF(left, top, left + colWidth, top + cardHeight)
            canvas.drawRoundRect(rect, 36f, 36f, cardPaint)
            canvas.drawText(label, left + 32f, top + 68f, labelPaint)
            canvas.drawText(value, left + 32f, top + 148f, valuePaint)
        }

        // Destaques finais (Top exercício / Mês mais ativo)
        var footerCardTop = startY + ((metrics.take(6).size + 1) / 2) * (cardHeight + gap) + 16f
        val highlights = mutableListOf<String>()
        summary.mostActiveMonthName?.let {
            highlights.add("Mês mais ativo: $it (${summary.mostActiveMonthWorkouts} treinos)")
        }
        summary.topExercises.firstOrNull()?.let {
            highlights.add("Exercício #1: ${it.exerciseName} (${it.setsCount} séries)")
        }
        summary.topMuscleGroupName?.let {
            highlights.add("Grupo favorito: $it (${summary.topMuscleGroupSets} séries)")
        }
        summary.funVolumeComparison?.let { highlights.add(it) }

        if (highlights.isNotEmpty()) {
            val hHeight = 96f + highlights.size * 64f
            val hRect = RectF(72f, footerCardTop, width - 72f, (footerCardTop + hHeight).coerceAtMost(1760f))
            canvas.drawRoundRect(hRect, 36f, 36f, cardPaint)

            val hTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textPrimary
                textSize = 36f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val hLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textMuted
                textSize = 32f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            canvas.drawText("Destaques de ${summary.year}", 104f, footerCardTop + 68f, hTitlePaint)
            highlights.forEachIndexed { idx, line ->
                val clipped = if (line.length > 46) line.take(45) + "…" else line
                canvas.drawText("• $clipped", 104f, footerCardTop + 130f + idx * 60f, hLinePaint)
            }
        }

        // Rodapé discreto
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Gerado localmente no Biofit-Health • 100% offline", width / 2f, 1850f, footerPaint)

        return bitmap
    }
}
