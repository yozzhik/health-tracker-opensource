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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.headachediary.MainActivity
import com.headachediary.R
import com.headachediary.data.Attack
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.RU
import com.headachediary.ui.ruPlural
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import kotlin.math.floor
import kotlin.math.min

/** Столбцы — дни недели от понедельника, каждая строка — одна неделя. */
class CalendarWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now()
        val from = today.withDayOfMonth(1).toEpochDay()
        val to = today.plusDays(1).toEpochDay()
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
    val size = LocalSize.current
    val narrow = size.width.value < 210f
    val pad = if (narrow) 6f else 12f
    val width = ((size.width.value - 2 * pad - 2) / 7).coerceAtLeast(1f)
    val available = (size.height.value - 2 * pad - 48).coerceAtLeast(1f)
    val rows = floor(available / width.coerceIn(23f, 30f)).toInt().coerceIn(1, month.rows)
    val start = (month.currentRow - rows + 1).coerceAtLeast(0)
    val height = min(available / rows, width * 1.22f)
    val font = (min(width,height) * 0.39f).coerceIn(9f,16f).sp
    val white = ColorProvider(Color.White)
    val dim = ColorProvider(Color(0xFFB7F9D8))
    val showCount = size.width.value / context.resources.configuration.fontScale >= 235f
    Column(
        GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_hero_bg))
            .cornerRadius(26.dp).padding(pad.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth().height(26.dp)
            .interactive(preview, actionStartActivity(MainActivity.homeIntent(context))),
            verticalAlignment = Alignment.CenterVertically) {
            Text(month.title, modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = white, fontSize = if (narrow) 13.sp else 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            if (showCount) Text(month.summary, modifier = GlanceModifier.background(Color(0x24000000)).cornerRadius(12.dp).padding(horizontal = 8.dp, vertical = 3.dp), style = TextStyle(color = dim, fontSize = 12.sp), maxLines = 1)
        }
        Row {
            for ((i,label) in calendarLabels.withIndex()) {
                Box(GlanceModifier.size(width.dp,20.dp),contentAlignment = Alignment.Center) {
                    Text(label, style = TextStyle(color = if (i+1 == today.dayOfWeek.value) white else dim,
                        fontSize = if (narrow) 9.sp else 11.sp), maxLines = 1)
                }
            }
        }
        for (row in start until start + rows) {
            Row {
                for (i in 0..6) {
                    val date = month.date(row*7+i)
                    val current = date == today
                    val future = date?.isAfter(today) == true
                    val entries = if (date == null || future) emptyList() else byDay[date.toEpochDay()].orEmpty()
                    val fill = when {
                        entries.isNotEmpty() -> DiaryColors.forDay(entries)
                        future -> Color(0x0FFFFFFF)
                        current -> Color(0xFF226648)
                        else -> Color(0x26FFFFFF)
                    }
                    val frame = GlanceModifier.size(width.dp,height.dp)
                    Box(frame, contentAlignment = Alignment.Center) {
                        if (date != null) {
                            val gap = if (narrow) 1f else 2f
                            val tile = GlanceModifier.size((width-2*gap).coerceAtLeast(1f).dp,(height-2*gap).coerceAtLeast(1f).dp)
                            val clickable = if (future) tile else tile.interactive(preview, actionStartActivity(MainActivity.dayIntent(context,date.toEpochDay())))
                            Box(if (current) clickable.background(Color.White).cornerRadius(11.dp).padding(2.dp) else clickable) {
                                Box(GlanceModifier.fillMaxSize().background(fill).cornerRadius(9.dp), contentAlignment = Alignment.Center) {
                                    val ink = when {
                                        entries.isNotEmpty() -> ColorProvider(DiaryColors.contentOn(fill))
                                        future -> ColorProvider(Color(0x99FFFFFF))
                                        else -> white
                                    }
                                    Text(date.dayOfMonth.toString(),style = TextStyle(color = ink, fontSize = font,
                                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center),maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
