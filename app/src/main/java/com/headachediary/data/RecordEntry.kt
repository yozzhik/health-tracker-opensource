package com.headachediary.data

/** Пропущенная оценка не участвует в расчёте средней силы боли. */
internal fun recordEntry(
    day: Long,
    timestamp: Long,
    scale: Int,
    intensity: Int,
    medication: String,
    note: String,
    mode: QuestionnaireMode,
): Attack {
    val rating = intensity.takeIf { it in 1..scale }
    return Attack(
        epochDay = day,
        timeMillis = timestamp,
        quick = rating == null,
        mode = mode,
        medications = medicationNamesFromInput(medication).map { MedIntake(it) },
        intensity = rating,
        scaleMax = rating?.let { scale },
        note = note.trim().ifEmpty { null },
    )
}

// Запятые могут входить в название или дозировку. Разделяем только по точке с запятой.
internal fun medicationNamesFromInput(input: String): List<String> =
    input.split(';').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** Поля одной формы. Текст, набранный перед сохранением, тоже попадёт в запись. */
internal fun QuestionnaireDraft.withMedicine(name: String, amount: String? = null): QuestionnaireDraft {
    val clean = name.trim()
    if (clean.isBlank() || medications.any { it.name.equals(clean, true) }) return this
    return copy(medications = medications + MedIntake(clean, amount), medsAnswered = true)
}

internal fun QuestionnaireDraft.withoutMedicine(index: Int): QuestionnaireDraft {
    val remaining = medications.filterIndexed { i, _ -> i != index }
    return copy(medications = remaining, relief = relief.takeIf { remaining.isNotEmpty() }, medsAnswered = true)
}

internal fun QuestionnaireDraft.toAttack(day: Long, timestamp: Long, scale: Int, existing: Attack?): Attack {
    val entry = recordEntry(day, timestamp, scale, intensity ?: 0, newMedicine, note, mode)
    val allMeds = entry.medications.fold(this) { current, m -> current.withMedicine(m.name) }.medications
    return entry.copy(
        id = existing?.id ?: 0L,
        medications = allMeds,
        relief = relief.takeIf { allMeds.isNotEmpty() },
        locations = locations, painTypes = painTypes, symptoms = symptoms,
        triggers = triggers, duration = duration,
    )
}

internal fun clockMinute(hour: String, minute: String): Int? {
    val h = hour.toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val m = minute.toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return h * 60 + m
}

internal fun List<String>.toggleChoice(value: String): List<String> =
    if (value in this) this - value else this + value
