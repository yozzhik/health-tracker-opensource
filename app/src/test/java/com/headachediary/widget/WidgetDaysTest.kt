package com.headachediary.widget

import com.headachediary.data.Attack
import com.headachediary.data.quickIntensity
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WidgetDaysTest {
    private val today = LocalDate.of(2024, 3, 5)
    private fun entry(back: Long, score: Int?, scale: Int = 10) = Attack(
        epochDay = today.minusDays(back).toEpochDay(), timeMillis = 0, quick = true,
        intensity = score, scaleMax = scale,
    )

    @Test fun quickButtonsPreserveAllThreeLevelsOnBothScales() {
        for (scale in listOf(5, 10)) {
            val levels = (0..2).map { dayMark(listOf(entry(0, quickIntensity(it, scale), scale))) }
            assertEquals(listOf(DayMark.MILD, DayMark.MEDIUM, DayMark.STRONG), levels)
        }
    }

    @Test fun noRatingIsNotAnEmptyDay() {
        assertEquals(DayMark.EMPTY, dayMark(emptyList()))
        assertEquals(DayMark.UNRATED, dayMark(listOf(entry(0, null))))
        assertEquals(DayMark.MILD, dayMark(listOf(entry(0, 2, 5))))
        assertEquals(DayMark.MEDIUM, dayMark(listOf(entry(0, 7))))
    }

    @Test fun strongestRatingAcrossScalesWins() {
        val entries = listOf(entry(0, 6), entry(0, null), entry(0, 4, 5))
        assertEquals(DayMark.STRONG, dayMark(entries))
        assertEquals(3, dayMark(entries.reversed()).dots)
    }

    @Test fun historyEndsTodayWithoutPaddingWithFutureEntries() {
        val marks = fortnightMarks(listOf(entry(14, 3), entry(13, 5), entry(-1, 4), entry(0, null), entry(5, 9)), today)
        assertEquals(14, marks.size)
        assertEquals(DayMark.MEDIUM, marks.first())
        assertEquals(DayMark.UNRATED, marks.last())
        assertEquals(DayMark.STRONG, marks[8])
        assertEquals(11, marks.count { it == DayMark.EMPTY })
    }

    @Test fun calendarAlwaysIncludesCurrentWeekAtEveryHeight() {
        for (total in 4..6) for (current in 0 until total) for (visible in 1..total) {
            val start = calendarStart(current, visible, total)
            assertTrue(start >= 0 && start + visible <= total)
            assertTrue(current in start until start + visible)
        }
    }
}
