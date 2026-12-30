package com.headachediary.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** Период для статистики и отчётов. */
enum class Period(val title: String, val days: Long?) {
    THIS_WEEK("Эта неделя", null),
    THIS_MONTH("Этот месяц", null),
    MONTH("30 дней", 30),
    QUARTER("3 месяца", 91),
    YEAR("Год", 365),
    ALL("Всё время", null),
    CUSTOM("Свои даты", null),
    ;

    fun range(
        today: LocalDate,
        firstDay: Long?,
        custom: Pair<LocalDate, LocalDate>? = null,
    ): Pair<LocalDate, LocalDate> {
        if (this == CUSTOM && custom != null) return custom
        if (this == THIS_WEEK) return weekStart(today) to today
        if (this == THIS_MONTH) return today.withDayOfMonth(1) to today
        val from = if (days != null) {
            today.minusDays(days - 1)
        } else {
            firstDay?.let { LocalDate.ofEpochDay(it) }?.takeIf { it.isBefore(today) } ?: today
        }
        return from to today
    }
}

data class CountItem(val label: String, val count: Int, val note: String? = null)

/** Столбик графика: значение 0..1 и подпись для выбранного столбика. */
data class ChartBar(
    val shortLabel: String,
    val description: String,
    val value: Float,
    val severity: Float? = null,
    val epochDay: Long? = null,
)

class Statistics(
    records: List<Attack>,
    val from: LocalDate,
    val to: LocalDate,
    private val scaleMax: Int,
    /** Порог предупреждения о частом приёме, дней в месяц. */
    val overuseDays: Int = 10,
) {
    private val ru = Locale.forLanguageTag("ru")
    private val attacks = records.filter { it.epochDay in from.toEpochDay()..to.toEpochDay() }
    val timeOfDay = timeBands(attacks)
    private val byDay: Map<Long, List<Attack>> = attacks.groupBy { it.epochDay }
    private val filled = attacks.filter { !it.quick }

    val totalDays: Int = (ChronoUnit.DAYS.between(from, to) + 1).toInt()
    val painDays: Int = byDay.size
    val attackCount: Int = attacks.size
    val averageIntensity: Float? = attacks.mapNotNull { it.severity }
        .takeIf { it.isNotEmpty() }
        ?.average()?.toFloat()?.times(scaleMax)
    val medicationDays: Int = byDay.count { (_, list) -> list.any { it.medications.isNotEmpty() } }

    /** Дней с обезболивающим в пересчёте на 30 дней (для предупреждения об абузусе). */
    val medicationDaysPer30: Float = if (totalDays > 0) medicationDays * 30f / totalDays else 0f
    val overuseWarning: Boolean = totalDays >= 14 && medicationDaysPer30 >= overuseDays

    /** Основной график: по дням (≤ 31 дня), по неделям (≤ 92 дней) или по месяцам. */
    val timeline: List<ChartBar>
    val timelineTitle: String

    init {
        when {
            totalDays <= 31 -> {
                timelineTitle = "Сила боли по дням"
                timeline = (0 until totalDays).map { i ->
                    val date = from.plusDays(i.toLong())
                    val list = byDay[date.toEpochDay()].orEmpty()
                    val severity = list.mapNotNull { it.severity }.maxOrNull()
                    val text = "${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, ru)}: " + when {
                        list.isEmpty() -> "нет записей"
                        severity == null -> "запись без оценки"
                        else -> "сила ${(severity * scaleMax).roundToInt()} из $scaleMax"
                    }
                    ChartBar(
                        shortLabel = date.dayOfMonth.toString(),
                        description = text,
                        value = when {
                            list.isEmpty() -> 0f
                            severity == null -> 0.15f
                            else -> severity
                        },
                        severity = severity,
                        epochDay = date.toEpochDay(),
                    )
                }
            }
            totalDays <= 92 -> {
                timelineTitle = "Дней с головной болью по неделям"
                val weeks = (totalDays + 6) / 7
                val counts = (0 until weeks).map { w ->
                    val start = from.plusDays(w * 7L)
                    val end = minOf(start.plusDays(6), to)
                    val days = (0..ChronoUnit.DAYS.between(start, end)).count {
                        byDay.containsKey(start.plusDays(it).toEpochDay())
                    }
                    Triple(start, end, days)
                }
                timeline = counts.map { (start, end, days) ->
                    val length = ChronoUnit.DAYS.between(start, end) + 1
                    ChartBar(
                        shortLabel = "${start.dayOfMonth}.${"%02d".format(start.monthValue)}",
                        description = "${start.dayOfMonth}.${"%02d".format(start.monthValue)}–" +
                            "${end.dayOfMonth}.${"%02d".format(end.monthValue)}: дней с болью $days из $length",
                        value = days.toFloat() / length,
                    )
                }
            }
            else -> {
                timelineTitle = "Дней с головной болью по месяцам"
                val months = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }
                    .takeWhile { !it.isAfter(YearMonth.from(to)) }
                    .toList()
                val byMonth = byDay.keys.groupingBy { YearMonth.from(LocalDate.ofEpochDay(it)) }.eachCount()
                val counts = months.map { ym -> ym to (byMonth[ym] ?: 0) }
                val max = counts.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                timeline = counts.map { (ym, days) ->
                    val length = ChronoUnit.DAYS.between(maxOf(from, ym.atDay(1)), minOf(to, ym.atEndOfMonth())) + 1
                    val name = ym.month.getDisplayName(TextStyle.SHORT_STANDALONE, ru)
                    ChartBar(
                        shortLabel = name,
                        description = "${ym.month.getDisplayName(TextStyle.FULL_STANDALONE, ru)} ${ym.year}: " +
                            "дней с болью $days из $length",
                        value = days.toFloat() / max,
                    )
                }
            }
        }
    }

    val weekdays: List<ChartBar> = run {
        val counts = DayOfWeek.entries.associateWith { dow ->
            byDay.keys.count { LocalDate.ofEpochDay(it).dayOfWeek == dow }
        }
        val max = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        DayOfWeek.entries.map { dow ->
            val count = counts[dow] ?: 0
            ChartBar(
                shortLabel = dow.getDisplayName(TextStyle.SHORT_STANDALONE, ru),
                description = "${dow.getDisplayName(TextStyle.FULL_STANDALONE, ru)}: $count дн. с болью",
                value = count.toFloat() / max,
            )
        }
    }

    val medications: List<CountItem> = run {
        val withMeds = attacks.filter { it.medications.isNotEmpty() }
        val names = withMeds.flatMap { a -> a.medications.map { it.name }.distinct() }
        names.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
            .map { (name, count) ->
                val answered = withMeds.filter { a -> a.relief != null && a.medications.any { it.name == name } }
                val note = if (answered.isEmpty()) {
                    null
                } else {
                    val yes = answered.count { it.relief == Relief.YES }
                    val little = answered.count { it.relief == Relief.LITTLE }
                    val no = answered.count { it.relief == Relief.NO }
                    "Помогло: да — $yes, немного — $little, нет — $no"
                }
                CountItem(name, count, note)
            }
    }

    val relief: List<CountItem> = Relief.entries.map { r ->
        CountItem(r.title, attacks.count { it.relief == r })
    }.filter { it.count > 0 }

    /** Распределение приступов по силе. */
    val intensityLevels: List<CountItem> = run {
        val levels = attacks.map { a -> a.severity?.let { com.headachediary.ui.DiaryColors.levelName(it) } ?: "Без оценки" }
        listOf("Слабая", "Умеренная", "Сильная", "Без оценки")
            .map { name -> CountItem(name, levels.count { it == name }) }
            .filter { it.count > 0 }
    }
    val durations = countValues(filled.mapNotNull { it.duration })
    val symptoms = countValues(filled.flatMap { it.symptoms })
    val triggers = countValues(filled.flatMap { it.triggers })
    val locations = countValues(filled.flatMap { it.locations })
    val painTypes = countValues(filled.flatMap { it.painTypes })

    private fun countValues(values: List<String>): List<CountItem> =
        values.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
            .map { CountItem(it.key, it.value) }
}
