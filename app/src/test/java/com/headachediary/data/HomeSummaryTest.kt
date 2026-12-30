package com.headachediary.data

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Расчёты, по которым строится главная: дни без боли, месяц, тенденция. */
class HomeSummaryTest {
    private val today = LocalDate.of(2025, 3, 12) // среда

    private fun entry(date: LocalDate, intensity: Int? = 3, vararg meds: String) = Attack(
        epochDay = date.toEpochDay(),
        timeMillis = date.toEpochDay() * 86_400_000L,
        quick = false,
        intensity = intensity,
        scaleMax = if (intensity != null) 5 else null,
        medications = meds.map { MedIntake(it) },
    )

    @Test fun streakCountsDaysFromLastPainDayToToday() {
        assertNull(painFreeStreak(emptyList(), today))
        assertEquals(0, painFreeStreak(listOf(entry(today)), today))
        assertEquals(4, painFreeStreak(listOf(entry(today.minusDays(4))), today))
    }

    @Test fun streakIgnoresEntriesAfterToday() {
        assertNull(painFreeStreak(listOf(entry(today.plusDays(1))), today))
        assertEquals(2, painFreeStreak(listOf(entry(today.minusDays(2)), entry(today.plusDays(3))), today))
    }

    @Test fun quickEntryWithoutRatingStillEndsTheStreak() {
        assertEquals(0, painFreeStreak(listOf(entry(today, intensity = null)), today))
    }

    @Test fun monthTilesCountDaysNotAttacks() {
        val attacks = listOf(
            entry(LocalDate.of(2025, 3, 1)),
            entry(LocalDate.of(2025, 3, 1), 4),
            entry(LocalDate.of(2025, 3, 5), 2, "Ибупрофен"),
            entry(LocalDate.of(2025, 2, 20)),
        )
        val month = thisMonth(attacks, today)
        assertEquals(2, month.painDays)
        assertEquals(3, month.attacks)
        assertEquals(1, month.medDays)

        // Прошлый месяц считается по те же числа (1–12 марта → 1–12 февраля): 20 февраля не входит.
        assertEquals(0, lastMonthSameDays(attacks, today).painDays)
        assertEquals(1, lastMonthSameDays(attacks + entry(LocalDate.of(2025, 2, 10)), today).painDays)
    }

    @Test fun weekCountsOnlyDaysFromMonday() {
        val attacks = listOf(
            entry(LocalDate.of(2025, 3, 9)), // воскресенье, прошлая неделя
            entry(LocalDate.of(2025, 3, 10)),
            entry(LocalDate.of(2025, 3, 12)),
        )
        assertEquals(DayOfWeek.MONDAY, weekStart(today).dayOfWeek)
        val week = thisWeek(attacks, today)
        assertEquals(2, week.painDays)
        assertEquals(2, week.attacks)
        assertEquals(3, week.length)
    }

    @Test fun trendNeedsSixFullWeeks() {
        val first = weekStart(today).minusWeeks(2)
        val attacks = listOf(
            entry(first), entry(first.plusDays(1)),
            entry(first.plusWeeks(1)), entry(first.plusWeeks(1).plusDays(3)),
            entry(weekStart(today)), // текущая неполная неделя — в вывод не входит
        )
        val trend = computeTrend(attacks, 12, today)
        assertEquals(TrendDirection.NOT_ENOUGH, trend.direction)
        assertEquals(2, trend.weeks.size)
        assertEquals(listOf(2, 2), trend.weeks.map { it.painDays })
        assertNull(trend.recentAverage)
        assertEquals(4, trend.weeksMissing)
        assertEquals(1, trend.currentWeek.painDays)
    }

    @Test fun trendComparesLastFourWeeksWithFourBeforeThem() {
        val attacks = (1..6).flatMap { back ->
            val start = weekStart(today).minusWeeks(back.toLong())
            val days = if (back <= 4) 2 else 4
            (0 until days).map { entry(start.plusDays(it.toLong())) }
        }
        val trend = computeTrend(attacks, 12, today)
        assertEquals(6, trend.weeks.size)
        assertEquals(listOf(4, 4, 2, 2, 2, 2), trend.weeks.map { it.painDays })
        assertEquals(3f, trend.weeks[3].average)
        assertEquals(2.5f, trend.weeks[4].average)
        assertEquals(2f, trend.weeks[5].average)
        assertEquals(2f, trend.recentAverage)
        assertEquals(4f, trend.previousAverage)
        assertEquals(TrendDirection.DOWN, trend.direction)
        assertEquals(0, trend.weeksMissing)
    }

    @Test fun trendStaysFlatWhenDifferenceIsSmall() {
        val attacks = (1..6).flatMap { back ->
            val start = weekStart(today).minusWeeks(back.toLong())
            (0 until 2).map { entry(start.plusDays(it.toLong())) }
        }
        val trend = computeTrend(attacks, 12, today)
        assertEquals(TrendDirection.FLAT, trend.direction)
        assertEquals(0f, trend.delta)
    }

    @Test fun trendSkipsWeeksBeforeTheFirstEntry() {
        val first = LocalDate.of(2025, 3, 5) // среда: неделя 3–9 марта — первая учтённая
        val trend = computeTrend(listOf(entry(first)), 12, today)
        assertEquals(listOf(1), trend.weeks.map { it.painDays })
        assertEquals(1, trend.weeks.size)
    }
}
