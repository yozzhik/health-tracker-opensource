package com.headachediary.widget

import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.*
import com.headachediary.data.comparePeriods
import com.headachediary.ui.ruPlural

class FortnightWidget : InfoWidget()

@Composable
internal fun Fortnight(card: GlanceModifier, data: WidgetData, s: WidgetSpace) {
    val end = data.today
    val pair = comparePeriods(data.entries, end.minusDays(13), end, data.firstDay)
    val days = pair.current.painDays
    val marks = fortnightMarks(data.entries, end)
    val delta = pair.painDayChange
    val tall = s.height >= 125
    val roomy = s.width >= 226
    val period = "${pair.current.from.format(shortDate)} – ${end.format(shortDate)}"
    val gap = if (tall) 6 else 4
    Column(card.padding(horizontal = s.inset.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("14 дней", if (tall) 16 else 13, Snow, true)
            Spacer(GlanceModifier.defaultWeight())
            if (roomy) Label(period, 12, Foam)
        }
        Gap(gap)
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("$days", if (tall) 27 else 20, Snow, true)
            Gap(6)
            Label(ruPlural(days, "день", "дня", "дней") + " с болью", if (tall && roomy) 15 else 12, Snow)
        }
        if (s.height >= 76) {
            Gap(gap)
            val h = (s.h - (if (tall) 121 else 65) * s.scale).coerceIn(15f, 90f)
            HistoryChart(marks, s.w - s.inset * 2, h)
        }
        if (tall) {
            Gap(gap)
            val caption = when {
                delta == null && !roomy -> "Мало данных"
                delta == null -> "Мало данных для сравнения"
                delta == 0 -> "Как за прошлые 14 дней"
                delta > 0 -> "На $delta дн. больше, чем раньше"
                else -> "На ${-delta} дн. меньше, чем раньше"
            }
            Label(caption, if (roomy) 12 else 11, Foam)
        }
    }
}

/** Высота передаёт категорию силы, полая точка означает запись без оценки. */
@Composable
private fun HistoryChart(marks: List<DayMark>, width: Float, height: Float) {
    val w = (width * 2).toInt().coerceIn(140, 1080)
    val h = (height * 2).toInt().coerceIn(24, 200)
    val graph = remember(marks, w, h) {
        artwork(w, h) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val slot = w / 14f
            val radius = minOf(slot * .32f, 14f, h * .16f)
            for ((i, mark) in marks.withIndex()) {
                val x = slot * (i + .5f)
                val bottom = h - 1f
                p.style = Paint.Style.FILL
                p.color = Color.rgb(47, 82, 79)
                drawRoundRect(x-radius, 1f, x+radius, bottom, radius, radius, p)
                p.color = when (mark) {
                    DayMark.EMPTY -> Color.rgb(126, 164, 157)
                    DayMark.UNRATED -> Color.WHITE
                    DayMark.MILD -> Color.rgb(249, 218, 120)
                    DayMark.MEDIUM -> Color.rgb(255, 164, 102)
                    DayMark.STRONG -> Color.rgb(255, 119, 124)
                }
                when (mark) {
                    DayMark.EMPTY -> drawCircle(x, bottom-radius, radius * .44f, p)
                    DayMark.UNRATED -> {
                        p.style = Paint.Style.STROKE
                        p.strokeWidth = radius * .3f
                        drawCircle(x, bottom-radius, radius * .78f, p)
                    }
                    else -> drawRoundRect(x-radius, maxOf(1f, bottom - maxOf(radius * 2, h * mark.dots / 3f)),
                        x+radius, bottom, radius, radius, p)
                }
            }
        }
    }
    val summary = marks.mapIndexedNotNull { i, mark ->
        when {
            mark == DayMark.EMPTY -> null
            i == 13 -> "Сегодня — ${mark.spoken}"
            else -> "${13-i} дн. назад — ${mark.spoken}"
        }
    }
    Image(ImageProvider(graph), if (summary.isEmpty()) "Нет записей за 14 дней" else summary.joinToString(),
        GlanceModifier.fillMaxWidth().height(height.dp))
}
