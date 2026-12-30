package com.headachediary.data

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Сводка месяца для календаря головных болей. */
class CalendarSummaryTest {
    private val today = LocalDate.of(2025, 3, 12)

    private fun entry(
        date: LocalDate,
        intensity: Int? = null,
        quick: Boolean = false,
        vararg meds: String,
    ) = Attack(
        epochDay = date.toEpochDay(),
        timeMillis = date.toEpochDay() * 86_400_000L,
        quick = quick,
        intensity = intensity,
        scaleMax = if (intensity != null) 5 else null,
        medications = meds.map { MedIntake(it) },
    )

    @Test fun countsDaysAttacksMedsAndAverageForMonth() {
        val attacks = listOf(
            entry(LocalDate.of(2025, 3, 1), 2, meds = arrayOf("Ибупрофен")),
            entry(LocalDate.of(2025, 3, 1), 4),
            entry(LocalDate.of(2025, 3, 5), 1),
            entry(LocalDate.of(2025, 3, 6), quick = true),
            entry(LocalDate.of(2025, 2, 20), 5),
        )
        val s = monthCalendarSummary(attacks, YearMonth.of(2025, 3), today)
        assertEquals(3, s.painDays)
        assertEquals(4, s.attacks)
        assertEquals(1, s.medDays)
        // Средняя сила только по записям с оценкой: (2 + 4 + 1) / 3 из 5 → 7/15.
        assertEquals(3, s.ratedAttacks)
        assertEquals((2f + 4f + 1f) / 3f / 5f, s.averageSeverity!!, 0.0001f)
    }

    @Test fun ignoresEntriesAfterTodayAndInOtherMonths() {
        val attacks = listOf(
            entry(LocalDate.of(2025, 3, 10), 3),
            entry(LocalDate.of(2025, 3, 20), 5), // будущий день
            entry(LocalDate.of(2025, 4, 1), 5),
        )
        val s = monthCalendarSummary(attacks, YearMonth.of(2025, 3), today)
        assertEquals(1, s.painDays)
        assertEquals(1, s.attacks)
        assertEquals(3f / 5f, s.averageSeverity!!, 0.0001f)
    }

    @Test fun monthWithoutEntriesHasNoAverage() {
        val s = monthCalendarSummary(emptyList(), YearMonth.of(2025, 3), today)
        assertEquals(0, s.painDays)
        assertEquals(0, s.attacks)
        assertEquals(0, s.medDays)
        assertNull(s.averageSeverity)
        assertEquals(0, s.ratedAttacks)

        // Незавершённый месяц: считаются только дни до today включительно.
        val future = monthCalendarSummary(emptyList(), YearMonth.of(2025, 4), today)
        assertEquals(0, future.painDays)
        assertNull(future.averageSeverity)
    }
}
