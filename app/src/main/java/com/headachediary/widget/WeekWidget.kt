package com.headachediary.widget

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import com.headachediary.MainActivity
import com.headachediary.data.Attack
import com.headachediary.repository
import com.headachediary.ui.ruPlural
import com.headachediary.data.weekStart
import java.time.LocalDate

class WeekWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val from = weekStart(today).toEpochDay()
        val to = today.toEpochDay()
        val initial = repo.range(from, to)
        provideContent {
            val attacks by remember { repo.observeRange(from, to) }.collectAsState(initial)
            WeekContent(attacks)
        }
    }
}

@Composable
internal fun WeekContent(attacks: List<Attack>, preview: Boolean = false) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val start = weekStart(today)
    val byDay = attacks.groupBy { it.epochDay }
    val n = byDay.keys.count { it in start.toEpochDay()..today.toEpochDay() }
    val s = space()
    val c = Surface
    val header = s.height >= 100
    val tall = s.height >= 143
    val dayHeight = (s.h - (if (tall) 91 else if (header) 47 else 6) * s.scale).coerceIn(35f, 100f)
    val cell = minOf((s.w - 16) / 7 - 3, dayHeight - 20 * s.scale).toInt()

    Column(tile(c.paper).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (header) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp)
                .interactive(preview, actionStartActivity(MainActivity.homeIntent(context))),
                verticalAlignment = Alignment.CenterVertically) {
                Label("Эта неделя", if (tall) 18 else 15, c.ink, true)
                Spacer(GlanceModifier.defaultWeight())
                if (s.width >= 220) Label(if (tall) "${start.format(shortDate)} – ${start.plusDays(6).format(shortDate)}"
                    else "$n дн. с болью", 12, c.muted)
            }
            Gap(if (tall) 9 else 4)
        }
        Row(GlanceModifier.fillMaxWidth()) {
            calendarLabels.forEachIndexed { index, name ->
                val date = start.plusDays(index.toLong())
                DayCell(GlanceModifier.defaultWeight().height(dayHeight.dp), date, today,
                    dayMark(byDay[date.toEpochDay()].orEmpty()), c, cell, s.scale, preview, name)
            }
        }
        if (tall) {
            Gap(7)
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 9.dp)
                .interactive(preview, actionStartActivity(MainActivity.statsIntent(context))),
                verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.BOLT, c.accent, 16)
                Gap(5)
                Label("$n " + ruPlural(n, "день", "дня", "дней") + " с болью", 14, c.accent, true)
                Spacer(GlanceModifier.defaultWeight())
                GlyphIcon(Glyph.NEXT, c.muted, 16)
            }
        }
    }
}
