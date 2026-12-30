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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import com.headachediary.R
import com.headachediary.data.Attack
import com.headachediary.data.weekStart
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.ruPlural
import java.time.LocalDate

private val LETTERS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

/** Виджет «Неделя»: 7 квадратов пн–вс на зелёном градиенте, закрашены дни с болью. */
class WeekWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val from = weekStart(today).minusDays(7).toEpochDay()
        val to = today.plusDays(14).toEpochDay()
        val initial = repo.range(from, to)
        provideContent {
            val attacks by remember { repo.observeRange(from, to) }.collectAsState(initial)
            WeekContent(attacks)
        }
    }
}

@Composable
private fun WeekContent(attacks: List<Attack>) {
    val context = LocalContext.current
    val size = LocalSize.current
    val today = LocalDate.now()
    val start = weekStart(today)
    val byDay = attacks.groupBy { it.epochDay }
    val days = (0..6).map { start.plusDays(it.toLong()) }
    val painDays = days.count { byDay.containsKey(it.toEpochDay()) }
    val white = ColorProvider(Color.White)
    val dim = ColorProvider(Color(0xB3FFFFFF))
    val gap = 5.dp
    val horizontal = 14.dp
    // Квадраты: ширина делится на 7, но не выше, чем позволяет высота виджета.
    val byWidth = (size.width - horizontal * 2 - gap * 6) / 7
    val byHeight = size.height - 64.dp
    val cell = minOf(byWidth, byHeight).coerceAtLeast(18.dp)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_hero_bg))
            .cornerRadius(26.dp)
            .padding(horizontal = horizontal, vertical = 10.dp)
            .clickable(actionStartActivity(MainActivity.homeIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Эта неделя", style = TextStyle(color = dim, fontSize = 12.sp), modifier = GlanceModifier.defaultWeight())
            Text(
                "$painDays " + ruPlural(painDays, "день", "дня", "дней") + " с болью",
                style = TextStyle(color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            days.forEachIndexed { i, date ->
                if (i > 0) Spacer(GlanceModifier.width(gap))
                val list = byDay[date.toEpochDay()].orEmpty()
                val isToday = date == today
                val future = date.isAfter(today)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        LETTERS[i],
                        style = TextStyle(color = if (isToday) white else dim, fontSize = 10.sp, textAlign = TextAlign.Center),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(3.dp))
                    val fill = when {
                        list.isNotEmpty() -> DiaryColors.forDay(list)
                        future -> Color(0x0FFFFFFF)
                        isToday -> Color(0x4DFFFFFF)
                        else -> Color(0x26FFFFFF)
                    }
                    Box(
                        GlanceModifier
                            .size(cell)
                            .background(fill)
                            .cornerRadius(10.dp)
                            .clickable(actionStartActivity(MainActivity.dayIntent(context, date.toEpochDay()))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${date.dayOfMonth}",
                            style = TextStyle(
                                color = if (list.isNotEmpty()) ColorProvider(DiaryColors.contentOn(fill)) else if (future) ColorProvider(Color(0x66FFFFFF)) else white,
                                fontSize = 12.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
