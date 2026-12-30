package com.headachediary.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class QuestionnaireMode(val title: String) {
    STANDARD("Стандартный"),
    EXTENDED("Расширенный"),
}

enum class Relief(val title: String) {
    YES("Да"),
    LITTLE("Немного"),
    NO("Нет"),
}

/** Вопросы опросника. Набор для каждого режима настраивается отдельно. */
enum class Question(val title: String, val settingsTitle: String = title) {
    TIME("Время приступа"),
    MEDICATION("Принимали обезболивающее?", "Обезболивающее и количество"),
    RELIEF("Помогло обезболивающее?"),
    INTENSITY("Сила головной боли"),
    LOCATION("Где болит?"),
    PAIN_TYPE("Какая боль?"),
    SYMPTOMS("Сопутствующие симптомы"),
    TRIGGERS("Что могло вызвать боль?"),
    DURATION("Сколько длилась боль?"),
    NOTE("Заметка"),
    ;

    companion object {
        val DEFAULT_STANDARD = setOf(TIME, INTENSITY, LOCATION, MEDICATION, RELIEF, NOTE)
        val DEFAULT_EXTENDED = entries.toSet()
    }
}

/** Варианты ответов для вопросов расширенного режима. */
object AnswerOptions {
    val LOCATIONS = listOf(
        "Лоб", "Виски", "Затылок", "Темя", "Вокруг глаз",
        "Левая сторона", "Правая сторона", "Вся голова", "Шея",
    )
    val PAIN_TYPES = listOf("Пульсирующая", "Давящая", "Сжимающая", "Колющая", "Ноющая", "Жгучая")
    val SYMPTOMS = listOf(
        "Тошнота", "Рвота", "Светобоязнь", "Звукобоязнь", "Боязнь запахов",
        "Аура", "Головокружение", "Слабость",
    )
    val TRIGGERS = listOf(
        "Стресс", "Недосып", "Пересып", "Погода", "Алкоголь", "Пропуск еды", "Кофеин",
        "Менструация", "Физическая нагрузка", "Экран", "Духота", "Яркий свет", "Шум",
    )
    val DURATIONS = listOf("Меньше часа", "1–4 часа", "4–12 часов", "12–24 часа", "Больше суток", "Ещё болит")
}

/** Приём лекарства; количество — по желанию (например «1 таб.» или «400 мг»). */
data class MedIntake(val name: String, val amount: String? = null)

/**
 * Один приступ головной боли. Записи одного дня (epochDay) показываются
 * вместе как одна запись дня с перечислением времени приступов.
 */
@Entity(tableName = "attacks", indices = [Index("epochDay"), Index("timeMillis")])
data class Attack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val timeMillis: Long,
    /** Записано кнопкой «ГБ» без опросника. */
    val quick: Boolean,
    val mode: QuestionnaireMode = QuestionnaireMode.STANDARD,
    /** Пустой список — обезболивающее не принимали. */
    val medications: List<MedIntake> = emptyList(),
    val relief: Relief? = null,
    val intensity: Int? = null,
    /** Шкала, по которой оценивали силу (5 или 10). */
    val scaleMax: Int? = null,
    val note: String? = null,
    val locations: List<String> = emptyList(),
    val painTypes: List<String> = emptyList(),
    val symptoms: List<String> = emptyList(),
    val triggers: List<String> = emptyList(),
    val duration: String? = null,
)

/** Сила боли от 0 до 1, независимо от шкалы. */
val Attack.severity: Float?
    get() = if (intensity != null && scaleMax != null && scaleMax > 0) {
        intensity.toFloat() / scaleMax
    } else {
        null
    }

val Attack.medicationNames: String
    get() = medications.joinToString { m -> if (m.amount.isNullOrBlank()) m.name else "${m.name} (${m.amount})" }

@Entity(tableName = "medications")
data class Medication(@PrimaryKey val name: String)

data class MedicationOptions(
    val mostFrequent: String?,
    val previous: String?,
    val all: List<String>,
    /** Последнее указанное количество для каждого лекарства — подставляется само. */
    val lastAmounts: Map<String, String>,
)
