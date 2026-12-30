package com.headachediary.data

import org.junit.Assert.*
import org.junit.Test

class RecordEntryTest {
    private fun entry(score: Int = 0, medication: String = "", note: String = "") =
        recordEntry(123L, 123456L, 5, score, medication, note, QuestionnaireMode.STANDARD)

    @Test fun saveWithoutAnyInputCreatesUnratedAttack() {
        val a = entry()
        assertTrue(a.quick)
        assertNull(a.intensity)
        assertNull(a.scaleMax)
        assertNull(a.severity)
        assertNull(a.note)
        assertTrue(a.medications.isEmpty())
    }

    @Test fun unratedEntryKeepsOptionalDetails() {
        val a = entry(medication = " A 0,5 ; B ; b ; ", note = "  Утром  ")
        assertNull(a.intensity)
        assertEquals(listOf(MedIntake("A 0,5"), MedIntake("B")), a.medications)
        assertEquals("Утром", a.note)
    }

    @Test fun ratedEntryKeepsScaleAndDate() {
        val a = entry(3)
        assertFalse(a.quick)
        assertEquals(3, a.intensity)
        assertEquals(5, a.scaleMax)
        assertEquals(123L, a.epochDay)
        assertEquals(123456L, a.timeMillis)
    }

    @Test fun suggestionCanBeToggledWithoutDroppingTypedMedication() {
        val both = toggleMedication("A", "B")
        assertEquals("A; B", both)
        assertEquals("A", toggleMedication(both, "b"))
    }
}
