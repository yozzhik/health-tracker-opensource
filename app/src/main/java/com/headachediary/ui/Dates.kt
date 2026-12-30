package com.headachediary.ui

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val RU: Locale = Locale.forLanguageTag("ru")

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val fullDateFormat = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", RU)
private val shortDateFormat = DateTimeFormatter.ofPattern("d MMMM", RU)

fun Long.toLocalDate(): LocalDate = LocalDate.ofEpochDay(this)

fun millisToLocalTime(millis: Long): LocalTime =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()

fun toMillis(date: LocalDate, time: LocalTime): Long =
    date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun formatTime(millis: Long): String = timeFormat.format(millisToLocalTime(millis))
fun formatTime(time: LocalTime): String = timeFormat.format(time)
fun formatFullDate(date: LocalDate): String = fullDateFormat.format(date)
fun formatShortDate(date: LocalDate): String = shortDateFormat.format(date)

fun monthTitle(month: YearMonth): String =
    month.month.getDisplayName(TextStyle.FULL_STANDALONE, RU)
        .replaceFirstChar { it.uppercase(RU) } + " " + month.year

private val headerDateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)

/** «Суббота, 7 ноября». */
fun formatHeaderDate(date: LocalDate): String =
    headerDateFormat.format(date).replaceFirstChar { it.uppercase(RU) }

/** Склонение: 1 день, 2 дня, 5 дней. */
fun ruPlural(n: Int, one: String, few: String, many: String): String {
    val mod100 = n % 100
    val mod10 = n % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

/** «только что», «15 минут назад», «2 часа назад», «3 дня назад». */
fun formatAgo(millis: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = ((now - millis) / 60_000).toInt().coerceAtLeast(0)
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> "только что"
        minutes < 60 -> "$minutes ${ruPlural(minutes, "минуту", "минуты", "минут")} назад"
        hours < 24 -> "$hours ${ruPlural(hours, "час", "часа", "часов")} назад"
        else -> "$days ${ruPlural(days, "день", "дня", "дней")} назад"
    }
}
