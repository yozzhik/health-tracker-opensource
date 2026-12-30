package com.headachediary.data

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class PeriodInsightsTest {
    private val end = LocalDate.of(2024, 3, 1)
    private fun entry(back: Long, hour: Int = 0, med: Boolean = false): Attack {
        val date = end.minusDays(back)
        return Attack(epochDay = date.toEpochDay(), timeMillis = date.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            quick = false, medications = if (med) listOf(MedIntake("Пример")) else emptyList())
    }

    @Test fun consecutiveFortnightsIncludeLeapDayAndIgnoreOutsideEntries() {
        val data = listOf(entry(28), entry(27), entry(14), entry(13), entry(1, 6, true), entry(1, 7, true), entry(0), entry(-1))
        val pair = comparePeriods(data, end.minusDays(13), end)
        assertEquals(14, pair.previous!!.length)
        assertEquals(2, pair.previous.painDays)
        assertEquals(3, pair.current.painDays)
        assertEquals(4, pair.current.attacks)
        assertEquals(1, pair.current.medDays)
        assertEquals(1, pair.painDayChange)
    }

    @Test fun missingHistoryAndEmptyWindowsAreNotZeroChange() {
        val start = end.minusDays(13)
        assertNull(comparePeriods(listOf(entry(26), entry(2)), start, end).previous)
        assertNull(comparePeriods(listOf(entry(300)), start, end).painDayChange)
        assertNull(comparePeriods(emptyList(), start, end).previous)
        assertEquals(-1, comparePeriods(listOf(entry(27)), start, end).painDayChange)
    }

    @Test fun timeBandsCountEachRecordInLocalTime() {
        val data = listOf(0, 5, 6, 11, 12, 17, 18, 23).map { entry(0, it) } + entry(1, 23)
        assertEquals(listOf(2, 2, 2, 3), timeBands(data, ZoneOffset.UTC).map { it.count })
        assertEquals(listOf(3, 2, 2, 2), timeBands(data, ZoneOffset.ofHours(1)).map { it.count })
    }

    @Test fun partialBucketsUseOnlySelectedDays() {
        val list = listOf(entry(0), entry(33), entry(140))
        val weeks = Statistics(list, end.minusDays(35), end, 10)
        assertEquals(2, weeks.painDays)
        assertEquals(1f, weeks.timeline.last().value)
        val months = Statistics(list, end.minusDays(120), end, 10)
        assertTrue(months.timeline.last().description.contains("1 из 1"))
        assertTrue(Statistics(emptyList(), end, end, 10).timeline.single().description.contains("нет записей"))
    }

    @Test fun oldRecordsAloneDoNotGiveAStableTrend() {
        assertEquals(TrendDirection.NOT_ENOUGH, computeTrend(listOf(entry(300)), today = end).direction)
    }
}
