package com.headachediary.ui.screens

import com.headachediary.ui.theme.LocalCompactDesign
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.headachediary.widget.CalendarMonth
import com.headachediary.widget.calendarLabels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.headachediary.data.Attack
import com.headachediary.data.HOUR_MS
import com.headachediary.data.MedIntake
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.RU
import com.headachediary.ui.formatTime
import com.headachediary.widget.CalendarWidgetReceiver
import com.headachediary.widget.PainButtonWidgetReceiver
import com.headachediary.widget.QuickGbWidgetReceiver
import com.headachediary.widget.StatsWidgetReceiver
import com.headachediary.widget.MedsWidgetReceiver
import com.headachediary.widget.SummaryWidgetReceiver
import com.headachediary.widget.WeekWidgetReceiver
import com.headachediary.data.weekStart
import com.headachediary.ui.components.heroBrush
import com.headachediary.data.medLoad
import com.headachediary.data.thisMonth
import com.headachediary.data.thisWeek
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private data class WidgetInfo(
    val title: String,
    val description: String,
    val receiver: Class<*>,
)

private val WIDGETS = listOf(
    WidgetInfo(
        "Календарь головной боли",
        "Текущий месяц и число дней с болью. Сегодняшняя дата выделена белой рамкой. Растяните виджет, чтобы увидеть весь месяц. " +
            "Нажатие на день открывает подробности или опросник.",
        CalendarWidgetReceiver::class.java,
    ),
    WidgetInfo(
        "БОЛИТ ГОЛОВА",
        "Открывает опросник. Насыщенный зелёный — опросник давно не заполняли, спокойный с галочкой — заполняли недавно.",
        PainButtonWidgetReceiver::class.java,
    ),
    WidgetInfo(
        "Быстрая запись",
        "На широком виджете выберите силу боли. Нажмите заголовок для записи без оценки. Отменить можно в течение 10 секунд.",
        QuickGbWidgetReceiver::class.java,
    ),
    WidgetInfo(
        "Статистика месяца",
        "Сколько дней в этом месяце болела голова и принимались таблетки.",
        StatsWidgetReceiver::class.java,
    ),
    WidgetInfo(
        "Таблетки за месяц",
        "Маленький квадрат: сколько дней в этом месяце принимались обезболивающие и какой порог. " +
            "Зелёный — далеко до порога, краснеет по мере приближения. Порог меняется в настройках.",
        MedsWidgetReceiver::class.java,
    ),
    WidgetInfo(
        "Сводка",
        "Дни с болью за эту неделю (с понедельника) и этот месяц (с 1-го числа), кружок таблеток " +
            "и сколько дней подряд нет головной боли.",
        SummaryWidgetReceiver::class.java,
    ),
    WidgetInfo(
        "Неделя",
        "Семь квадратов с понедельника по воскресенье на зелёном фоне: закрашены дни с болью, цвет — сила. " +
            "Нажатие на день открывает его.",
        WeekWidgetReceiver::class.java,
    ),
)

private fun installedCount(context: Context, receiver: Class<*>): Int =
    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver)).size

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = context.repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val manager = remember { AppWidgetManager.getInstance(context) }
    val pinSupported = remember { manager.isRequestPinAppWidgetSupported }
    val compact = LocalCompactDesign.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pages = WIDGETS.size + if (pinSupported) 0 else 1

    var attacks by remember { mutableStateOf<List<Attack>?>(null) }
    var windowHours by remember { mutableIntStateOf(8) }
    var overuseDays by remember { mutableIntStateOf(10) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val today = LocalDate.now()
        val from = minOf(today.minusDays(62), today.withDayOfMonth(1))
        attacks = repo.range(from.toEpochDay(), today.toEpochDay())
        windowHours = repo.settings.current().windowHours
        overuseDays = repo.settings.current().overuseDays
    }
    // Обновить счётчики «уже на рабочем столе», когда пользователь вернётся с рабочего стола.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { refreshKey++ }
    }

    val real = attacks.orEmpty()
    val isSample = attacks != null && real.isEmpty()
    val data = if (isSample) sampleAttacks() else real

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Виджеты") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .then(if (!compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (compact) CompactPageControl(page, pages) { page = it }
            if (!compact) Text(
                if (isSample) {
                    "Так виджеты будут выглядеть на рабочем столе (на примере — пока в дневнике нет записей)."
                } else {
                    "Так виджеты будут выглядеть на рабочем столе с вашими данными."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            WIDGETS.forEachIndexed { index, widget ->
                if (compact && page != index) return@forEachIndexed
                val count = remember(refreshKey) { installedCount(context, widget.receiver) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(widget.title, style = MaterialTheme.typography.titleMedium)
                        // «Обои» рабочего стола под превью.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (index) {
                                0 -> CalendarPreview(data)
                                1 -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    PainPreview(filledAt = null, windowHours = windowHours)
                                    PainPreview(filledAt = System.currentTimeMillis() - HOUR_MS, windowHours = windowHours)
                                }
                                2 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    QuickPreview(undo = false)
                                    QuickPreview(undo = true)
                                }
                                3 -> StatsPreview(data)
                                4 -> MedsPreview(data, overuseDays)
                                5 -> SummaryPreview(data, overuseDays)
                                else -> WeekPreview(data)
                            }
                        }
                        if (index == 1) Caption("Слева — опросник не заполняли, справа — заполняли недавно")
                        if (index == 2) Caption("Внизу — кнопка отмены после записи")
                        Text(widget.description, style = MaterialTheme.typography.bodySmall)
                        if (count > 0) Caption("Уже на рабочем столе: $count")
                        if (pinSupported) {
                            Button(
                                onClick = {
                                    val ok = runCatching {
                                        manager.requestPinAppWidget(ComponentName(context, widget.receiver), null, null)
                                    }.getOrDefault(false)
                                    scope.launch {
                                        snackbar.showSnackbar(
                                            if (ok) "Подтвердите добавление в окне телефона"
                                            else "Телефон не разрешил добавить виджет — добавьте его вручную"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) { Text("Добавить на рабочий стол") }
                        }
                    }
                }
            }

            if (!pinSupported && (!compact || page == WIDGETS.size)) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Как добавить вручную", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Ваш рабочий стол не поддерживает добавление из приложения. " +
                                "Нажмите и подержите пустое место на рабочем столе → «Виджеты» → " +
                                "найдите «Дневник головной боли» и перетащите нужный виджет.",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Пример данных для превью, если дневник пуст. */
private fun sampleAttacks(): List<Attack> {
    val today = LocalDate.now().toEpochDay()
    fun a(daysAgo: Long, intensity: Int?, med: Boolean = false) = Attack(
        epochDay = today - daysAgo,
        timeMillis = 0,
        quick = intensity == null,
        intensity = intensity,
        scaleMax = if (intensity != null) 5 else null,
        medications = if (med) listOf(MedIntake("Пример")) else emptyList(),
    )
    return listOf(a(1, 2), a(3, 4, true), a(4, 5, true), a(7, null), a(9, 3, true), a(12, 1), a(13, 3))
}

private val widgetBg: Color
    @Composable get() = if (MaterialTheme.colorScheme.isDark()) DiaryColors.WidgetDark else DiaryColors.WidgetLight
private val widgetText: Color
    @Composable get() = if (MaterialTheme.colorScheme.isDark()) Color(0xFFE3ECE6) else Color(0xFF16201B)
private val widgetMuted: Color
    @Composable get() = if (MaterialTheme.colorScheme.isDark()) Color(0xFFA9BAB0) else Color(0xFF43534A)

private fun ColorScheme.isDark(): Boolean = background.luminance() < 0.5f

@Composable
private fun CalendarPreview(attacks: List<Attack>) {
    val today = LocalDate.now()
    val byDay = attacks.groupBy { it.epochDay }
    val month = CalendarMonth(today, byDay)
    val muted = Color.White.copy(alpha = 0.75f)
    Column(Modifier.width(296.dp).clip(RoundedCornerShape(26.dp)).background(heroBrush()).padding(12.dp)) {
        Row(Modifier.fillMaxWidth().height(26.dp),verticalAlignment = Alignment.CenterVertically) {
            Text(month.title, color = Color.White,fontWeight = FontWeight.Bold,fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(month.summary,color = muted,fontSize = 12.sp)
        }
        Row {
            for ((i,name) in calendarLabels.withIndex()) {
                Box(Modifier.weight(1f).height(20.dp),contentAlignment = Alignment.Center) {
                    Text(name,color = if (i+1 == today.dayOfWeek.value) Color.White else muted,fontSize = 11.sp)
                }
            }
        }
        for (row in 0 until month.rows) {
            Row {
                for (i in 0..6) {
                    val date = month.date(row*7+i)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                        if (date != null) {
                            val future = date.isAfter(today)
                            val list = if (future) emptyList() else byDay[date.toEpochDay()].orEmpty()
                            val fill = when {
                                list.isNotEmpty() -> DiaryColors.forDay(list)
                                future -> Color(0x0FFFFFFF)
                                date == today -> Color(0xFF226648)
                                else -> Color(0x26FFFFFF)
                            }
                            val tile = if (date == today) Modifier.border(2.dp,Color.White,RoundedCornerShape(11.dp)).padding(2.dp) else Modifier
                            Box(tile.fillMaxSize().background(fill,RoundedCornerShape(9.dp)),contentAlignment = Alignment.Center) {
                                Text(date.dayOfMonth.toString(),fontSize = 14.sp,
                                    color = if (list.isNotEmpty()) DiaryColors.contentOn(fill) else if (future) Color(0x77FFFFFF) else Color.White,
                                    fontWeight = if (date == today) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PainPreview(filledAt: Long?, windowHours: Int) {
    val filled = filledAt != null && System.currentTimeMillis() - filledAt < windowHours * HOUR_MS
    WidgetTile(
        width = 140.dp,
        height = 72.dp,
        color = if (filled) DiaryColors.ButtonDone else DiaryColors.ButtonPending,
    ) {
        Text("Болит голова", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
        Text(
            if (filled && filledAt != null) "✓ Опрос в ${formatTime(filledAt)}" else "Заполнить опросник",
            color = Color.White,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun QuickPreview(undo: Boolean) {
    WidgetTile(
        width = if (undo) 110.dp else 228.dp,
        height = if (undo) 64.dp else 92.dp,
        color = if (undo) DiaryColors.ButtonPending else DiaryColors.QuickButton,
    ) {
        if (undo) {
            Text("Записано", color = Color.White, fontSize = 10.sp)
            Text("Отменить", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        } else {
            Text("Быстрая запись", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((color, name) in DiaryColors.legend.take(3)) {
                    Box(Modifier.size(68.dp, 44.dp).clip(RoundedCornerShape(14.dp)).background(color),
                        contentAlignment = Alignment.Center) {
                        Text(name, color = Color(0xFF16201B), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsPreview(attacks: List<Attack>) {
    val month = YearMonth.now()
    val inMonth = attacks.filter { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) == month }.groupBy { it.epochDay }
    val painDays = inMonth.size
    val medDays = inMonth.count { (_, list) -> list.any { it.medications.isNotEmpty() } }
    Column(
        Modifier
            .width(180.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(widgetBg)
            .padding(12.dp)
    ) {
        Text(
            month.month.getDisplayName(TextStyle.FULL_STANDALONE, RU).replaceFirstChar { it.uppercase(RU) },
            color = widgetMuted,
            fontSize = 12.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatNumber("$painDays", "дн. с болью")
            StatNumber("$medDays", "дн. с таблетками")
        }
    }
}

@Composable
private fun StatNumber(value: String, label: String) {
    Column {
        Text(value, color = widgetText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = widgetMuted, fontSize = 11.sp)
    }
}

@Composable
private fun WidgetTile(width: Dp, height: Dp, color: Color, content: @Composable () -> Unit) {
    Column(
        Modifier
            .size(width, height)
            .clip(RoundedCornerShape(20.dp))
            .background(color)
            .padding(6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun MedsPreview(attacks: List<Attack>, overuseDays: Int) {
    val load = medLoad(attacks, overuseDays)
    val bg = DiaryColors.forLoad(load.fraction)
    val fg = DiaryColors.contentOn(bg)
    Column(
        Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(bg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Таблетки", color = fg, fontSize = 11.sp)
        Text("${load.days}", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("из ${load.limit} дн.", color = fg, fontSize = 11.sp)
    }
}

@Composable
private fun SummaryPreview(attacks: List<Attack>, overuseDays: Int) {
    val today = LocalDate.now()
    val week = thisWeek(attacks, today)
    val month = thisMonth(attacks, today)
    val load = medLoad(attacks, overuseDays, today)
    val last = attacks.maxOfOrNull { it.epochDay }
    val free = last?.let { (today.toEpochDay() - it).toInt() }
    Column(
        Modifier
            .width(260.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(widgetBg)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SummaryNumberPreview("${week.painDays}", "неделя", DiaryColors.forPainDays(week.painDays * 4), Modifier.weight(1f))
            SummaryNumberPreview("${month.painDays}", "месяц", DiaryColors.forPainDays(month.painDays), Modifier.weight(1f))
            val bg = DiaryColors.forLoad(load.fraction)
            Box(Modifier.size(46.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${load.days}", color = DiaryColors.contentOn(bg), fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
                    Text("из ${load.limit}", color = DiaryColors.contentOn(bg), fontSize = 9.sp, lineHeight = 10.sp)
                }
            }
        }
        Text("дней с болью · таблетки за месяц", color = widgetMuted, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
        Text(
            when {
                free == null -> "Без боли больше 2 мес."
                free == 0 -> "Сегодня болела голова"
                else -> "Без боли $free ${com.headachediary.ui.ruPlural(free, "день", "дня", "дней")}"
            },
            color = widgetText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SummaryNumberPreview(value: String, label: String, accent: Color, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp, 28.dp).clip(RoundedCornerShape(3.dp)).background(accent))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(value, color = widgetText, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
            Text(label, color = widgetMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun WeekPreview(attacks: List<Attack>) {
    val today = LocalDate.now()
    val start = weekStart(today)
    val byDay = attacks.groupBy { it.epochDay }
    val days = (0..6).map { start.plusDays(it.toLong()) }
    val pain = days.count { byDay.containsKey(it.toEpochDay()) }
    val letters = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    Column(
        Modifier
            .width(290.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(heroBrush())
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Эта неделя", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(
                "$pain " + com.headachediary.ui.ruPlural(pain, "день", "дня", "дней") + " с болью",
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            days.forEachIndexed { i, d ->
                val list = byDay[d.toEpochDay()].orEmpty()
                val fill = when {
                    list.isNotEmpty() -> DiaryColors.forDay(list)
                    d.isAfter(today) -> Color.White.copy(alpha = 0.06f)
                    d == today -> Color.White.copy(alpha = 0.3f)
                    else -> Color.White.copy(alpha = 0.15f)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(letters[i], color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(fill),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${d.dayOfMonth}",
                            color = if (list.isNotEmpty()) DiaryColors.contentOn(fill) else Color.White,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}
