package com.headachediary.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Импорт дневника из CSV, выгруженного из Migrebot.
 * Колонки ищутся по названию, поэтому порядок неважен.
 */
object CsvImport {
    class Result(val attacks: List<Attack>, val noPainRows: Int, val badRows: Int)

    /** A row can duplicate an earlier row of this file as well as a saved entry. */
    internal fun freshRows(rows: List<Attack>, recordedMinutes: List<Long>): List<Attack> {
        val seen = recordedMinutes.toHashSet()
        return rows.filter {
            val minute = it.timeMillis / 60_000
            minute - 1 !in seen && minute + 1 !in seen && seen.add(minute)
        }
    }

    /** Разбор CSV (RFC 4180): кавычки, запятые и переносы строк внутри полей. */
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val s = text.removePrefix("﻿")
        while (i < s.length) {
            val c = s[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < s.length && s[i + 1] == '"' -> { field.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> { row.add(field.toString()); field.clear() }
                    '\r' -> Unit
                    '\n' -> {
                        row.add(field.toString()); field.clear()
                        if (row.any { it.isNotEmpty() }) rows.add(row)
                        row = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        row.add(field.toString())
        if (row.any { it.isNotEmpty() }) rows.add(row)
        return rows
    }

    fun isMigrebot(header: List<String>): Boolean {
        val names = header.map { it.trim().lowercase() }
        return "дата" in names && "головная боль" in names && "принятые медикаменты" in names
    }

    fun importMigrebot(text: String): Result {
        val rows = parse(text)
        require(rows.isNotEmpty()) { "Файл пустой" }
        val header = rows.first()
        require(isMigrebot(header)) {
            "Не похоже на выгрузку Migrebot (нужны колонки «Дата», «Головная боль», «Принятые медикаменты»)"
        }
        val index = header.mapIndexed { i, name -> name.trim().lowercase() to i }.toMap()
        fun List<String>.col(name: String): String = index[name]?.let { getOrNull(it) }?.trim().orEmpty()

        val attacks = mutableListOf<Attack>()
        var noPain = 0
        var bad = 0
        for (r in rows.drop(1)) {
            if (r.col("головная боль").equals("нет", ignoreCase = true)) {
                noPain++
                continue
            }
            val date = runCatching { LocalDate.parse(r.col("дата")) }.getOrNull()
            if (date == null) {
                bad++
                continue
            }
            val time = runCatching { LocalTime.parse(r.col("время")) }.getOrDefault(LocalTime.NOON)
            val millis = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

            // «Сумотриптан, Помогло» — по одной строке на препарат.
            val medLines = r.col("принятые медикаменты").lines().map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("нет", ignoreCase = true) }
            val reliefs = mutableListOf<Relief>()
            val meds = medLines.map { line ->
                val comma = line.lastIndexOf(',')
                val effect = if (comma >= 0) line.substring(comma + 1).trim().lowercase() else ""
                val relief = when (effect) {
                    "помогло" -> Relief.YES
                    "немного помогло" -> Relief.LITTLE
                    "не помогло" -> Relief.NO
                    else -> null
                }
                relief?.let { reliefs += it }
                val name = if (relief != null) line.substring(0, comma).trim() else line
                MedIntake(name.replaceFirstChar { it.uppercase() })
            }
            // Итог «помогло ли»: лучший результат среди принятых препаратов.
            val relief = when {
                Relief.YES in reliefs -> Relief.YES
                Relief.LITTLE in reliefs -> Relief.LITTLE
                Relief.NO in reliefs -> Relief.NO
                else -> null
            }

            val intensity = r.col("интенсивность боли").toIntOrNull()?.coerceIn(0, 10)?.takeIf { it > 0 }
            val locations = r.col("локализация").takeIf { it.isNotEmpty() }?.let {
                listOf(
                    when (it.lowercase()) {
                        "слева" -> "Левая сторона"
                        "справа" -> "Правая сторона"
                        "вся" -> "Вся голова"
                        else -> it
                    }
                )
            }.orEmpty()
            val painTypes = r.col("характер").takeIf { it.isNotEmpty() }?.let {
                listOf(
                    when (it.lowercase()) {
                        "пульсировала" -> "Пульсирующая"
                        "давила" -> "Давящая"
                        "ныла" -> "Ноющая"
                        "колола" -> "Колющая"
                        "сжимала" -> "Сжимающая"
                        else -> it
                    }
                )
            }.orEmpty()
            val symptoms = buildList {
                if (r.col("тошнота").equals("да", true)) add("Тошнота")
                if (r.col("фотофобия").equals("да", true)) add("Светобоязнь")
                if (r.col("фонофобия").equals("да", true)) add("Звукобоязнь")
                if (r.col("аура").equals("да", true)) add("Аура")
                if (r.col("нагрузки").equals("да", true)) add("Усиливается при нагрузке")
            }
            val triggers = r.col("триггеры").split(',').map { it.trim() }
                .filter { it.length > 1 && !it.equals("нету", true) && !it.equals("нет", true) }
                .map { t ->
                    when (t.lowercase()) {
                        "сон днём", "сон днем" -> "Сон днём"
                        "голод" -> "Пропуск еды"
                        else -> t.replaceFirstChar { it.uppercase() }
                    }
                }
            val note = buildList {
                if (r.col("признаки мигрени").equals("да", true)) add("Признаки мигрени")
                val start = r.col("начало боли")
                val end = r.col("окончание боли")
                if (start.isNotEmpty()) add("Начало: $start")
                if (end.isNotEmpty()) add("Окончание: " + if (end.equals("нет", true)) "не прошла" else end)
                val comment = r.col("комментарии")
                if (comment.isNotEmpty() && comment != "." && !comment.equals("автоматическая запись", true)) add(comment)
            }.joinToString(". ").ifEmpty { null }

            val hasDetails = intensity != null || meds.isNotEmpty() || medLines.isEmpty() &&
                r.col("принятые медикаменты").equals("нет", true)
            attacks += Attack(
                epochDay = date.toEpochDay(),
                timeMillis = millis,
                quick = !hasDetails,
                mode = if (intensity != null) QuestionnaireMode.EXTENDED else QuestionnaireMode.STANDARD,
                medications = meds,
                relief = relief,
                intensity = intensity,
                scaleMax = intensity?.let { 10 },
                note = note,
                locations = locations,
                painTypes = painTypes,
                symptoms = symptoms,
                triggers = triggers,
            )
        }
        return Result(attacks.sortedBy { it.timeMillis }, noPain, bad)
    }
}
