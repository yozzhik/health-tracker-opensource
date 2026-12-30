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

internal fun toggleMedication(input: String, name: String): String {
    val names = medicationNamesFromInput(input)
    val updated = if (names.any { it.equals(name, ignoreCase = true) }) {
        names.filterNot { it.equals(name, ignoreCase = true) }
    } else {
        names + name
    }
    return updated.joinToString("; ")
}
