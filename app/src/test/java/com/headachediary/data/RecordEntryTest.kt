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

    private val draft = QuestionnaireDraft(QuestionnaireMode.STANDARD, false, emptyList(), null,
        3, "  заметка  ", null, 640, listOf("Лоб"), listOf("Ноющая"), listOf("Аура"), listOf("Стресс"))

    @Test fun sameFormPreservesTypedAndChosenMedicinesWithAmounts() {
        val d = draft.withMedicine("A", "1").copy(newMedicine = " A; B; b ;")
        val a = d.toAttack(1, 2000, 5, null)
        assertEquals(listOf(MedIntake("A", "1"), MedIntake("B")), a.medications)
        assertEquals("заметка", a.note)
    }

    @Test fun editingKeepsIdentityAndAnswersWhenDetailsFold() {
        val original = entry(3).copy(id = 9)
        val a = draft.toAttack(2, 3000, 5, original)
        assertEquals(9L, a.id)
        assertEquals(listOf("Лоб"), a.locations)
        assertEquals(draft.symptoms, a.symptoms)
        assertEquals(draft.triggers, a.triggers)
        assertEquals(draft.painTypes, a.painTypes)
    }

    @Test fun removingLastMedicineClearsRelief() {
        val d = draft.withMedicine("B").copy(relief = Relief.YES).withoutMedicine(0)
        assertTrue(d.medications.isEmpty())
        assertNull(d.relief)
    }

    @Test fun locationCanBeCombinedAndUnselected() {
        assertEquals(listOf("Виски"), draft.locations.toggleChoice("Виски").toggleChoice("Лоб"))
    }

    @Test fun invalidClockCannotBeSaved() {
        assertEquals(1439, clockMinute("23", "59"))
        assertNull(clockMinute("24", "00"))
        assertNull(clockMinute("10", "60"))
        assertNull(clockMinute("", "05"))
    }
}
