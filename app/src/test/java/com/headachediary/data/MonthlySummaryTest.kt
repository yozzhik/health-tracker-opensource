package com.headachediary.data

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthlySummaryTest {
    private fun entry(day: Int, vararg names: String) = Attack(
        epochDay = LocalDate.of(2025, 2, day).toEpochDay(),
        timeMillis = 0L,
        quick = false,
        medications = names.map { MedIntake(it) },
    )

    @Test fun countsUniqueDaysAndAliases() {
        val today = LocalDate.of(2025, 2, 15)
        val month = YearMonth.from(today)
        val entries = listOf(
            entry(1, "Сумотриптан", "Сумотриптан"),
            entry(1, " суматриптан "),
            entry(2, "Ибупрофен"),
            entry(3),
            entry(4, "СУМАТРИПТАН", "Ибупрофен"),
            entry(20, "Суматриптан"),
        )
        val row = monthRows(entries, month, month, today).single()
        assertEquals(4, row.count.painDays)
        assertEquals(3, row.medicationDaysFor(null))
        assertEquals(2, row.medicationDaysFor("суматриптан"))
        assertEquals(2, row.medicationDaysFor("ибупрофен"))
        assertEquals(0, row.medicationDaysFor("другое"))
    }

    @Test fun emptyMonthHasZeroRecordedDays() {
        val today = LocalDate.of(2025, 3, 10)
        val month = YearMonth.of(2025, 2)
        val row = monthRows(emptyList(), month, month, today).single()
        assertEquals(0, row.count.painDays)
        assertEquals(0, row.medicationDaysFor(null))
    }
}
