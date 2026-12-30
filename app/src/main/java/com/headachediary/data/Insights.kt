package com.headachediary.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Один вывод человеческим языком: «Чаще всего болит по понедельникам». */
data class Insight(
    val glyph: String,
    val title: String,
    val detail: String,
    val tone: Tone,
) {
    enum class Tone { GOOD, BAD, NEUTRAL, INFO }
}

private val ru = Locale.forLanguageTag("ru")

private val WEEKDAY_DATIVE = mapOf(
    DayOfWeek.MONDAY to "по понедельникам",
    DayOfWeek.TUESDAY to "по вторникам",
    DayOfWeek.WEDNESDAY to "по средам",
    DayOfWeek.THURSDAY to "по четвергам",
    DayOfWeek.FRIDAY to "по пятницам",
    DayOfWeek.SATURDAY to "по субботам",
    DayOfWeek.SUNDAY to "по воскресеньям",
)

private fun plural(n: Int, one: String, few: String, many: String): String {
    val m100 = n % 100
    val m10 = n % 10
    return when {
        m100 in 11..14 -> many
        m10 == 1 -> one
        m10 in 2..4 -> few
        else -> many
    }
}

private fun days(n: Int) = "$n ${plural(n, "день", "дня", "дней")}"

/**
 * Короткие выводы из дневника. Показываем только то, для чего хватает данных,
 * чтобы не делать громких выводов из двух записей.
 */
fun buildInsights(attacks: List<Attack>, scaleMax: Int, today: LocalDate = LocalDate.now()): List<Insight> {
    val out = mutableListOf<Insight>()
    if (attacks.isEmpty()) return out

    // 1. Этот месяц против тех же дней прошлого.
    val month = thisMonth(attacks, today)
    val prev = lastMonthSameDays(attacks, today)
    val monthName = YearMonth.from(today).month.getDisplayName(TextStyle.FULL_STANDALONE, ru).lowercase(ru)
    val first = LocalDate.ofEpochDay(attacks.minOf { it.epochDay })
    val hasPrev = first <= prev.from && prev.length == month.length && month.attacks + prev.attacks > 0
    val diff = month.painDays - prev.painDays
    out += Insight(
        glyph = when {
            !hasPrev -> "•"
            diff < 0 -> "↓"
            diff > 0 -> "↑"
            else -> "="
        },
        title = "В $monthName — ${days(month.painDays)} с болью",
        detail = when {
            !hasPrev -> "За ${days(month.length)} этого месяца"
            diff < 0 -> "На ${-diff} меньше, чем за те же числа прошлого месяца"
            diff > 0 -> "На $diff больше, чем за те же числа прошлого месяца"
            else -> "Столько же, сколько за те же числа прошлого месяца"
        },
        tone = when {
            !hasPrev -> Insight.Tone.INFO
            diff < 0 -> Insight.Tone.GOOD
            diff > 0 -> Insight.Tone.BAD
            else -> Insight.Tone.NEUTRAL
        },
    )

    // Дальше — за последние 90 дней.
    val from90 = today.minusDays(89).toEpochDay()
    val recent = attacks.filter { it.epochDay in from90..today.toEpochDay() }
    val painDays90 = recent.map { it.epochDay }.toSet()

    // 2. День недели.
    if (painDays90.size >= 6) {
        val byDow = painDays90.groupingBy { LocalDate.ofEpochDay(it).dayOfWeek }.eachCount()
        val max = byDow.maxByOrNull { it.value }
        val second = byDow.values.sortedDescending().getOrNull(1) ?: 0
        if (max != null && max.value >= 3 && max.value > second) {
            out += Insight(
                glyph = LocalDate.now().with(max.key).dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, ru).take(2)
                    .replaceFirstChar { it.uppercase(ru) },
                title = "Чаще всего болит ${WEEKDAY_DATIVE[max.key]}",
                detail = "${days(max.value)} из ${painDays90.size} с болью за 3 месяца",
                tone = Insight.Tone.INFO,
            )
        }
    }

    // 3. Главный фактор.
    val withTriggers = recent.filter { it.triggers.isNotEmpty() }
    if (withTriggers.size >= 3) {
        val top = withTriggers.flatMap { it.triggers.distinct() }.groupingBy { it }.eachCount().maxByOrNull { it.value }
        if (top != null && top.value >= 2) {
            val pct = top.value * 100 / withTriggers.size
            out += Insight(
                glyph = "!",
                title = "Частая отметка — ${top.key.lowercase(ru)}",
                detail = "Отмечен в $pct% записей с факторами за 3 месяца",
                tone = Insight.Tone.NEUTRAL,
            )
        }
    }

    // 4. Помогает ли обезболивающее.
    val answered = recent.filter { it.medications.isNotEmpty() && it.relief != null }
    if (answered.size >= 3) {
        val helped = answered.count { it.relief == Relief.YES || it.relief == Relief.LITTLE }
        val full = answered.count { it.relief == Relief.YES }
        val pct = helped * 100 / answered.size
        out += Insight(
            glyph = "%",
            title = "Обезболивающее помогает в $pct% случаев",
            detail = "Полностью — $full из ${answered.size}, хотя бы немного — $helped",
            tone = if (pct >= 60) Insight.Tone.GOOD else Insight.Tone.BAD,
        )
    }

    // 5. Средняя сила.
    val sev = recent.mapNotNull { it.severity }
    if (sev.size >= 3) {
        val avg = sev.average().toFloat() * scaleMax
        out += Insight(
            glyph = "%.1f".format(ru, avg).replace(",0", ""),
            title = "Средняя сила боли — ${"%.1f".format(ru, avg)} из $scaleMax",
            detail = "По ${sev.size} оценённым приступам за 3 месяца",
            tone = Insight.Tone.INFO,
        )
    }

    // 6. Самый длинный перерыв без записей за 90 дней.
    if (painDays90.size >= 2) {
        val sorted = painDays90.sorted()
        val gaps = sorted.zipWithNext { a, b -> (b - a - 1).toInt() } + (today.toEpochDay() - sorted.last()).toInt()
        val best = gaps.maxOrNull() ?: 0
        if (best >= 3) {
            out += Insight(
                glyph = "★",
                title = "Самый долгий перерыв — ${days(best)}",
                detail = "Дней подряд без записей за последние 90 дней",
                tone = Insight.Tone.GOOD,
            )
        }
    }
    return out
}
