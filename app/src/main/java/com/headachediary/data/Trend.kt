package com.headachediary.data

import java.time.LocalDate
import kotlin.math.abs

/**
 * Тенденция: становится ли головная боль реже или чаще.
 *
 * Математика (простая и честная):
 * 1. Берём полные календарные недели (пн–вс). Текущую неделю не учитываем — она ещё не закончилась
 *    и всегда выглядела бы «лучше». Недели до начала дневника тоже не учитываем: это не «0 дней боли»,
 *    а отсутствие данных.
 * 2. Для каждой недели считаем дни с головной болью (0…7). Число приступов не берём: один долгий
 *    приступ можно записать дважды, а «дни с болью» — стандартная мера в дневниках мигрени.
 * 3. Скользящее среднее за 4 недели сглаживает случайные всплески — его и рисуем линией.
 * 4. Вывод: среднее за последние 4 недели против 4 недель перед ними.
 *    «Без изменений», если разница меньше 0,3 дня в неделю или меньше 15 %.
 *    Для вывода нужно минимум 8 полных недель и хотя бы одна запись за это время.
 */
data class WeekPoint(val start: LocalDate, val painDays: Int, val average: Float?)

enum class TrendDirection { DOWN, UP, FLAT, NOT_ENOUGH }

data class Trend(
    val weeks: List<WeekPoint>,
    /** Текущая (неполная) неделя — показывается отдельно, в вывод не входит. */
    val currentWeek: PeriodCount,
    val recentAverage: Float?,
    val previousAverage: Float?,
    val direction: TrendDirection,
    /** Сколько ещё полных недель нужно для вывода. */
    val weeksMissing: Int,
) {
    val delta: Float? get() = if (recentAverage != null && previousAverage != null) recentAverage - previousAverage else null
    val percent: Int? get() {
        val p = previousAverage ?: return null
        val d = delta ?: return null
        return if (p > 0f) (d / p * 100).toInt() else null
    }
}

private const val WINDOW = 4
private const val MIN_WEEKS = WINDOW * 2

fun computeTrend(attacks: List<Attack>, weeksBack: Int = 12, today: LocalDate = LocalDate.now()): Trend {
    val firstDay = attacks.minOfOrNull { it.epochDay }?.let { LocalDate.ofEpochDay(it) }
    val currentStart = weekStart(today)
    val days = attacks.map { it.epochDay }.toSet()

    // Берём на WINDOW-1 недель больше, чтобы скользящее среднее было уже у первой показанной недели.
    val all = (weeksBack + WINDOW - 1 downTo 1).map { back -> currentStart.minusWeeks(back.toLong()) }
        .filter { start -> firstDay != null && !start.isBefore(firstDay) }
        .map { start -> start to (0..6).count { (start.toEpochDay() + it) in days } }

    val points = all.mapIndexed { i, (start, count) ->
        val window = if (i >= WINDOW - 1) all.subList(i - WINDOW + 1, i + 1) else null
        WeekPoint(start, count, window?.let { w -> w.sumOf { it.second }.toFloat() / WINDOW })
    }.takeLast(weeksBack)

    val counts = all.map { it.second }
    val recent = counts.takeLast(WINDOW)
    val previous = counts.dropLast(WINDOW).takeLast(WINDOW)
    val enough = counts.size >= MIN_WEEKS && counts.takeLast(MIN_WEEKS).any { it > 0 }
    val recentAvg = if (recent.size == WINDOW) recent.average().toFloat() else null
    val prevAvg = if (enough && previous.isNotEmpty()) previous.average().toFloat() else null

    val direction = when {
        recentAvg == null || prevAvg == null -> TrendDirection.NOT_ENOUGH
        else -> {
            val d = recentAvg - prevAvg
            val relative = if (prevAvg > 0f) abs(d) / prevAvg else if (d == 0f) 0f else 1f
            when {
                abs(d) < 0.3f || relative < 0.15f -> TrendDirection.FLAT
                d < 0 -> TrendDirection.DOWN
                else -> TrendDirection.UP
            }
        }
    }
    return Trend(
        weeks = points,
        currentWeek = thisWeek(attacks, today),
        recentAverage = recentAvg,
        previousAverage = prevAvg,
        direction = direction,
        weeksMissing = (MIN_WEEKS - counts.size).coerceAtLeast(0),
    )
}

/** Дней с последней записи; null — записей нет вообще. */
fun painFreeStreak(attacks: List<Attack>, today: LocalDate = LocalDate.now()): Int? {
    val last = attacks.filter { it.epochDay <= today.toEpochDay() }.maxOfOrNull { it.epochDay } ?: return null
    return (today.toEpochDay() - last).toInt()
}
