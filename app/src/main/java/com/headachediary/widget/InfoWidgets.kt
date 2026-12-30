package com.headachediary.widget

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import com.headachediary.MainActivity
import com.headachediary.data.*
import com.headachediary.repository
import com.headachediary.ui.RU
import com.headachediary.ui.formatTime
import com.headachediary.ui.ruPlural
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

internal data class WidgetData(
    val today: LocalDate,
    val entries: List<Attack>,
    val settings: AppSettings,
    val latest: Attack? = null,
    val firstDay: Long? = null,
)

class TodayWidget : InfoWidget()
class LastEntryWidget : InfoWidget()
class SummaryWidget : InfoWidget()
class MedsWidget : InfoWidget()

sealed class InfoWidget : GlanceAppWidget() {
    final override val sizeMode = SizeMode.Exact

    final override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val end = today.toEpochDay()
        val start = when (this) {
            is LastEntryWidget, is TodayWidget -> end
            is FortnightWidget -> end - 27
            else -> today.withDayOfMonth(1).toEpochDay().let {
                if (this is SummaryWidget) minOf(it, weekStart(today).toEpochDay()) else it
            }
        }
        // Room оповещает об изменении таблицы и при исправлении старых записей.
        val updates = combine(repo.observeRange(start, end), repo.settings.flow) { entries, settings ->
            WidgetData(today, entries, settings,
                latest = if (this is LastEntryWidget || this is SummaryWidget) repo.latestEntry(end) else null,
                firstDay = if (this is FortnightWidget) repo.firstDay() else null,
            )
        }
        val initial = updates.first()
        provideContent {
            val data by remember { updates }.collectAsState(initial)
            Content(data, preview = false)
        }
    }

    @Composable
    internal fun Content(data: WidgetData, preview: Boolean) {
        val context = LocalContext.current
        val today = data.today
        val intent = when (this) {
            is TodayWidget -> MainActivity.dayIntent(context, today.toEpochDay())
            is LastEntryWidget -> data.latest?.let { MainActivity.dayIntent(context, it.epochDay) }
                ?: MainActivity.questionnaireIntent(context)
            else -> MainActivity.statsIntent(context)
        }
        val colors = Surface
        val background = when (this) {
            is TodayWidget -> colors.today
            is FortnightWidget -> Pine
            is MedsWidget -> colors.medicine
            else -> colors.paper
        }
        val card = tile(background).interactive(preview, actionStartActivity(intent))
        val s = space()
        when (this) {
            is TodayWidget -> Today(card, data, colors, s)
            is LastEntryWidget -> LastEntry(card, data, colors, s)
            is FortnightWidget -> Fortnight(card, data, s)
            is MedsWidget -> Medication(card, data, colors, s)
            is StatsWidget -> MonthCount(card, data, colors, s)
            is SummaryWidget -> Summary(card, data, colors, s)
        }
    }
}

internal val shortDate = DateTimeFormatter.ofPattern("d MMM", RU)
private val fullDate = DateTimeFormatter.ofPattern("dd.MM.yy", RU)

private fun LocalDate.monthName() = format(DateTimeFormatter.ofPattern("LLLL", RU)).replaceFirstChar { it.uppercase(RU) }

@Composable
private fun Today(card: GlanceModifier, data: WidgetData, c: Surface, s: WidgetSpace) {
    val day = countRange(data.entries, data.today, data.today)
    val n = day.attacks
    val empty = n == 0
    val action = when {
        empty -> "Запись"
        s.width < 142 || n >= 10 -> "Записей  $n"
        else -> "$n " + ruPlural(n, "запись", "записи", "записей")
    }
    val roomy = s.width >= 166 && s.height >= 65
    val tall = s.height >= 112
    Row(card.padding(horizontal = s.inset.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            if (tall) {
                GlyphIcon(Glyph.CALENDAR, c.accent, 24)
                Gap(8)
            }
            if (s.height >= 43) Label(if (s.width >= 198) "Сегодня, ${data.today.format(shortDate)}" else "Сегодня",
                if (roomy) 14 else 12, c.accent)
            Gap(if (tall) 5 else 2)
            Label(if (s.width < 124 && !empty) "$n зап." else action, if (roomy) 18 else if (empty || s.width >= 140) 15 else 13,
                c.ink, bold = true)
            if (tall && !empty) Label("Приёмов  ${day.intakes}", 12, c.muted)
        }
        if (s.width >= 106 && s.height >= 37) {
            RoundIcon(if (empty) Glyph.ADD else Glyph.NEXT, if (roomy) 36 else 28, c.accent, c.paper)
        }
    }
}

@Composable
private fun LastEntry(card: GlanceModifier, data: WidgetData, c: Surface, s: WidgetSpace) {
    val last = data.latest
    val tall = s.height >= 120
    val label = if (s.width >= 182) "Последняя запись" else if (last == null) "Нет записей" else "Последняя"
    if (last == null) {
        Row(card.padding(horizontal = s.inset.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Glyph.ADD, if (s.width < 155) 32 else 40, c.soft, c.accent)
            Gap(10)
            Column {
                if (s.height >= 52) Label(label, 12, c.muted)
                Label(if (tall || s.width > 242) "Добавить запись" else "Добавить", 15, c.ink, true, lines = if (tall) 2 else 1)
            }
        }
        return
    }
    val date = LocalDate.ofEpochDay(last.epochDay)
    val stamp = when (date) {
        data.today -> "Сегодня"
        data.today.minusDays(1) -> "Вчера"
        else -> date.format(fullDate)
    }
    val rating = last.severity
    val size = minOf(s.h - 18, s.w * .36f, if (tall) 88f else 66f).toInt()
    val dial = size / s.scale >= 44 && s.width >= 143
    Column(card.padding(horizontal = s.inset.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tall) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.CLOCK, c.accent, 18)
                Gap(6)
                Label(label, 14, c.ink, true)
            }
            Gap(12)
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                if (!tall && s.height >= 70) Label(label, 12, c.muted)
                Label(formatTime(last.timeMillis), when {
                    tall && s.width >= 175 -> 32
                    s.height >= 58 -> 24
                    else -> 17
                }, c.ink, true)
                if (s.height >= 42) Label(stamp, 13, c.muted)
            }
            if (dial) {
                val accent = when {
                    rating == null -> Color.Gray
                    rating <= .4f -> Color(0xFFD39B19)
                    rating <= .7f -> Color(0xFFE58137)
                    else -> Color(0xFFDA5455)
                }
                Dial(size, rating, accent, Color(0x44829A91)) {
                    if (rating != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (size / s.scale >= 73) Label("Сила", 11, c.muted)
                            Label("${last.intensity}/${last.scaleMax}", if (size / s.scale >= 62) 15 else 11, c.ink, true)
                        }
                    } else Label("—", 18, c.muted)
                }
            } else if (rating != null && s.width >= 105) Label("${last.intensity}/${last.scaleMax}", 13, c.accent, true)
        }
        if (tall && rating == null && s.height >= 146) Label("Без оценки", 12, c.muted)
    }
}

@Composable
private fun Medication(card: GlanceModifier, data: WidgetData, c: Surface, s: WidgetSpace) {
    val load = medLoad(data.entries, data.settings.overuseDays, data.today)
    val size = minOf(s.w - 8, s.h - 8, 100f).toInt().coerceAtLeast(26)
    val accent = when {
        load.exceeded -> Color(0xFFDB5554)
        load.close -> Color(0xFFD88B24)
        else -> Color(0xFF897BCD)
    }
    Row(card, verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        val wide = s.width >= 154 && s.w - size >= 103 * s.scale
        Dial(size, load.fraction, accent, Color(0x38766CAF)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val room = size / s.scale
                if (room >= 39) GlyphIcon(Glyph.PILL, c.ink, if (room >= 60) 18 else 12)
                Label("${load.days}/${load.limit}", when {
                    room >= 68 -> 18
                    room >= 52 -> 13
                    else -> 10
                }, c.ink, true)
                if (room >= 79) Label("дней", 11, c.muted)
            }
        }
        if (wide) {
            Gap(10)
            Column {
                Label("Таблетки", 14, c.ink, true)
                Label("Дней за месяц", 12, c.muted)
                if (s.height >= 101 && load.exceeded) Label("Порог достигнут", 11, c.ink)
            }
        }
    }
}

@Composable
private fun MonthCount(card: GlanceModifier, data: WidgetData, c: Surface, s: WidgetSpace) {
    val month = thisMonth(data.entries, data.today)
    val tall = s.height >= 100
    val tiny = s.height < 50 || s.width < 98
    Column(card.padding(horizontal = s.inset.dp), verticalAlignment = Alignment.CenterVertically) {
        if (s.height >= 77) {
            Label(data.today.monthName(), if (tall) 16 else 12, c.accent, true)
            if (tall) Gap(6)
        }
        listOf(Glyph.BOLT to month.painDays, Glyph.PILL to month.medDays).forEach { (icon, value) ->
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(icon, c.accent, if (s.width < 117) 13 else 17)
                Gap(5)
                if (!tiny) Label(if (icon == Glyph.BOLT) "Боль" else "Таблетки", if (s.width < 117) 10 else if (tall) 14 else 12, c.muted)
                Spacer(GlanceModifier.defaultWeight())
                Label(if (s.width >= 169) "$value дн." else "$value", if (tiny) 12 else if (tall) 18 else 14, c.ink, true)
            }
        }
    }
}

@Composable
private fun Summary(card: GlanceModifier, data: WidgetData, c: Surface, s: WidgetSpace) {
    val week = thisWeek(data.entries, data.today)
    val month = thisMonth(data.entries, data.today)
    val compact = s.height < 108
    val full = s.height >= 161
    Column(card.padding(horizontal = s.inset.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.CALENDAR, c.accent, 17)
                Gap(7)
                Label("Дни с болью", 15, c.ink, true)
            }
            Gap(if (full) 11 else 5)
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            for ((title, n) in listOf("Неделя" to week.painDays, "Месяц" to month.painDays)) {
                Column(GlanceModifier.defaultWeight()) {
                    Label(if (compact && s.width > 210) "Боль · $title" else title, if (compact) 11 else 13, c.muted)
                    Label("$n " + ruPlural(n,"день","дня","дней"), if (s.width < 170 || compact) 14 else if (full) 21 else 18, c.ink, true)
                }
            }
        }
        if (s.height >= 62) {
            Gap(if (full) 9 else 4)
            Row(GlanceModifier.fillMaxWidth().background(c.soft).cornerRadius(12.dp)
                .padding(horizontal = 8.dp, vertical = if (full) 7.dp else 3.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.PILL, c.accent, 14)
                Gap(5)
                Label(if (s.width >= 249) "Таблетки за месяц" else "Таблетки", 12, c.accent, modifier = GlanceModifier.defaultWeight())
                Label("${month.medDays}/${data.settings.overuseDays}", 13, c.accent, true)
            }
        }
        if (full && s.width >= 175) {
            Gap(8)
            Label(data.latest?.let { "Последняя  ·  ${LocalDate.ofEpochDay(it.epochDay).format(fullDate)}" } ?: "Записей пока нет", 12, c.muted)
        }
    }
}
