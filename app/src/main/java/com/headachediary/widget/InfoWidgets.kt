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
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.headachediary.MainActivity
import com.headachediary.R
import com.headachediary.data.*
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.RU
import com.headachediary.ui.formatTime
import com.headachediary.ui.ruPlural
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Предпросмотры используют ту же разметку, но в них нет ни одного действия. */
internal fun GlanceModifier.interactive(preview: Boolean, action: Action) =
    if (preview) this else clickable(action)

internal val whiteInk = ColorProvider(Color.White)
internal val mintInk = ColorProvider(Color(0xFFB7F9D8))
internal val darkInk = ColorProvider(Color(0xFF102E23))

@Composable
internal fun WidgetLabel(
    value: String, size: Int, ink: ColorProvider = whiteInk, bold: Boolean = false,
    modifier: GlanceModifier = GlanceModifier, lines: Int = 1,
) {
    Text(value, modifier, style = TextStyle(
        color = ink, fontSize = size.sp, textAlign = TextAlign.Center,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
    ), maxLines = lines)
}

internal data class WidgetData(
    val today: LocalDate,
    val entries: List<Attack>,
    val settings: AppSettings,
    val latest: Attack? = null,
    val firstDay: Long? = null,
)

class TodayWidget : InfoWidget()
class LastEntryWidget : InfoWidget()
class FortnightWidget : InfoWidget()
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
        val size = LocalSize.current
        val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val width = size.width.value / scale
        val height = size.height.value / scale
        val compact = height < 77
        val intent = when (this) {
            is TodayWidget -> MainActivity.dayIntent(context, today.toEpochDay())
            is LastEntryWidget -> data.latest?.let { MainActivity.dayIntent(context, it.epochDay) }
                ?: MainActivity.questionnaireIntent(context)
            else -> MainActivity.statsIntent(context)
        }
        val background = when (this) {
            is TodayWidget -> R.drawable.widget_mint_bg
            is LastEntryWidget, is MedsWidget -> R.drawable.widget_night_bg
            else -> R.drawable.widget_hero_bg
        }
        val card = GlanceModifier.fillMaxSize().background(ImageProvider(background))
            .cornerRadius(24.dp).interactive(preview, actionStartActivity(intent))
            .padding(horizontal = if (width >= 180) 13.dp else 4.dp, vertical = if (compact) 2.dp else 7.dp)
        Column(card, verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            when (this@InfoWidget) {
                is TodayWidget -> {
                    val day = countRange(data.entries, today, today)
                    val title = if (width > 142) "Сегодня  ·  ${today.format(shortDate)}" else "Сегодня"
                    val muted = ColorProvider(Color(0xFF255B43))
                    if (height >= 50) WidgetLabel(title, 12, muted)
                    val count = day.attacks
                    WidgetLabel(if (count == 0) "Нет записей" else "$count " + ruPlural(count, "запись", "записи", "записей"),
                        if (width >= 120 && !compact) 19 else 14, darkInk, bold = true)
                    if (height >= 77) WidgetLabel(
                        if (count == 0) "+  Добавить" else "Приёмов  ·  ${day.intakes}", 12, muted)
                }
                is LastEntryWidget -> {
                    val entry = data.latest
                    val tall = height >= 120 && width >= 150
                    if (height >= 52) WidgetLabel(if (width > 124) "Последняя запись" else "Последняя", 12, mintInk)
                    if (entry == null) {
                        if (tall) WidgetLabel("Записей пока нет", 17, bold = true)
                        WidgetLabel("+  Добавить", 14, mintInk, true)
                    } else {
                        val date = LocalDate.ofEpochDay(entry.epochDay)
                        val stamp = if (date == today) "Сегодня" else date.format(fullDate)
                        val time = formatTime(entry.timeMillis)
                        if (tall) {
                            WidgetLabel(time, 29, bold = true)
                            WidgetLabel(stamp, 13, mintInk)
                            Spacer(GlanceModifier.height(8.dp))
                        } else {
                            WidgetLabel(if (width >= 119) "$stamp  ·  $time" else stamp, if (width > 185) 18 else 14, bold = true)
                        }
                        if (!compact) {
                            val rating = if (entry.severity == null) "Без оценки" else "Сила  ${entry.intensity} / ${entry.scaleMax}"
                            val accent = entry.severity?.let { DiaryColors.forSeverity(it) } ?: Color(0xFFB7F9D8)
                            WidgetLabel(rating, 11, darkInk, true, GlanceModifier.background(accent).cornerRadius(12.dp)
                                .padding(horizontal = 10.dp, vertical = if (tall) 4.dp else 2.dp))
                        }
                    }
                }
                is FortnightWidget -> Fortnight(data, width, height)
                is MedsWidget -> {
                    val load = medLoad(data.entries, data.settings.overuseDays, today)
                    val color = DiaryColors.forLoad(load.fraction)
                    if (height >= 48) WidgetLabel(if (width < 62) "Табл." else "Таблетки", 10, mintInk)
                    WidgetLabel("${load.days}/${load.limit}", if (width >= 65 && !compact) 21 else if (width >= 54) 16 else 12, bold = true)
                    if (height >= 80) WidgetLabel("дней", 10, mintInk)
                    if (height >= 39 && load.days > 0) {
                        Spacer(GlanceModifier.height(3.dp))
                        Box(GlanceModifier.size((size.width.value * .62f).dp, 5.dp).background(Color(0x40FFFFFF)).cornerRadius(3.dp)) {
                            Box(GlanceModifier.size((size.width.value * .62f * load.fraction.coerceIn(.08f,1f)).dp, 5.dp)
                                .background(color).cornerRadius(3.dp)) {}
                        }
                    }
                }
                is StatsWidget, is SummaryWidget -> {
                    val summary = this@InfoWidget is SummaryWidget
                    val month = thisMonth(data.entries, today)
                    if (height >= 89 || !summary && height >= 77) WidgetLabel(if (summary) "Дни с болью  ·  Таблетки" else
                        today.format(DateTimeFormatter.ofPattern("LLLL", RU)).replaceFirstChar { it.uppercase(RU) }, 12, mintInk)
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (summary) Metric(thisWeek(data.entries, today).painDays.toString(), "Неделя", compact, GlanceModifier.defaultWeight())
                        Metric(month.painDays.toString(), if (summary) "Месяц" else "Боль", compact, GlanceModifier.defaultWeight())
                        val meds = if (summary) "${month.medDays}/${data.settings.overuseDays}" else month.medDays.toString()
                        Metric(meds, if (width < 150) "Табл." else "Таблетки", compact, GlanceModifier.defaultWeight())
                    }
                    if (summary && height >= 113) {
                        Spacer(GlanceModifier.height(5.dp))
                        WidgetLabel(data.latest?.let { "Последняя запись  ·  ${LocalDate.ofEpochDay(it.epochDay).format(fullDate)}" }
                            ?: "Записей пока нет", 11, mintInk)
                    }
                }
            }
        }
    }
}

private val shortDate = DateTimeFormatter.ofPattern("d MMM", RU)
private val fullDate = DateTimeFormatter.ofPattern("dd.MM.yy", RU)

@Composable
private fun Metric(value: String, name: String, compact: Boolean, modifier: GlanceModifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        WidgetLabel(value, if (compact) 16 else 23, bold = true)
        WidgetLabel(name, if (compact) 10 else 11, mintInk)
    }
}

@Composable
private fun Fortnight(data: WidgetData, width: Float, height: Float) {
    val end = data.today
    val pair = comparePeriods(data.entries, end.minusDays(13), end, data.firstDay)
    val days = pair.current.painDays
    val byDay = data.entries.groupBy { it.epochDay }
    val delta = pair.painDayChange
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        WidgetLabel("14 дней", if (height >= 133) 16 else 13, mintInk, bold = true)
        Spacer(GlanceModifier.defaultWeight())
        WidgetLabel(if (width >= 195) "$days " + ruPlural(days, "день", "дня", "дней") + " с болью" else "$days / 14", if (height >= 133 && width >= 235) 18 else 15, bold = true)
    }
    if (height >= 73) {
        Spacer(GlanceModifier.height(8.dp))
        // В одной строке RemoteViews помещается не больше десяти непосредственных дочерних элементов.
        Row(GlanceModifier.fillMaxWidth()) {
            for (week in 0..1) {
                Row(GlanceModifier.defaultWeight().padding(horizontal = 2.dp)) {
                    for (i in 0..6) {
                        val date = end.minusDays(13L - 7 * week - i)
                        val records = byDay[date.toEpochDay()].orEmpty()
                        val fill = if (records.isEmpty()) Color(0x33FFFFFF) else DiaryColors.forDay(records)
                        Box(GlanceModifier.defaultWeight().height(if (height >= 133) 35.dp else if (height >= 105) 26.dp else 13.dp).padding(horizontal = 1.dp)) {
                            Box(GlanceModifier.fillMaxSize().background(fill).cornerRadius(5.dp), contentAlignment = Alignment.Center) {
                                if (height >= 105 && width >= 270) WidgetLabel(date.dayOfMonth.toString(), 10,
                                    if (records.isEmpty()) whiteInk else ColorProvider(DiaryColors.contentOn(fill)))
                            }
                        }
                    }
                }
            }
        }
    }
    if (height >= 88 && width >= 175) {
        Spacer(GlanceModifier.height(7.dp))
        WidgetLabel(when {
            delta == null -> "Мало данных для сравнения"
            delta == 0 -> "Как за предыдущие 14 дней"
            else -> (if (delta > 0) "+$delta" else "$delta") + " дн. к предыдущим 14 дням"
        }, 12, mintInk)
    }
}
