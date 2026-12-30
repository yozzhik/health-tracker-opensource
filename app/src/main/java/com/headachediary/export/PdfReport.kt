package com.headachediary.export

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.headachediary.data.Attack
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import com.headachediary.data.ChartBar
import com.headachediary.data.Course
import com.headachediary.data.CourseEffect
import com.headachediary.data.Statistics
import com.headachediary.data.TestResult
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.formatFullDate
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Отчёт для врача: сводка за период и таблица приступов (A4). */
class PdfReport(
    private val attacks: List<Attack>,
    private val stats: Statistics,
    private val tests: List<TestResult> = emptyList(),
    private val courses: List<Pair<Course, CourseEffect>> = emptyList(),
) {
    private val pageWidth = 595
    private val pageHeight = 842
    private val margin = 36f
    private val bottom = pageHeight - margin

    private val title = paint(16f, bold = true)
    private val heading = paint(12f, bold = true)
    private val body = paint(10f)
    private val small = paint(8f)
    private val smallBold = paint(8f, bold = true)
    private val line = Paint().apply { strokeWidth = 0.5f; color = 0xFFBBBBBB.toInt() }

    // Колонки таблицы: дата, время, сила, обезболивающее, помогло, подробности.
    private val columns = listOf(52f, 32f, 30f, 120f, 46f)
    private val tableWidth = pageWidth - 2 * margin

    private lateinit var document: PdfDocument
    private var page: PdfDocument.Page? = null
    private var pageNumber = 0
    private var y = 0f

    fun write(out: OutputStream) {
        document = PdfDocument()
        newPage()
        drawSummary()
        drawTable()
        finishPage()
        document.writeTo(out)
        document.close()
    }

    private fun drawSummary() {
        text("Дневник головной боли", title)
        y += 4
        text("Период: ${formatFullDate(stats.from)} — ${formatFullDate(stats.to)}", body)
        text(
            "Сформировано: " + DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))
                .format(LocalDate.now()),
            small,
        )
        y += 10
        text("Сводка", heading)
        val avg = stats.averageIntensity?.let { "%.1f".format(it) } ?: "—"
        listOf(
            "Дней с головной болью: ${stats.painDays} из ${stats.totalDays}",
            "Приступов записано: ${stats.attackCount}",
            "Средняя сила боли: $avg",
            "Дней с приёмом обезболивающих: ${stats.medicationDays} " +
                "(≈ ${stats.medicationDaysPer30.toInt()} в месяц)",
        ).forEach { text("• $it", body) }

        if (stats.overuseWarning) {
            text("⚠ Частый приём обезболивающих (порог ${stats.overuseDays} дней в месяц) — риск лекарственно-индуцированной головной боли.", body)
        }

        y += 6
        drawChart(stats.timelineTitle, stats.timeline, colorBySeverity = stats.totalDays <= 31)
        drawChart("По дням недели", stats.weekdays, colorBySeverity = false)

        if (courses.isNotEmpty()) {
            y += 6
            text("Профилактическое лечение", heading)
            courses.forEach { (c, e) ->
                val period = "с ${DateTimeFormatter.ofPattern("dd.MM.yyyy").format(LocalDate.ofEpochDay(c.startDay))}" +
                    (c.endDay?.let { " по " + DateTimeFormatter.ofPattern("dd.MM.yyyy").format(LocalDate.ofEpochDay(it)) } ?: ", продолжается")
                val effect = if (e.duringDays >= 14) {
                    "; дней с болью в месяц: до — ${e.beforePer30?.let { "%.1f".format(it) } ?: "н/д"}, " +
                        "на курсе — ${e.duringPer30?.let { "%.1f".format(it) } ?: "н/д"}"
                } else {
                    ""
                }
                text("• ${c.name}${c.dose?.let { " ($it)" } ?: ""}, $period$effect", body)
            }
        }

        if (tests.isNotEmpty()) {
            y += 6
            text("Архив результатов", heading)
            tests.take(8).forEach { t ->
                val date = DateTimeFormatter.ofPattern("dd.MM.yyyy")
                    .format(java.time.Instant.ofEpochMilli(t.timeMillis).atZone(java.time.ZoneId.systemDefault()))
                text("• ${t.type.title} ($date): ${t.score} баллов", body)
            }
        }

        if (stats.medications.isNotEmpty()) {
            y += 6
            text("Обезболивающие", heading)
            stats.medications.forEach { m ->
                text("• ${m.label}: ${m.count}" + (m.note?.let { " ($it)" } ?: ""), body)
            }
        }
        listOf(
            "Симптомы" to stats.symptoms,
            "Возможные причины" to stats.triggers,
            "Локализация" to stats.locations,
            "Характер боли" to stats.painTypes,
        ).forEach { (name, items) ->
            if (items.isNotEmpty()) {
                y += 6
                text(name, heading)
                wrapped(items.joinToString { "${it.label} — ${it.count}" }, body, tableWidth)
            }
        }
        y += 12
    }

    private fun drawTable() {
        text("Записи", heading)
        if (attacks.isEmpty()) {
            text("За период записей нет.", body)
            return
        }
        drawHeader()
        attacks.forEach { a ->
            val details = listOf(
                a.locations.joinToString(),
                a.painTypes.joinToString(),
                a.symptoms.joinToString(),
                a.triggers.joinToString().takeIf { it.isNotEmpty() }?.let { "причины: $it" }.orEmpty(),
                a.duration.orEmpty(),
                a.note.orEmpty(),
            ).filter { it.isNotEmpty() }.joinToString("; ")
            val cells = listOf(
                ReportRows.date(a),
                ReportRows.time(a),
                ReportRows.intensity(a).ifEmpty { "б/о" },
                ReportRows.meds(a),
                ReportRows.relief(a),
                details,
            )
            val wrappedCells = cells.mapIndexed { i, c -> wrap(c, small, columnWidth(i) - 4) }
            val rowHeight = (wrappedCells.maxOf { it.size }.coerceAtLeast(1)) * 10f + 4
            if (y + rowHeight > bottom) {
                newPage()
                drawHeader()
            }
            var x = margin
            wrappedCells.forEachIndexed { i, lines ->
                lines.forEachIndexed { li, l -> canvas().drawText(l, x + 2, y + 9 + li * 10f, small) }
                x += columnWidth(i)
            }
            y += rowHeight
            canvas().drawLine(margin, y, margin + tableWidth, y, line)
        }
    }

    /** Столбчатый график: столбики со скруглением, подписи части столбиков снизу. */
    private fun drawChart(title: String, bars: List<ChartBar>, colorBySeverity: Boolean) {
        if (bars.isEmpty()) return
        val chartHeight = 70f
        val needed = heading.textSize * 1.35f + chartHeight + 16f
        if (y + needed > bottom) newPage()
        text(title, heading)
        y += 4
        val top = y
        val base = top + chartHeight
        val gap = if (bars.size > 20) 1f else 2f
        val barWidth = (tableWidth - gap * (bars.size - 1)) / bars.size
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        bars.forEachIndexed { i, bar ->
            val x = margin + i * (barWidth + gap)
            if (bar.value > 0f) {
                fill.color = when {
                    !colorBySeverity -> PRIMARY
                    bar.severity != null -> DiaryColors.forSeverity(bar.severity).toArgb()
                    else -> DiaryColors.Unrated.toArgb()
                }
                val h = (bar.value.coerceIn(0.04f, 1f)) * chartHeight
                canvas().drawRoundRect(RectF(x, base - h, x + barWidth, base), 2f, 2f, fill)
            }
        }
        canvas().drawLine(margin, base, margin + tableWidth, base, line)
        val step = if (bars.size <= 13) 1 else (bars.size + 5) / 6
        bars.forEachIndexed { i, bar ->
            if (i % step == 0) {
                val x = margin + i * (barWidth + gap)
                canvas().drawText(bar.shortLabel, x, base + 9f, small)
            }
        }
        y = base + 14f
    }

    private fun drawHeader() {
        val names = listOf("Дата", "Время", "Сила", "Обезболивающее", "Помогло", "Подробности")
        var x = margin
        names.forEachIndexed { i, n ->
            canvas().drawText(n, x + 2, y + 9, smallBold)
            x += columnWidth(i)
        }
        y += 13
        canvas().drawLine(margin, y, margin + tableWidth, y, line)
    }

    private fun columnWidth(i: Int): Float = columns.getOrNull(i) ?: (tableWidth - columns.sum())

    private fun text(s: String, p: Paint) {
        wrapped(s, p, tableWidth)
    }

    private fun wrapped(s: String, p: Paint, width: Float) {
        val lineHeight = p.textSize * 1.35f
        wrap(s, p, width).forEach { l ->
            if (y + lineHeight > bottom) newPage()
            y += lineHeight
            canvas().drawText(l, margin, y, p)
        }
    }

    private fun wrap(s: String, p: Paint, width: Float): List<String> {
        if (s.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var current = ""
        for (word in s.split(" ")) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (p.measureText(candidate) <= width) {
                current = candidate
            } else {
                if (current.isNotEmpty()) result += current
                // Слишком длинное слово режем по символам.
                var rest = word
                while (p.measureText(rest) > width && rest.length > 1) {
                    val n = p.breakText(rest, true, width, null).coerceAtLeast(1)
                    result += rest.substring(0, n)
                    rest = rest.substring(n)
                }
                current = rest
            }
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun newPage() {
        finishPage()
        pageNumber++
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        y = margin
    }

    private fun finishPage() {
        page?.let {
            it.canvas.drawText("Стр. $pageNumber", pageWidth - margin - 30, pageHeight - 16f, small)
            document.finishPage(it)
        }
        page = null
    }

    private fun canvas() = page!!.canvas

    private companion object {
        const val PRIMARY = 0xFF1E6B46.toInt()
    }

    private fun paint(size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = 0xFF222222.toInt()
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
}
