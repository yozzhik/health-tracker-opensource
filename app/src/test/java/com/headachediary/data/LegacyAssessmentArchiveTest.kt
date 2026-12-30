package com.headachediary.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LegacyAssessmentArchiveTest {
    @Test fun archivedResultsRoundTripWithoutChangingRawData() {
        val records = listOf(
            TestResult(11, TestType.MIDAS, 123456789L, 42, listOf("1", "2")),
            TestResult(12, TestType.HIT6, 123456790L, 51, listOf("0", "3")),
        )
        val backup = Backup.toJson(emptyList(), emptyList(), records, emptyList(), AppSettings())
        assertEquals(records, Backup.fromJson(backup).tests)
        assertEquals(listOf("MIDAS", "HIT6"), TestType.entries.map { it.name })
    }
}
