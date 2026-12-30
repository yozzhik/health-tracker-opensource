package com.headachediary.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvImportTest {
    private fun row(minute: Long) = Attack(epochDay = 0, timeMillis = minute * 60_000, quick = true)

    @Test fun existingAndInFileDuplicatesShareTheSameMinuteWindow() {
        val batch = listOf(9L, 10L, 11L, 12L, 12L, 13L, 14L).map(::row)
        val fresh = CsvImport.freshRows(batch, listOf(10L))
        assertEquals(listOf(row(12), row(14)), fresh)
        assertEquals(emptyList<Attack>(), CsvImport.freshRows(batch, listOf(10L, 12L, 14L)))
    }

    @Test fun repeatedCsvRowsKeepTheFirstDetails() {
        val rows = CsvImport.importMigrebot(
            "Дата,Время,Головная боль,Принятые медикаменты,Комментарии\n" +
                "2026-02-01,10:00,да,нет,первый\n2026-02-01,10:00,да,нет,второй"
        ).attacks
        assertEquals("первый", CsvImport.freshRows(rows, emptyList()).single().note)
    }
}
