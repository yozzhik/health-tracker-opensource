package com.headachediary.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Простые календарные сводки: «эта неделя» (с понедельника), «этот месяц» (с 1-го числа),
 * строки по неделям и месяцам, счётчик дней с обезболивающим. Считаются из списка приступов.
 */

/** Итог за отрезок дат. */
data class PeriodCount(
    val from: LocalDate,
    val to: LocalDate,
    /** Дней с головной болью. */
    val painDays: Int,
    /** Всего записей (приступов). */
    val attacks: Int,
    /** Дней, когда принимали обезболивающее. */
    val medDays: Int,
    /** Всего приёмов лекарств (каждое лекарство в записи — один приём). */
    val intakes: Int,
) {
    val length: Int get() = (ChronoUnit.DAYS.between(from, to) + 1).toInt()
}

fun countRange(attacks: List<Attack>, from: LocalDate, to: LocalDate): PeriodCount {
    val a = from.toEpochDay()
    val b = to.toEpochDay()
    val list = attacks.filter { it.epochDay in a..b }
    val byDay = list.groupBy { it.epochDay }
    return PeriodCount(
        from = from,
        to = to,
        painDays = byDay.size,
        attacks = list.size,
        medDays = byDay.count { (_, l) -> l.any { it.medications.isNotEmpty() } },
        intakes = list.sumOf { it.medications.size },
    )
}

fun weekStart(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

/** С понедельника по сегодня. */
fun thisWeek(attacks: List<Attack>, today: LocalDate = LocalDate.now()) =
    countRange(attacks, weekStart(today), today)

/** Вся прошлая неделя, пн–вс. */
fun lastWeek(attacks: List<Attack>, today: LocalDate = LocalDate.now()): PeriodCount {
    val start = weekStart(today).minusWeeks(1)
    return countRange(attacks, start, start.plusDays(6))
}

/** С 1-го числа по сегодня. */
fun thisMonth(attacks: List<Attack>, today: LocalDate = LocalDate.now()) =
    countRange(attacks, today.withDayOfMonth(1), today)

/** Прошлый месяц за те же числа (1-е … сегодняшнее число) — честное сравнение «на эту дату». */
fun lastMonthSameDays(attacks: List<Attack>, today: LocalDate = LocalDate.now()): PeriodCount {
    val prev = YearMonth.from(today).minusMonths(1)
    val end = prev.atDay(minOf(today.dayOfMonth, prev.lengthOfMonth()))
    return countRange(attacks, prev.atDay(1), end)
}

/** Последние [count] календарных недель, начиная с самой старой; последняя — текущая (неполная). */
fun weekRows(attacks: List<Attack>, count: Int, today: LocalDate = LocalDate.now()): List<PeriodCount> {
    val current = weekStart(today)
    return (count - 1 downTo 0).map { back ->
        val start = current.minusWeeks(back.toLong())
        countRange(attacks, start, minOf(start.plusDays(6), today))
    }
}

/** Строка месяца для таблицы: дни месяца → записи. */
data class MonthRow(
    val month: YearMonth,
    val count: PeriodCount,
    val byDay: Map<Int, List<Attack>>,
    /** Месяц ещё идёт — посчитаны не все дни. */
    val partial: Boolean,
)

/** Месяцы от [from] до [to] включительно, от старых к новым. */
fun monthRows(attacks: List<Attack>, from: YearMonth, to: YearMonth, today: LocalDate = LocalDate.now()): List<MonthRow> {
    val byMonth = attacks.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) }
    return generateSequence(from) { it.plusMonths(1) }
        .takeWhile { !it.isAfter(to) }
        .map { ym ->
            val list = byMonth[ym].orEmpty()
            val end = if (ym == YearMonth.from(today)) today else ym.atEndOfMonth()
            MonthRow(
                month = ym,
                count = countRange(list, ym.atDay(1), end),
                byDay = list.groupBy { LocalDate.ofEpochDay(it.epochDay).dayOfMonth },
                partial = ym == YearMonth.from(today),
            )
        }
        .toList()
}

/**
 * Счётчик обезболивающих за текущий месяц относительно порога из настроек.
 * Порог считается в днях: при абузусе важны дни приёма, а не число таблеток.
 */
data class MedLoad(val month: PeriodCount, val last30: PeriodCount, val limit: Int) {
    val days: Int get() = month.medDays
    val fraction: Float get() = if (limit > 0) days.toFloat() / limit else 0f
    val left: Int get() = (limit - days).coerceAtLeast(0)
    val exceeded: Boolean get() = days >= limit
    /** До порога осталось два дня или меньше — пора предупредить. */
    val close: Boolean get() = !exceeded && left <= 2
}

fun medLoad(attacks: List<Attack>, limit: Int, today: LocalDate = LocalDate.now()) = MedLoad(
    month = thisMonth(attacks, today),
    last30 = countRange(attacks, today.minusDays(29), today),
    limit = limit,
)

/** Какие лекарства и сколько раз принимались за период. */
fun medicationCounts(attacks: List<Attack>, from: LocalDate, to: LocalDate): List<CountItem> {
    val a = from.toEpochDay()
    val b = to.toEpochDay()
    return attacks.filter { it.epochDay in a..b }
        .flatMap { at -> at.medications.map { it.name }.distinct() }
        .groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }
        .map { CountItem(it.key, it.value) }
}

/** Сводка месяца для календаря: дни с болью, приступы, лекарства и средняя сила. */
data class MonthSummary(
    val painDays: Int,
    val attacks: Int,
    val medDays: Int,
    /** Средняя сила боли по записям с оценкой (0..1); null — оценок нет. */
    val averageSeverity: Float?,
    val ratedAttacks: Int,
)

/** Считает только записи указанного месяца; будущие дни отбрасываются по [today]. */
fun monthCalendarSummary(attacks: List<Attack>, month: YearMonth, today: LocalDate = LocalDate.now()): MonthSummary {
    val lastDay = minOf(month.atEndOfMonth(), today).toEpochDay()
    val firstDay = month.atDay(1).toEpochDay()
    if (lastDay < firstDay) return MonthSummary(0, 0, 0, null, 0)
    val list = attacks.filter { it.epochDay in firstDay..lastDay }
    val byDay = list.groupBy { it.epochDay }
    val severities = list.mapNotNull { it.severity }
    return MonthSummary(
        painDays = byDay.size,
        attacks = list.size,
        medDays = byDay.count { (_, entries) -> entries.any { it.medications.isNotEmpty() } },
        averageSeverity = severities.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
        ratedAttacks = severities.size,
    )
}

/** Сопоставление названий без изменения записей дневника. */
fun medicationKey(name: String): String = when (val key = name.trim().lowercase(java.util.Locale.ROOT)) {
    "сумотриптан" -> "суматриптан"
    else -> key
}

/** Уникальные дни приёма выбранного лекарства; null — любое обезболивающее. */
fun MonthRow.medicationDaysFor(key: String?): Int {
    if (key == null) return count.medDays
    return byDay.count { (day, entries) ->
        day <= count.to.dayOfMonth && entries.any { attack ->
            attack.medications.any { medicationKey(it.name) == key }
        }
    }
}
