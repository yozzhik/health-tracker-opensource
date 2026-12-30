package com.headachediary.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.headachediary.data.Trend
import com.headachediary.data.TrendDirection
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.RU
import com.headachediary.ui.ruPlural
import com.headachediary.ui.theme.LocalAnimationsEnabled
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("d MMM", RU)

/** Цвет и подпись вывода о тенденции. */
data class TrendVerdict(val title: String, val arrow: String, val color: Color, val detail: String)

fun trendVerdict(trend: Trend): TrendVerdict {
    fun f(v: Float) = "%.1f".format(RU, v)
    val recent = trend.recentAverage
    val prev = trend.previousAverage
    return when (trend.direction) {
        TrendDirection.DOWN -> TrendVerdict(
            title = "Реже" + (trend.percent?.let { " на ${-it}%" } ?: ""),
            arrow = "↓",
            color = DiaryColors.Good,
            detail = "${f(recent!!)} дн. в неделю против ${f(prev!!)} за предыдущие 4 недели",
        )
        TrendDirection.UP -> TrendVerdict(
            title = "Чаще" + (trend.percent?.let { " на $it%" } ?: ""),
            arrow = "↑",
            color = DiaryColors.Alert,
            detail = "${f(recent!!)} дн. в неделю против ${f(prev!!)} за предыдущие 4 недели",
        )
        TrendDirection.FLAT -> TrendVerdict(
            title = "Без изменений",
            arrow = "→",
            color = DiaryColors.Warn,
            detail = "Около ${f(recent!!)} дн. с болью в неделю",
        )
        TrendDirection.NOT_ENOUGH -> TrendVerdict(
            title = "Собираем данные",
            arrow = "…",
            color = Color(0xFF9DB3A7),
            detail = if (trend.weeksMissing > 0) {
                "До сравнения ещё ${trend.weeksMissing} ${ruPlural(trend.weeksMissing, "неделя", "недели", "недель")}"
            } else {
                "Пока мало записей для вывода"
            },
        )
    }
}

/**
 * Минималистичный график тенденции: тонкие столбики — дни с болью за каждую неделю,
 * гладкая линия с заливкой — среднее за 4 недели (это и есть «тенденция»).
 * Пунктирный столбик справа — текущая неделя, она ещё идёт.
 */
@Composable
fun TrendChart(
    trend: Trend,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    barColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val animations = LocalAnimationsEnabled.current
    val progress = remember(animations) { Animatable(if (animations) 0f else 1f) }
    LaunchedEffect(trend.weeks.size, animations) {
        if (animations) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    val weeks = trend.weeks
    val current = trend.currentWeek.painDays
    val description = "График дней с болью по неделям: " +
        weeks.joinToString { "${shortDate.format(it.start)} — ${it.painDays}" }

    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val n = weeks.size + 1 // + текущая неделя
            if (n <= 1) return@Canvas
            val maxValue = maxOf(3, (weeks.maxOfOrNull { it.painDays } ?: 0), current).toFloat()
            val slot = size.width / n
            val barW = (slot * 0.42f).coerceAtMost(14.dp.toPx())
            val top = 8.dp.toPx()
            val usable = size.height - top
            fun y(v: Float) = size.height - usable * (v / maxValue) * progress.value

            // Столбики по неделям.
            weeks.forEachIndexed { i, w ->
                val cx = slot * i + slot / 2
                val h = (usable * (w.painDays / maxValue) * progress.value).coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(cx - barW / 2, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2),
                )
            }
            // Текущая неделя — пунктир.
            run {
                val cx = slot * weeks.size + slot / 2
                val h = (usable * (current / maxValue) * progress.value).coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    color = lineColor.copy(alpha = 0.7f),
                    topLeft = Offset(cx - barW / 2, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    ),
                )
            }

            // Линия среднего — сглаженная кривая Безье.
            val pts = weeks.mapIndexedNotNull { i, w -> w.average?.let { Offset(slot * i + slot / 2, y(it)) } }
            if (pts.size >= 2) {
                val line = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (k in 1 until pts.size) {
                        val p0 = pts[k - 1]
                        val p1 = pts[k]
                        val mx = (p0.x + p1.x) / 2
                        cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
                    }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(pts.last().x, size.height)
                    lineTo(pts.first().x, size.height)
                    close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.35f), Color.Transparent)))
                drawPath(line, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                val last = pts.last()
                drawCircle(lineColor.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = last)
                drawCircle(lineColor, radius = 4.dp.toPx(), center = last)
            }
        }
        if (weeks.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(shortDate.format(weeks.first().start), style = MaterialTheme.typography.labelSmall, color = labelColor)
                Spacer(Modifier.weight(1f))
                Text("эта неделя", style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}

/** Легенда графика тенденции — одной строкой. */
@Composable
fun TrendLegend(lineColor: Color = MaterialTheme.colorScheme.primary, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.width(14.dp).height(8.dp)) {
            drawLine(lineColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), StrokeCap.Round)
        }
        Text("среднее за 4 недели", style = MaterialTheme.typography.labelSmall, color = color)
        Spacer(Modifier.width(6.dp))
        Canvas(Modifier.width(6.dp).height(10.dp)) {
            drawRoundRect(color.copy(alpha = 0.35f), cornerRadius = CornerRadius(3.dp.toPx()))
        }
        Text("дни с болью за неделю", style = MaterialTheme.typography.labelSmall, color = color)
    }
}
