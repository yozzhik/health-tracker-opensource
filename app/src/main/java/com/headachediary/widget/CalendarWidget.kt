package com.headachediary.widget

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.unit.ColorProvider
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
import com.headachediary.data.Attack
import com.headachediary.repository
import com.headachediary.ui.ruPlural
import com.headachediary.ui.RU
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle

/** Столбцы — дни недели от понедельника, каждая строка — одна неделя. */
class CalendarWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val from = today.withDayOfMonth(1).toEpochDay()
        val to = today.toEpochDay()
        val initial = repo.range(from, to)
        provideContent {
            val attacks by remember { repo.observeRange(from, to) }.collectAsState(initial)
            CalendarContent(LocalDate.now(), attacks.groupBy { it.epochDay })
        }
    }

}

internal class CalendarMonth(val today: LocalDate, byDay: Map<Long,List<Attack>>) {
    val first = today.withDayOfMonth(1)
    val monday = first.with(DayOfWeek.MONDAY)
    val rows = (first.dayOfWeek.value - 1 + today.lengthOfMonth() + 6) / 7
    val currentRow = ((today.toEpochDay() - monday.toEpochDay()) / 7).toInt()
    val title = today.month.getDisplayName(JavaTextStyle.FULL_STANDALONE, RU).replaceFirstChar { it.uppercase(RU) }
    val count = byDay.keys.count { it in first.toEpochDay()..today.toEpochDay() }
    val summary = "$count " + ruPlural(count, "день", "дня", "дней") + " с болью"
    fun date(index: Int) = monday.plusDays(index.toLong()).takeIf { it.month == today.month }
}

internal val calendarLabels = listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")

@Composable
internal fun CalendarContent(today: LocalDate, byDay: Map<Long, List<Attack>>, preview: Boolean = false) {
    val context = LocalContext.current
    val month = CalendarMonth(today, byDay)
    val s = space()
    val c = Surface
    val header = s.height >= 115
    val margin = if (s.w >= 240) 10 else 5
    val cellWidth = (s.w - margin * 2) / 7f
    val freeHeight = s.h - (if (header) 66 else 32) * s.scale
    val rows = (freeHeight / (31f * s.scale.coerceAtMost(1.25f))).toInt().coerceIn(1, month.rows)
    val start = calendarStart(month.currentRow, rows, month.rows)
    val cellHeight = (freeHeight / rows).coerceIn(22f, 66f)
    Column(tile(c.paper).padding(horizontal = margin.dp), verticalAlignment = Alignment.CenterVertically) {
        if (header) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp)
                .interactive(preview, actionStartActivity(MainActivity.homeIntent(context))),
                verticalAlignment = Alignment.CenterVertically) {
                Label(month.title, if (s.width > 198) 18 else 15, c.ink, true)
                Spacer(GlanceModifier.defaultWeight())
                if (s.width >= 252) {
                    Label(month.summary, 11, c.accent, true,
                        GlanceModifier.background(c.soft).cornerRadius(14.dp).padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
            Gap(8)
        }
        Row(GlanceModifier.fillMaxWidth()) {
            for ((i, label) in calendarLabels.withIndex()) {
                Label(label, if (s.width >= 200) 12 else 10, if (i == today.dayOfWeek.value - 1) c.accent else c.muted,
                    true, GlanceModifier.defaultWeight(), center = true)
            }
        }
        Gap(3)
        for (row in start until start + rows) {
            Row(GlanceModifier.fillMaxWidth()) {
                for (i in 0..6) {
                    val date = month.date(row * 7 + i)
                    val block = GlanceModifier.defaultWeight().height(cellHeight.dp)
                    if (date == null) Spacer(block) else {
                        DayCell(block, date, today, dayMark(byDay[date.toEpochDay()].orEmpty()), c,
                            minOf(cellWidth - 3, cellHeight - 3, 43f).toInt(), s.scale, preview)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DayCell(
    modifier: GlanceModifier, date: LocalDate, today: LocalDate, mark: DayMark,
    c: Surface, diameter: Int, scale: Float, preview: Boolean, label: String? = null,
) {
    val future = date > today
    val current = date == today
    val context = LocalContext.current
    val tone = when {
        future -> c.paper
        mark == DayMark.MILD -> ColorProvider(Color(0xFFFFEDB1))
        mark == DayMark.MEDIUM -> ColorProvider(Color(0xFFFFD3AF))
        mark == DayMark.STRONG -> ColorProvider(Color(0xFFFFBFBE))
        mark == DayMark.UNRATED -> ColorProvider(Color(0xFFDFD8F4))
        current -> c.accent
        else -> c.paper
    }
    val ink = when {
        future -> c.muted
        mark != DayMark.EMPTY -> Coal
        current -> c.paper
        else -> c.ink
    }
    val action = actionStartActivity(MainActivity.dayIntent(context, date.toEpochDay()))
    val description = (if (current) "Сегодня, " else "") + date.format(shortDate) + ", " + mark.spoken
    Column(modifier.interactive(preview || future, action, description),
        horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        if (label != null) {
            Label(label, if (diameter < 32) 11 else 12, if (current) c.accent else c.muted, true)
            Gap(3)
        }
        val dim = diameter.coerceIn(18, 54)
        val frame = GlanceModifier.size(dim.dp).cornerRadius((dim / 2f).dp)
        val ring = current && mark != DayMark.EMPTY
        Box(if (ring) frame.background(c.accent).padding(2.dp) else frame, contentAlignment = Alignment.Center) {
            Column(GlanceModifier.fillMaxSize().background(tone).cornerRadius((dim / 2f).dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                val marked = !future && mark != DayMark.EMPTY && dim > 25
                val font = ((dim - (if (marked) 6 else 2)) / scale * .56f).toInt().coerceIn(9, if (label == null) 15 else 17)
                Label(date.dayOfMonth.toString(), font, ink, !future && (current || marked))
                if (marked) {
                    if (mark == DayMark.UNRATED) {
                        Box(GlanceModifier.size(8.dp, 2.dp).background(ink).cornerRadius(1.dp)) {}
                    } else Row {
                        repeat(mark.dots) { index ->
                            if (index > 0) Gap(2)
                            Box(GlanceModifier.size(3.dp).background(ink).cornerRadius(2.dp)) {}
                        }
                    }
                }
            }
        }
    }
}
