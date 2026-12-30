package com.headachediary.widget

import androidx.compose.runtime.Composable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.headachediary.R

internal enum class Category(val label: String) {
    ALL("Все"), NEW("Новые"), RECORD("Запись"), CALENDAR("Календарь"), STATS("Сводки")
}

internal enum class WidgetKind(
    val title: Int, val description: Int, val category: Category,
    val columns: Int, val rows: Int, val widget: GlanceAppWidget,
    val receiver: Class<out GlanceAppWidgetReceiver>, val isNew: Boolean = false,
) {
    QUICK(R.string.widget_quick, R.string.widget_quick_desc, Category.RECORD, 4, 2, QuickGbWidget(), QuickGbWidgetReceiver::class.java),
    WEEK(R.string.widget_week, R.string.widget_week_desc, Category.CALENDAR, 4, 1, WeekWidget(), WeekWidgetReceiver::class.java),
    TODAY(R.string.widget_today, R.string.widget_today_desc, Category.RECORD, 2, 1, TodayWidget(), TodayWidgetReceiver::class.java, true),
    LAST(R.string.widget_last, R.string.widget_last_desc, Category.RECORD, 3, 1, LastEntryWidget(), LastEntryWidgetReceiver::class.java, true),
    FORTNIGHT(R.string.widget_fortnight, R.string.widget_fortnight_desc, Category.STATS, 4, 2, FortnightWidget(), FortnightWidgetReceiver::class.java, true),
    PAIN(R.string.widget_pain, R.string.widget_pain_desc, Category.RECORD, 2, 2, PainButtonWidget(), PainButtonWidgetReceiver::class.java),
    SUMMARY(R.string.widget_summary, R.string.widget_summary_desc, Category.STATS, 3, 2, SummaryWidget(), SummaryWidgetReceiver::class.java),
    CALENDAR(R.string.widget_calendar, R.string.widget_calendar_desc, Category.CALENDAR, 4, 4, CalendarWidget(), CalendarWidgetReceiver::class.java),
    MONTH(R.string.widget_stats, R.string.widget_stats_desc, Category.STATS, 2, 1, StatsWidget(), StatsWidgetReceiver::class.java),
    MEDS(R.string.widget_meds, R.string.widget_meds_desc, Category.STATS, 1, 1, MedsWidget(), MedsWidgetReceiver::class.java);

    @Composable
    fun Preview(data: WidgetData) {
        when (widget) {
            is InfoWidget -> widget.Content(data, preview = true)
            is WeekWidget -> WeekContent(data.entries, preview = true)
            is CalendarWidget -> CalendarContent(data.today, data.entries.groupBy { it.epochDay }, preview = true)
            is QuickGbWidget -> QuickContent(data.entries.count { it.epochDay == data.today.toEpochDay() }, false, preview = true)
            is PainButtonWidget -> PainContent(null, null, preview = true)
        }
    }
}
