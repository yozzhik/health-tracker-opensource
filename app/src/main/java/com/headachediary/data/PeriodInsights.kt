package com.headachediary.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class PeriodInsights(val current: PeriodCount, val previous: PeriodCount?) {
    val painDayChange: Int? get() = previous?.let { current.painDays - it.painDays }
}

/** firstDay может относиться к более ранним данным за пределами выборки виджета. */
fun comparePeriods(
    attacks: List<Attack>,
    from: LocalDate,
    to: LocalDate,
    firstDay: Long? = attacks.minOfOrNull { it.epochDay },
): PeriodInsights {
    require(!from.isAfter(to))
    val current = countRange(attacks, from, to)
    val start = from.minusDays(current.length.toLong())
    val previous = if (firstDay != null && firstDay <= start.toEpochDay()) {
        countRange(attacks, start, from.minusDays(1)).takeIf { it.attacks + current.attacks > 0 }
    } else null
    return PeriodInsights(current, previous)
}

/** Местное время, как в карточке приступа. За один день возможны несколько записей. */
fun timeBands(attacks: List<Attack>, zone: ZoneId = ZoneId.systemDefault()): List<CountItem> {
    val counts = IntArray(4)
    for (entry in attacks) counts[Instant.ofEpochMilli(entry.timeMillis).atZone(zone).hour / 6]++
    return listOf("Ночь · 00–06", "Утро · 06–12", "День · 12–18", "Вечер · 18–24")
        .mapIndexed { i, label -> CountItem(label, counts[i]) }
}
