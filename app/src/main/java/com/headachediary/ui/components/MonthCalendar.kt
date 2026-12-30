package com.headachediary.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.headachediary.data.Attack
import com.headachediary.data.monthCalendarSummary
import com.headachediary.data.severity
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.monthTitle
import com.headachediary.ui.ruPlural
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

private val WEEKDAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

/**
 * Месячный календарь головных болей: закрашенные квадраты — цвет максимальной силы боли за день,
 * полоска внизу клетки — уровень этой силы, «×N» в углу — число приступов.
 * Пустой день серый (нет записи ≠ нет боли).
 */
@Composable
fun MonthCalendar(
    month: YearMonth,
    byDay: Map<Long, List<Attack>>,
    selectedDay: Long?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Календарь",
    showSummary: Boolean = true,
) {
    val today = LocalDate.now()
    val canGoNext = month < YearMonth.from(today)

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onPrev) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Предыдущий месяц")
            }
            Text(
                monthTitle(month),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            IconButton(onClick = onNext, enabled = canGoNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующий месяц")
            }
        }
        if (showSummary) {
            val summary = remember(byDay, month, today) {
                val days = (1..month.lengthOfMonth()).flatMap { byDay[month.atDay(it).toEpochDay()].orEmpty() }
                monthCalendarSummary(days, month, today)
            }
            val avg = summary.averageSeverity?.let { " · средняя сила ${(it * 100).roundToInt()}%" }.orEmpty()
            Text(
                "${summary.painDays} ${ruPlural(summary.painDays, "день", "дня", "дней")} с болью · " +
                    "${summary.attacks} ${ruPlural(summary.attacks, "приступ", "приступа", "приступов")}$avg",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Row {
            WEEKDAYS.forEach {
                Text(
                    it,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val offset = month.atDay(1).dayOfWeek.value - 1
        val daysInMonth = month.lengthOfMonth()
        val rows = (offset + daysInMonth + 6) / 7
        for (row in 0 until rows) {
            Row {
                for (col in 0 until 7) {
                    val dayNumber = row * 7 + col - offset + 1
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.94f)
                            .padding(2.5.dp)
                    ) {
                        if (dayNumber in 1..daysInMonth) {
                            val date = month.atDay(dayNumber)
                            DayCell(
                                date = date,
                                attacks = byDay[date.toEpochDay()].orEmpty(),
                                isToday = date == today,
                                selected = date.toEpochDay() == selectedDay,
                                enabled = !date.isAfter(today),
                                onClick = { onDayClick(date.toEpochDay()) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Закрашенный квадрат дня: цвет — максимальная сила боли, полоска — её уровень, «×N» — число приступов. */
@Composable
private fun DayCell(
    date: LocalDate,
    attacks: List<Attack>,
    isToday: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val filled = attacks.isNotEmpty()
    val background = when {
        filled -> DiaryColors.forDay(attacks)
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        filled -> DiaryColors.contentOn(background)
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val severity = attacks.mapNotNull { it.severity }.maxOrNull()
    val description = buildString {
        append("${date.dayOfMonth} ${date.month.getDisplayName(java.time.format.TextStyle.FULL, com.headachediary.ui.RU)}")
        when {
            !filled -> append(", нет записей")
            severity != null -> append(", ${DiaryColors.levelName(severity).lowercase()} боль, ${(severity * 100).roundToInt()}%")
            else -> append(", запись без оценки")
        }
        if (attacks.size > 1) append(", приступов: ${attacks.size}")
        if (isToday) append(", сегодня")
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(background)
            .then(
                when {
                    selected -> Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, shape)
                    isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    else -> Modifier
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            color = textColor,
            fontWeight = if (isToday || selected || filled) FontWeight.Bold else FontWeight.Normal,
            style = MaterialTheme.typography.titleMedium,
        )
        if (severity != null) {
            val fraction = severity.coerceIn(0.12f, 1f)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 8.dp, end = 8.dp, bottom = 5.dp)
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(textColor.copy(alpha = 0.22f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .clip(CircleShape)
                        .background(textColor.copy(alpha = 0.85f)),
                )
            }
        }
        if (attacks.size > 1) {
            Text(
                "×${attacks.size}",
                color = textColor,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorLegend(modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DiaryColors.legend.forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(color)
                )
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
