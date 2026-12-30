package com.headachediary.widget

import com.headachediary.data.Attack
import com.headachediary.data.severity
import java.time.LocalDate

/** Отсутствие оценки и отсутствие записи имеют разные маркеры. */
internal enum class DayMark(val spoken: String, val dots: Int) {
    EMPTY("нет записей", 0), UNRATED("без оценки", 0),
    MILD("слабая боль", 1), MEDIUM("умеренная боль", 2), STRONG("сильная боль", 3)
}

internal fun dayMark(entries: List<Attack>): DayMark {
    if (entries.isEmpty()) return DayMark.EMPTY
    val score = entries.mapNotNull { it.severity }.maxOrNull() ?: return DayMark.UNRATED
    return when {
        score <= .4f -> DayMark.MILD
        score <= .7f -> DayMark.MEDIUM
        else -> DayMark.STRONG
    }
}

internal fun fortnightMarks(entries: List<Attack>, today: LocalDate): List<DayMark> {
    val days = entries.groupBy { it.epochDay }
    return (13 downTo 0).map { dayMark(days[today.toEpochDay() - it].orEmpty()) }
}

internal fun calendarStart(current: Int, visible: Int, total: Int): Int =
    (current - visible + 1).coerceIn(0, total - visible)
