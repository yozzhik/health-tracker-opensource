package com.headachediary.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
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
    val size = LocalSize.current
    val today = LocalDate.now()
    val start = weekStart(today)
    val byDay = attacks.groupBy { it.epochDay }
    val painDays = byDay.keys.count { it in start.toEpochDay()..today.toEpochDay() }
    val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val header = size.height.value / scale >= 72f
    val cell = minOf((size.width.value - 16) / 7 - 4, size.height.value - (if (header) 46 else 25) * scale)
        .coerceIn(18f, 50f).dp

    Column(
        GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_hero_bg))
            .cornerRadius(24.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (header) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 5.dp)
                .interactive(preview, actionStartActivity(MainActivity.homeIntent(context)))) {
                WidgetLabel("Эта неделя", 12, mintInk)
                Spacer(GlanceModifier.defaultWeight())
                WidgetLabel("$painDays " + ruPlural(painDays, "день", "дня", "дней") + " с болью", 12, bold = true)
            }
            Spacer(GlanceModifier.height(4.dp))
        }
        Row(GlanceModifier.fillMaxWidth()) {
            LETTERS.forEachIndexed { index, name ->
                val date = start.plusDays(index.toLong())
                val future = date > today
                val current = date == today
                val entries = if (future) emptyList() else byDay[date.toEpochDay()].orEmpty()
                val fill = when {
                    entries.isNotEmpty() -> DiaryColors.forDay(entries)
                    current -> Color(0xFFB7F9D8)
                    future -> Color(0x0FFFFFFF)
                    else -> Color(0x26FFFFFF)
                }
                val ink = when {
                    entries.isNotEmpty() -> ColorProvider(DiaryColors.contentOn(fill))
                    current -> darkInk
                    future -> ColorProvider(Color(0x99FFFFFF))
                    else -> whiteInk
                }
                Column(GlanceModifier.defaultWeight().interactive(preview || future,
                    actionStartActivity(MainActivity.dayIntent(context, date.toEpochDay()))),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    WidgetLabel(name, 10, if (current) whiteInk else mintInk, current)
                    Spacer(GlanceModifier.height(2.dp))
                    val frame = GlanceModifier.size(cell)
                    Box(if (current) frame.background(Color.White).cornerRadius(11.dp).padding(2.dp) else frame) {
                        Box(GlanceModifier.fillMaxSize().background(fill).cornerRadius(9.dp), contentAlignment = Alignment.Center) {
                            WidgetLabel(date.dayOfMonth.toString(), if (cell.value < 26) 10 else 12, ink, current)
                        }
                    }
                }
            }
        }
    }
}
