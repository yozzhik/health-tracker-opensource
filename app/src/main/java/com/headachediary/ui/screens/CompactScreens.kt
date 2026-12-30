package com.headachediary.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.headachediary.data.Attack
import com.headachediary.data.computeTrend
import com.headachediary.data.painFreeStreak
import com.headachediary.data.thisMonth
import com.headachediary.data.weekStart
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.formatHeaderDate
import com.headachediary.ui.formatShortDate
import com.headachediary.ui.formatTime
import com.headachediary.ui.toLocalDate
import com.headachediary.ui.components.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
internal fun CompactHome(
    attacks: List<Attack>?,
    today: LocalDate,
    onOpenDay: (Long) -> Unit,
    onCalendar: (Long) -> Unit,
    onAnalytics: () -> Unit,
    onPain: () -> Unit,
    onRecord: () -> Unit,
    onUpdate: (() -> Unit)?,
) {
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var writing by remember { mutableStateOf(false) }
    val quick: () -> Unit = {
        if (!writing) {
            writing = true
            scope.launch {
                try {
                    val id = repo.recordQuick()
                    if (id == null) {
                        snackbar.showSnackbar("Недавняя запись уже есть")
                    } else if (snackbar.showSnackbar("Боль записана", "Отменить", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                        repo.undoQuick(id)
                    }
                } finally {
                    writing = false
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Дневник", subtitle = formatHeaderDate(today), actions = { MedicationBadge() })
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            val dense = maxHeight < 540.dp
            val small = maxHeight < 440.dp
            val data = attacks
            if (data == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                val trend = remember(data, today) { computeTrend(data, 12, today) }
                val verdict = trendVerdict(trend)
                val month = remember(data, today) { thisMonth(data, today) }
                val free = remember(data, today) { painFreeStreak(data, today) }
                val recent = remember(data) { data.sortedByDescending { it.timeMillis }.take(2) }
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (dense) 6.dp else 10.dp)) {
                    if (onUpdate != null) {
                        TextButton(onClick = onUpdate, modifier = Modifier.fillMaxWidth().height(40.dp)) { Text("Доступно обновление →") }
                    }
                    CompactWeek(data, today, onOpenDay, onCalendar)
                    Panel(onClick = onAnalytics, contentPadding = if (dense) 10.dp else 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Тенденция · 12 недель", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Text(verdict.arrow + " " + verdict.title, color = verdict.color, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        }
                        if (!small) {
                            TrendChart(trend, height = if (dense) 48.dp else 76.dp, lineColor = verdict.color)
                        }
                        Text(verdict.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (small) 1 else 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactMetric("Дней с болью за месяц", month.painDays.toString(), Modifier.weight(1f), onAnalytics)
                        CompactMetric("Дней с последней записи", free?.toString() ?: "—", Modifier.weight(1f), null)
                    }
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Последние записи", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = onRecord, contentPadding = PaddingValues(4.dp)) { Text("Все →") }
                        }
                        if (recent.isEmpty()) {
                            Text("Пока нет записей", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            recent.take(if (dense || onUpdate != null) 1 else 2).forEach { a ->
                                CompactEntry(a) { onOpenDay(a.epochDay) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onPain, modifier = Modifier.weight(2f).height(52.dp)) { Text("Болит голова", maxLines = 1) }
                        FilledTonalButton(onClick = quick, enabled = !writing, modifier = Modifier.weight(1f).height(52.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("ГБ", maxLines = 1) }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 54.dp))
        }
    }
}

@Composable
private fun CompactWeek(data: List<Attack>, today: LocalDate, onOpenDay: (Long) -> Unit, onCalendar: (Long) -> Unit) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val start = weekStart(today).minusWeeks(offset.toLong())
    val byDay = remember(data) { data.groupBy { it.epochDay } }
    val maxOffset = remember(data, today) { ((weekStart(today).toEpochDay() - weekStart(data.minOfOrNull { it.epochDay }?.let { LocalDate.ofEpochDay(it) } ?: today).toEpochDay()) / 7).toInt().coerceAtLeast(4) }
    val dates = remember(start) { (0..6).map { start.plusDays(it.toLong()) } }
    val count = dates.count { byDay[it.toEpochDay()].orEmpty().isNotEmpty() }
    Panel(contentPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (offset == 0) "Эта неделя" else "${formatShortDate(start)} — ${formatShortDate(start.plusDays(6))}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("$count/7", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = { offset++ }, enabled = offset < maxOffset, contentPadding = PaddingValues(0.dp)) { Text("‹") }
            TextButton(onClick = { offset-- }, enabled = offset > 0, contentPadding = PaddingValues(0.dp)) { Text("›") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            dates.forEachIndexed { index, date ->
                val entries = byDay[date.toEpochDay()].orEmpty()
                val fill = if (entries.isEmpty()) MaterialTheme.colorScheme.surfaceVariant else DiaryColors.forDay(entries)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[index], style = MaterialTheme.typography.labelSmall)
                    Box(
                        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp))
                            .background(fill)
                            .then(if (date == today) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
                            .clickable(enabled = !date.isAfter(today)) { onOpenDay(date.toEpochDay()) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelLarge,
                            color = if (entries.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else DiaryColors.contentOn(fill))
                    }
                }
            }
        }
        TextButton(onClick = { onCalendar(start.toEpochDay()) }, modifier = Modifier.fillMaxWidth().height(34.dp), contentPadding = PaddingValues(0.dp)) {
            Text("Календарь месяца →", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun CompactMetric(label: String, value: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Panel(modifier = modifier, contentPadding = 10.dp, onClick = onClick) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CompactEntry(a: Attack, onClick: () -> Unit) {
    val fill = DiaryColors.forDay(listOf(a))
    Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(fill), contentAlignment = Alignment.Center) {
            Text(a.intensity?.toString() ?: "—", style = MaterialTheme.typography.titleSmall, color = DiaryColors.contentOn(fill))
        }
        Column(Modifier.weight(1f)) {
            Text(formatShortDate(a.epochDay.toLocalDate()) + " · " + formatTime(a.timeMillis), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(if (a.quick) "Быстрая запись" else a.medications.joinToString { it.name }.ifEmpty { "Опросник" },
                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun CompactPageControl(page: Int, pages: Int, modifier: Modifier = Modifier, onPage: (Int) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onPage(page - 1) }, enabled = page > 0) { Text("‹ Назад") }
        Text("${page + 1} / $pages", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { onPage(page + 1) }, enabled = page + 1 < pages) { Text("Далее ›") }
    }
}
