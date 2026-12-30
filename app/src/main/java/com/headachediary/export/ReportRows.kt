package com.headachediary.export

import com.headachediary.data.Attack
import com.headachediary.data.medicationNames
import com.headachediary.ui.formatTime
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Общие строки таблицы для PDF и Excel. */
object ReportRows {
    val headers = listOf(
        "Дата", "Время", "Запись", "Сила", "Обезболивающее", "Помогло",
        "Где болит", "Характер", "Симптомы", "Причины", "Длительность", "Заметка",
    )

    private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun date(a: Attack): String = dateFormat.format(LocalDate.ofEpochDay(a.epochDay))
    fun time(a: Attack): String = formatTime(a.timeMillis)
    fun kind(a: Attack): String = if (a.quick) "Быстрая запись" else "Опросник"
    fun intensity(a: Attack): String =
        if (a.intensity != null && a.scaleMax != null) "${a.intensity}/${a.scaleMax}" else ""
    fun meds(a: Attack): String = a.medicationNames
    fun relief(a: Attack): String = a.relief?.title.orEmpty()

    fun row(a: Attack): List<String> = listOf(
        date(a), time(a), kind(a), intensity(a), meds(a), relief(a),
        a.locations.joinToString(), a.painTypes.joinToString(), a.symptoms.joinToString(),
        a.triggers.joinToString(), a.duration.orEmpty(), a.note.orEmpty(),
    )
}
