package com.headachediary.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.headachediary.MainActivity
import com.headachediary.data.AppSettings
import com.headachediary.data.Attack
import com.headachediary.data.medLoad
import com.headachediary.data.thisMonth
import com.headachediary.data.thisWeek
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.ruPlural
import java.time.LocalDate

/** Сколько дней назад загружать записи для информационных виджетов. */
private const val WINDOW_DAYS = 62L

internal val widgetText = DayNight(day = Color(0xFF16201B), night = Color(0xFFE3ECE6))
internal val widgetMuted = DayNight(day = Color(0xFF43534A), night = Color(0xFFA9BAB0))
internal val widgetBackground = DayNight(day = DiaryColors.WidgetLight, night = DiaryColors.WidgetDark)

/**
 * Виджет «Таблетки»: дни с обезболивающим в этом месяце и порог.
 * Фон плавно переходит от зелёного к красному по мере приближения к порогу.
 */
class MedsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val from = today.minusDays(WINDOW_DAYS).toEpochDay()
        val to = today.plusDays(366).toEpochDay()
        val initial = repo.range(from, to)
        val initialSettings = repo.settings.current()
        provideContent {
            val attacks by remember { repo.observeRange(from, to) }.collectAsState(initial)
            val settings by remember { repo.settings.flow }.collectAsState(initialSettings)
            MedsContent(attacks, settings)
        }
    }
}

@Composable
private fun MedsContent(attacks: List<Attack>, settings: AppSettings) {
    val context = LocalContext.current
    val load = medLoad(attacks, settings.overuseDays, LocalDate.now())
    val bg = DiaryColors.forLoad(load.fraction)
    val fg = ColorProvider(DiaryColors.contentOn(bg))
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bg)
            .cornerRadius(24.dp)
            .padding(8.dp)
            .clickable(actionStartActivity(MainActivity.statsIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Таблетки", style = TextStyle(color = fg, fontSize = 11.sp, textAlign = TextAlign.Center), maxLines = 1)
        Text(
            "${load.days}",
            style = TextStyle(color = fg, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            maxLines = 1,
        )
        Text(
            if (load.exceeded) "порог ${load.limit} дн." else "из ${load.limit} дн.",
            style = TextStyle(color = fg, fontSize = 11.sp, textAlign = TextAlign.Center),
            maxLines = 1,
        )
    }
}

/**
 * Виджет «Сводка»: эта неделя, этот месяц, таблетки и сколько дней без головной боли.
 * Всё самое нужное — одним взглядом с рабочего стола.
 */
class SummaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val from = today.minusDays(WINDOW_DAYS).toEpochDay()
        val to = today.plusDays(366).toEpochDay()
        val initial = repo.range(from, to)
        val initialSettings = repo.settings.current()
        provideContent {
            val attacks by remember { repo.observeRange(from, to) }.collectAsState(initial)
            val settings by remember { repo.settings.flow }.collectAsState(initialSettings)
            SummaryContent(attacks, settings)
        }
    }
}

@Composable
private fun SummaryContent(attacks: List<Attack>, settings: AppSettings) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val week = thisWeek(attacks, today)
    val month = thisMonth(attacks, today)
    val load = medLoad(attacks, settings.overuseDays, today)
    val lastDay = attacks.filter { it.epochDay <= today.toEpochDay() }.maxOfOrNull { it.epochDay }
    val freeDays = lastDay?.let { (today.toEpochDay() - it).toInt() }
    val freeText = when {
        freeDays == null -> "Без боли больше ${WINDOW_DAYS / 30} мес."
        freeDays == 0 -> "Сегодня болела голова"
        else -> "Без боли $freeDays ${ruPlural(freeDays, "день", "дня", "дней")}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(widgetBackground)
            .cornerRadius(20.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(MainActivity.statsIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SummaryNumber("${week.painDays}", "неделя", DiaryColors.forPainDays(week.painDays * 4), GlanceModifier.defaultWeight())
            SummaryNumber("${month.painDays}", "месяц", DiaryColors.forPainDays(month.painDays), GlanceModifier.defaultWeight())
            // Кружок таблеток.
            Box(
                modifier = GlanceModifier
                    .size(46.dp)
                    .background(DiaryColors.forLoad(load.fraction))
                    .cornerRadius(23.dp),
                contentAlignment = Alignment.Center,
            ) {
                val fg = ColorProvider(DiaryColors.contentOn(DiaryColors.forLoad(load.fraction)))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${load.days}", style = TextStyle(color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Text("из ${load.limit}", style = TextStyle(color = fg, fontSize = 9.sp), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(
            "дней с болью · таблетки за месяц",
            style = TextStyle(color = widgetMuted, fontSize = 10.sp),
            maxLines = 1,
        )
        Text(
            freeText,
            style = TextStyle(color = widgetText, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryNumber(value: String, label: String, accent: Color, modifier: GlanceModifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(6.dp, 28.dp).background(accent).cornerRadius(3.dp)) {}
        Spacer(GlanceModifier.width(6.dp))
        Column {
            Text(value, style = TextStyle(color = widgetText, fontSize = 22.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(label, style = TextStyle(color = widgetMuted, fontSize = 10.sp), maxLines = 1)
        }
    }
}
