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
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.headachediary.MainActivity
import com.headachediary.data.Attack
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.RU
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JavaTextStyle

/** Виджет «Этот месяц»: дни с болью и дни с таблетками. */
class StatsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val month = YearMonth.now()
        val from = month.atDay(1).toEpochDay()
        val to = LocalDate.now().toEpochDay()
        val initial = repo.range(from, to)
        provideContent {
            val attacks by remember { repo.observeRange(from, to) }.collectAsState(initial)
            StatsContent(month, attacks)
        }
    }
}

@Composable
private fun StatsContent(month: YearMonth, attacks: List<Attack>) {
    val context = LocalContext.current
    val byDay = attacks.groupBy { it.epochDay }
    val painDays = byDay.size
    val medDays = byDay.count { (_, list) -> list.any { it.medications.isNotEmpty() } }
    val primaryText = widgetText
    val mutedText = widgetMuted
    val monthName = month.month.getDisplayName(JavaTextStyle.FULL_STANDALONE, RU)
        .replaceFirstChar { it.uppercase(RU) }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(DayNight(day = DiaryColors.WidgetLight, night = DiaryColors.WidgetDark))
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(MainActivity.statsIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(monthName, style = TextStyle(color = mutedText, fontSize = 12.sp), maxLines = 1)
        Spacer(GlanceModifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Number("$painDays", "дн. с болью", primaryText, mutedText)
            Spacer(GlanceModifier.width(16.dp))
            Number("$medDays", "дн. с таблетками", primaryText, mutedText)
        }
    }
}

@Composable
private fun Number(
    value: String,
    label: String,
    primary: androidx.glance.unit.ColorProvider,
    muted: androidx.glance.unit.ColorProvider,
) {
    Column {
        Text(value, style = TextStyle(color = primary, fontSize = 24.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(label, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
    }
}
