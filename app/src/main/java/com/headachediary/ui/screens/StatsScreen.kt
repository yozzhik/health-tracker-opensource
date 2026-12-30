package com.headachediary.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.headachediary.data.AppSettings
import com.headachediary.data.Attack
import com.headachediary.data.MonthRow
import com.headachediary.data.Period
import com.headachediary.data.Statistics
import com.headachediary.data.lastMonthSameDays
import com.headachediary.data.lastWeek
import com.headachediary.data.medLoad
import com.headachediary.data.medicationCounts
import com.headachediary.data.medicationKey
import com.headachediary.data.medicationDaysFor
import com.headachediary.data.monthRows
import com.headachediary.data.severity
import com.headachediary.data.thisMonth
import com.headachediary.data.thisWeek
import com.headachediary.data.weekRows
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.LocalInTab
import com.headachediary.ui.RU
import com.headachediary.ui.components.BarChart
import com.headachediary.ui.components.HeroCard
import com.headachediary.ui.components.ScreenHeader
import com.headachediary.ui.components.SectionLabel
import com.headachediary.ui.components.TrendChart
import com.headachediary.ui.components.TrendLegend
import com.headachediary.ui.components.reveal
import com.headachediary.ui.components.trendVerdict
import com.headachediary.ui.theme.LocalAtmosphere
import com.headachediary.ui.theme.LocalAnimationsEnabled
import com.headachediary.ui.theme.LocalCompactDesign
import com.headachediary.data.Insight
import com.headachediary.data.buildInsights
import com.headachediary.data.computeTrend
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import com.headachediary.ui.components.ColorLegend
import com.headachediary.data.PeriodInsights
import com.headachediary.data.comparePeriods
import com.headachediary.ui.components.HorizontalBars
import com.headachediary.ui.components.LabeledBar
import com.headachediary.ui.components.MedLoadRing
import com.headachediary.ui.components.MedicationBadge
import com.headachediary.ui.components.MonthCalendar
import com.headachediary.data.monthCalendarSummary
import com.headachediary.ui.components.NumberTile
import com.headachediary.ui.components.Panel
import com.headachediary.ui.components.PeriodPicker
import com.headachediary.ui.components.medLoadSummary
import com.headachediary.ui.formatShortDate
import com.headachediary.ui.ruPlural
import com.headachediary.ui.toLocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private enum class AnalyticsTab(val title: String) {
    OVERVIEW("Главное"),
    CALENDAR("Календарь"),
    MONTHS("Месяцы"),
    TABLE("Год"),
    MEDS("Таблетки"),
    DETAILS("Подробно"),
}

/**
 * Аналитика с подвкладками сверху — каждая вкладка по возможности помещается на один экран.
 * Обзор (неделя/месяц, частота по неделям), месяцы строками, таблица за много месяцев,
 * таблетки и порог, подробная статистика за период и факторы.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    onOpenDay: (Long) -> Unit,
) {
    val inTab = LocalInTab.current
    val compact = LocalCompactDesign.current
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    val all by remember(today) { repo.observeRange(0L, today.toEpochDay()) }.collectAsState(initial = null)
    val settings by remember { repo.settings.flow }.collectAsState(initial = AppSettings())
    val animations = LocalAnimationsEnabled.current
    val pager = rememberPagerState { AnalyticsTab.entries.size }
    val periodSel = PeriodSelection(
        rememberSaveable { mutableStateOf(Period.THIS_MONTH) },
        rememberSaveable { mutableStateOf(-1L) },
        rememberSaveable { mutableStateOf(-1L) },
    )

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Аналитика",
            subtitle = if (compact) null else "Ваш дневник в цифрах",
            leading = if (!inTab) {
                {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            } else {
                null
            },
            actions = { MedicationBadge() },
        )
        // Вкладки — пилюли; выбранная залита мятным.
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnalyticsTab.entries.forEachIndexed { i, tab ->
                val selected = pager.currentPage == i
                Text(
                    tab.title,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.primary else LocalAtmosphere.current.glass)
                        .border(1.dp, if (selected) Color.Transparent else LocalAtmosphere.current.glassBorder, CircleShape)
                        .clickable { scope.launch { if (animations) pager.animateScrollToPage(i) else pager.scrollToPage(i) } }
                        .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 9.dp),
                )
            }
        }
        val attacks = all
        if (attacks == null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,
        ) { page ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (AnalyticsTab.entries[page]) {
                    AnalyticsTab.OVERVIEW -> SummaryPage(attacks, settings, today)
                    AnalyticsTab.CALENDAR -> CalendarPage(attacks, today, onOpenDay)
                    AnalyticsTab.MONTHS -> MonthsPage(attacks, today)
                    AnalyticsTab.TABLE -> TablePage(attacks, today, onOpenDay)
                    AnalyticsTab.MEDS -> MedsPage(attacks, settings, today)
                    AnalyticsTab.DETAILS -> PeriodPage(attacks, settings, onOpenDay, sel = periodSel)
                }
            }
        }
    }
}

// ───────────────────────────── Главное ─────────────────────────────

@Composable
private fun SummaryPage(attacks: List<Attack>, settings: AppSettings, today: LocalDate) {
    val trend = remember(attacks, today) { computeTrend(attacks, 12, today) }
    val verdict = trendVerdict(trend)
    var explain by rememberSaveable { mutableStateOf(false) }
    val compact = LocalCompactDesign.current
    val insights = remember(attacks, settings.scaleMax, today) { buildInsights(attacks, settings.scaleMax, today) }
    val insightPages = insights.chunked(3)
    val pages = insightPages.size.coerceAtLeast(1) + 3
    var page by rememberSaveable { mutableIntStateOf(0) }
    val current = page.coerceIn(0, pages - 1)
    if (compact) CompactPageControl(current, pages) { page = it }
    if (!compact || current == 0) HeroCard(Modifier.fillMaxWidth().reveal(0)) {
        Text("Тенденция за 12 недель", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.75f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(verdict.color),
                contentAlignment = Alignment.Center,
            ) {
                Text(verdict.arrow, style = MaterialTheme.typography.titleLarge, color = DiaryColors.contentOn(verdict.color))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(verdict.title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(verdict.detail, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            }
        }
        if (trend.weeks.any { it.painDays > 0 }) {
            TrendChart(
                trend,
                height = 120.dp,
                lineColor = Color.White,
                barColor = Color.White.copy(alpha = 0.18f),
                labelColor = Color.White.copy(alpha = 0.6f),
            )
            TrendLegend(lineColor = Color.White, color = Color.White.copy(alpha = 0.7f))
        } else {
            Text("За полные недели пока нет записей. На этой неделе дней с болью — ${trend.currentWeek.painDays}.",
                style = MaterialTheme.typography.bodyMedium, color = Color.White)
        }
        Text(
            if (explain) {
                "Каждая неделя — это число дней с головной болью (0–7). Линия — среднее за 4 недели: она сглаживает " +
                    "случайные всплески. Вывод — среднее последних 4 полных недель против 4 недель до них; " +
                    "разница меньше 0,3 дня в неделю или 15% считается «без изменений». Текущая неделя (пунктир) ещё идёт и в вывод не входит."
            } else {
                "Как это считается?"
            },
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.clickable { explain = !explain },
        )
    }

    if (!compact || current == 1) {
        val pair = remember(attacks, today) { comparePeriods(attacks, today.minusDays(13), today) }
        ComparisonPanel(pair, "Последние 14 дней")
    }
    if (!compact || current in 2 until pages - 1) {
    val shownInsights = if (compact) insightPages.getOrNull(current - 2).orEmpty() else insights
    if (shownInsights.isNotEmpty()) {
        SectionLabel("Что видно из дневника", Modifier.reveal(1))
        Panel(Modifier.fillMaxWidth().reveal(2), contentPadding = 6.dp) {
            shownInsights.forEachIndexed { i, insight ->
                InsightRow(insight)
                if (i != shownInsights.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 62.dp, end = 12.dp)
                            .height(1.dp)
                            .background(LocalAtmosphere.current.glassBorder)
                    )
                }
            }
        }
    } else {
        Panel(Modifier.fillMaxWidth()) {
            Text("Выводы появятся, когда в дневнике будет несколько записей.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    }
    if (!compact || current == pages - 1) {
    val load = remember(attacks, settings.overuseDays, today) { medLoad(attacks, settings.overuseDays, today) }
    Panel(Modifier.fillMaxWidth().reveal(3)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MedLoadRing(load, diameter = 72.dp, stroke = 8.dp)
            Column(Modifier.weight(1f)) {
                Text("Таблетки в этом месяце", style = MaterialTheme.typography.titleSmall)
                Text(medLoadSummary(load), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    // Отправить короткую сводку врачу или близким — в любой мессенджер.
    val context = LocalContext.current
    Text(
        "Поделиться сводкой",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable {
                val text = summaryText(attacks, settings, today, verdict.title, verdict.detail, insights)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, text)
                context.startActivity(android.content.Intent.createChooser(send, "Поделиться сводкой"))
            }
            .padding(vertical = 14.dp),
    )
    }
}

@Composable
private fun ComparisonPanel(pair: PeriodInsights, title: String) {
    val now = pair.current
    val before = pair.previous
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Panel(title = title) {
        val format = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yy")
        Text(
            "${now.from.format(format)} – ${now.to.format(format)}" +
                (before?.let { "\nРанее   ${it.from.format(format)} – ${it.to.format(format)}" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
        @Composable
        fun metric(name: String, current: Int, previous: Int?) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (previous != null) {
                    Text("$previous  →  ", style = MaterialTheme.typography.bodyMedium, color = muted)
                }
                Text("$current", style = MaterialTheme.typography.titleMedium)
                if (previous != null) {
                    val diff = current - previous
                    Text(
                        if (diff > 0) "+$diff" else diff.toString(),
                        modifier = Modifier.padding(start = 10.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        metric("Дней с болью", now.painDays, before?.painDays)
        metric("Приступов", now.attacks, before?.attacks)
        metric("Дней с таблетками", now.medDays, before?.medDays)
        Text(
            if (before == null) "Для сравнения не хватает записей за два периода."
            else "Слева — предыдущий период той же длины. Учитываются только записи дневника.",
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
    }
}

private fun summaryText(
    attacks: List<Attack>,
    settings: AppSettings,
    today: LocalDate,
    trendTitle: String,
    trendDetail: String,
    insights: List<Insight>,
): String {
    val month = thisMonth(attacks, today)
    val load = medLoad(attacks, settings.overuseDays, today)
    return buildString {
        appendLine("Дневник головной боли — сводка на ${formatShortDate(today)} ${today.year}")
        appendLine()
        appendLine("• Этот месяц: ${month.painDays} дн. с болью, приступов ${month.attacks}")
        appendLine("• Обезболивающее: ${load.days} дн. из порога ${load.limit}, приёмов ${load.month.intakes}")
        appendLine("• Тенденция (12 недель): $trendTitle — $trendDetail")
        insights.drop(1).forEach { appendLine("• ${it.title}") }
    }.trim()
}

@Composable
private fun InsightRow(insight: Insight) {
    val color = when (insight.tone) {
        Insight.Tone.GOOD -> DiaryColors.Good
        Insight.Tone.BAD -> DiaryColors.Alert
        Insight.Tone.NEUTRAL -> MaterialTheme.colorScheme.tertiary
        Insight.Tone.INFO -> MaterialTheme.colorScheme.primary
    }
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(insight.glyph, style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(insight.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(insight.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ───────────────────────────── Календарь ─────────────────────────────

/** Календарь месяца: цвет и полоска — сила боли, «×N» — число приступов. Нажатие на день открывает его. */
@Composable
private fun CalendarPage(attacks: List<Attack>, today: LocalDate, onOpenDay: (Long) -> Unit) {
    val current = YearMonth.from(today)
    var monthText by rememberSaveable { mutableStateOf(current.toString()) }
    val month = remember(monthText) { runCatching { YearMonth.parse(monthText) }.getOrDefault(current) }
    val byDay = remember(attacks) { attacks.groupBy { it.epochDay } }
    val summary = remember(attacks, month, today) { monthCalendarSummary(attacks, month, today) }
    val compact = LocalCompactDesign.current

    Panel(Modifier.fillMaxWidth().reveal(0), contentPadding = 12.dp) {
        MonthCalendar(
            month = month,
            byDay = byDay,
            selectedDay = null,
            onPrev = { monthText = month.minusMonths(1).toString() },
            onNext = { monthText = month.plusMonths(1).toString() },
            onDayClick = onOpenDay,
            showSummary = false,
        )
        ColorLegend(Modifier.padding(top = 2.dp))
        if (month != current) {
            TextButton(onClick = { monthText = current.toString() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("К текущему месяцу")
            }
        }
    }

    val tiles = listOf(
        Triple("Дней с болью", summary.painDays.toString(), DiaryColors.forPainDays(summary.painDays)),
        Triple("Приступов", summary.attacks.toString(), MaterialTheme.colorScheme.primary),
        Triple("Дней с таблетками", summary.medDays.toString(), MaterialTheme.colorScheme.tertiary),
        Triple(
            "Средняя сила",
            summary.averageSeverity?.let { "${(it * 100).roundToInt()}%" } ?: "—",
            summary.averageSeverity?.let { DiaryColors.forSeverity(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
    Column(Modifier.reveal(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value, color) ->
                    Panel(Modifier.weight(1f), contentPadding = if (compact) 10.dp else 12.dp) {
                        Text(value, style = MaterialTheme.typography.headlineSmall, color = color, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text(
            "Цвет клетки — самая сильная боль за день, полоска внизу — её уровень. «×N» — несколько приступов за день. " +
                "Серый день — записи нет (это не значит, что боли не было). Нажмите на день, чтобы открыть или заполнить.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ───────────────────────────── Месяцы строками ─────────────────────────────

@Composable
private fun MonthsPage(attacks: List<Attack>, today: LocalDate) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    var preference by rememberSaveable { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val current = YearMonth.from(today)
    val first = attacks.minOfOrNull { it.epochDay }?.let { YearMonth.from(it.toLocalDate()) } ?: current
    val from = if (showAll) first else maxOf(first, current.minusMonths(11))
    val rows = remember(attacks, from, current, today) {
        monthRows(attacks, minOf(from, current), current, today)
    }
    val options = remember(attacks) {
        attacks.flatMap { it.medications }.map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { medicationKey(it) }
            .associate { medicationKey(it) to if (medicationKey(it) == "суматриптан") "Суматриптан" else it }
            .toList().sortedBy { it.second.lowercase() }.toMap()
    }
    val selected = preference?.takeIf { it.isEmpty() || it in options }
        ?: if ("суматриптан" in options) "суматриптан" else ""
    val selectedLabel = options[selected] ?: "Все обезболивающие"
    val canExpand = first < current.minusMonths(11)

    Panel(contentPadding = 12.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("По месяцам", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (canExpand) TextButton(onClick = { showAll = !showAll }) {
                Text(if (showAll) "12 месяцев" else "Всё время")
            }
        }
        Box {
            TextButton(onClick = { menuOpen = true }, enabled = options.isNotEmpty()) {
                Text("$selectedLabel ▾", style = MaterialTheme.typography.labelLarge)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text("Все обезболивающие") }, onClick = {
                    preference = ""; menuOpen = false
                })
                options.forEach { (key, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        preference = key; menuOpen = false
                    })
                }
            }
        }
        if (attacks.isEmpty()) {
            Text("Записей пока нет", style = MaterialTheme.typography.bodyMedium)
        } else {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            val rule = LocalAtmosphere.current.glassBorder
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Месяц", Modifier.weight(1.15f), style = MaterialTheme.typography.labelMedium, color = muted)
                    Text("Дней с\nболью", Modifier.weight(0.85f).padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = muted, textAlign = TextAlign.End)
                    Text("Дней\nприёма", Modifier.weight(1f).padding(start = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = muted, textAlign = TextAlign.End)
                }
                HorizontalDivider(color = rule)
                rows.forEach { row ->
                    val name = row.month.month.getDisplayName(TextStyle.FULL_STANDALONE, RU)
                        .replaceFirstChar { it.uppercase(RU) }
                    val label = name + if (row.month.year != today.year) " ${row.month.year}" else ""
                    val days = row.medicationDaysFor(selected.ifEmpty { null })
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1.15f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            if (row.partial) Text("1–${today.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = muted)
                        }
                        Text(row.count.painDays.toString(), Modifier.weight(0.85f).padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                        Text(days.toString(), Modifier.weight(1f).padding(start = 4.dp),
                            style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                    }
                    HorizontalDivider(color = rule)
                }
            }
            Text(
                "По записям дневника. Один день считается один раз, независимо от количества приступов и таблеток. Нет записи — не значит, что боли не было.",
                style = MaterialTheme.typography.labelSmall,
                color = muted,
            )
        }
    }
}

// ───────────────────────────── Таблица за много месяцев ─────────────────────────────

/**
 * Тепловая таблица: строки — месяцы, столбцы — числа 1…31. Видно сразу год:
 * где боли гуще, в какие числа и месяцы. Нажатие на клетку показывает день.
 */
@Composable
private fun TablePage(attacks: List<Attack>, today: LocalDate, onOpenDay: (Long) -> Unit) {
    var pageBack by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val current = YearMonth.from(today)
    val last = current.minusMonths(12L * pageBack)
    val first = last.minusMonths(11)
    val rows = remember(attacks, first, last, today) { monthRows(attacks, first, last, today) }
    val earliest = attacks.minOfOrNull { it.epochDay }?.let { YearMonth.from(it.toLocalDate()) }
    val canBack = earliest != null && earliest < first

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { pageBack++ }, enabled = canBack) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Раньше")
            }
            Text(
                "${shortMonth(first)} ${first.year} — ${shortMonth(last)} ${last.year}",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = { pageBack-- }, enabled = pageBack > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Позже")
            }
        }
        HeatTable(rows, today, selected) { selected = if (selected == it) null else it }
        ColorLegend()
    }

    selected?.let { day ->
        val list = attacks.filter { it.epochDay == day }
        Panel(onClick = { onOpenDay(day) }, contentPadding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(formatShortDate(day.toLocalDate()) + " ${day.toLocalDate().year}", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (list.isEmpty()) {
                            "Записей нет"
                        } else {
                            "${list.size} ${ruPlural(list.size, "запись", "записи", "записей")}" +
                                (list.mapNotNull { it.severity }.maxOrNull()?.let { " · ${DiaryColors.levelName(it).lowercase()}" } ?: "") +
                                if (list.any { it.medications.isNotEmpty() }) " · с таблеткой" else ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { onOpenDay(day) }) { Text(if (list.isEmpty()) "Заполнить" else "Открыть") }
            }
        }
    }
}

private fun shortMonth(ym: YearMonth) = ym.month.getDisplayName(TextStyle.SHORT_STANDALONE, RU)

@Composable
private fun HeatTable(rows: List<MonthRow>, today: LocalDate, selected: Long?, onSelect: (Long) -> Unit) {
    val labelWidth = 40.dp
    val countWidth = 30.dp
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Шапка: числа месяца (каждое пятое).
        Row {
            Spacer(Modifier.width(labelWidth))
            for (d in 1..31) {
                Text(
                    if (d == 1 || d % 5 == 0) "$d" else "",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text("дн.", Modifier.width(countWidth), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.End)
        }
        rows.forEach { row ->
            Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    shortMonth(row.month).take(3),
                    modifier = Modifier.width(labelWidth),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (row.partial) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
                for (d in 1..31) {
                    val exists = d <= row.month.lengthOfMonth()
                    val date = if (exists) row.month.atDay(d) else null
                    val list = row.byDay[d].orEmpty()
                    val future = date != null && date.isAfter(today)
                    val color = when {
                        !exists -> Color.Transparent
                        list.isNotEmpty() -> DiaryColors.forDay(list)
                        future -> empty.copy(alpha = 0.3f)
                        else -> empty
                    }
                    val isSelected = date != null && date.toEpochDay() == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 0.75.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color)
                            .then(
                                if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp)) else Modifier
                            )
                            .then(
                                if (date != null && !future) Modifier.clickable { onSelect(date.toEpochDay()) } else Modifier
                            )
                    )
                }
                Text(
                    "${row.count.painDays}",
                    modifier = Modifier.width(countWidth),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = DiaryColors.forPainDays(row.count.painDays),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

// ───────────────────────────── Таблетки ─────────────────────────────

@Composable
private fun MedsPage(attacks: List<Attack>, settings: AppSettings, today: LocalDate) {
    val compact = LocalCompactDesign.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    if (compact) CompactPageControl(page, 3) { page = it }
    val load = remember(attacks, settings.overuseDays, today) { medLoad(attacks, settings.overuseDays, today) }
    if (!compact || page == 0) Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MedLoadRing(load, diameter = 120.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Этот месяц", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(medLoadSummary(load), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Приёмов лекарств: ${load.month.intakes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (load.exceeded || load.close) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(
                    if (load.exceeded) {
                        "Порог достигнут. Частый приём обезболивающих сам может вызывать головную боль — обсудите это с врачом."
                    } else {
                        "До порога совсем немного. Частый приём обезболивающих может учащать головную боль."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }

    // Последние 6 месяцев: дни с таблетками и вертикальная черта порога.
    val current = YearMonth.from(today)
    val rows = remember(attacks, current, today) { monthRows(attacks, current.minusMonths(5), current, today).reversed() }
    val max = maxOf(settings.overuseDays + 3, rows.maxOfOrNull { it.count.medDays } ?: 0)
    if (!compact || page == 2) Panel(title = "Дни с таблетками по месяцам") {
        rows.forEach { row ->
            val name = shortMonth(row.month).replaceFirstChar { it.uppercase(RU) }
            LabeledBar(
                label = name,
                value = row.count.medDays,
                max = max,
                valueText = "${row.count.medDays} дн.",
                color = DiaryColors.forLoad(row.count.medDays.toFloat() / settings.overuseDays),
                highlight = row.partial,
                labelWidth = 56.dp,
                marker = settings.overuseDays.toFloat() / max,
            )
        }
        Text(
            "Черта — порог ${settings.overuseDays} дней в месяц (меняется в Настройках).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val byMed = remember(attacks, today) { medicationCounts(attacks, today.withDayOfMonth(1), today) }
    if (!compact || page == 3) Panel(title = "Что принимали в этом месяце") {
        HorizontalBars(byMed, limit = 6)
    }
}

// ───────────────────────────── Период и факторы ─────────────────────────────

/** Выбранный период — общий для вкладок «Период» и «Факторы». */
private class PeriodSelection(
    val period: androidx.compose.runtime.MutableState<Period>,
    val customFrom: androidx.compose.runtime.MutableState<Long>,
    val customTo: androidx.compose.runtime.MutableState<Long>,
)

@Composable
private fun PeriodPage(
    attacks: List<Attack>,
    settings: AppSettings,
    onOpenDay: (Long) -> Unit,
    sel: PeriodSelection,
) {
    val compact = LocalCompactDesign.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var period by sel.period
    var customFrom by sel.customFrom
    var customTo by sel.customTo
    val custom = if (customFrom >= 0 && customTo >= 0) customFrom.toLocalDate() to customTo.toLocalDate() else null
    var selectedBar by remember(period, customFrom, customTo) { mutableStateOf<Int?>(null) }
    var selectedWeekday by remember(period, customFrom, customTo) { mutableStateOf<Int?>(null) }
    val today = LocalDate.now()
    val result = remember(period, customFrom, customTo, attacks, settings.scaleMax, settings.overuseDays, today) {
        mutableStateOf<Pair<Statistics, PeriodInsights>?>(null)
    }

    val selectedPeriod = period
    LaunchedEffect(result) {
        result.value = withContext(Dispatchers.Default) {
            val first = attacks.minOfOrNull { it.epochDay }
            val (from, to) = selectedPeriod.range(today, first, custom)
            val stats = Statistics(attacks, from, to, settings.scaleMax, settings.overuseDays)
            stats to comparePeriods(attacks, from, to, first)
        }
    }

    PeriodPicker(period, custom) { p, range ->
        period = p
        if (range != null) {
            customFrom = range.first.toEpochDay()
            customTo = range.second.toEpochDay()
        }
    }
    val (s, comparison) = result.value ?: run {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (compact) CompactPageControl(page, 11) { page = it }
    Text(
        "${formatShortDate(s.from)} — ${formatShortDate(s.to)}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    run {
        if (!compact || page == 0) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberTile(
                "Дней с болью", "${s.painDays}", "из ${s.totalDays}",
                modifier = Modifier.weight(1f),
            )
            NumberTile("Приступов", "${s.attackCount}", "", modifier = Modifier.weight(1f))
        }
        if (!compact || page == 0) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberTile(
                "Средняя сила",
                s.averageIntensity?.let { "%.1f".format(RU, it) } ?: "—",
                "из ${settings.scaleMax}",
                modifier = Modifier.weight(1f),
                accent = s.averageIntensity?.let { DiaryColors.forSeverity(it / settings.scaleMax) } ?: MaterialTheme.colorScheme.primary,
            )
            NumberTile(
                "С таблетками", "${s.medicationDays}", "дн.",
                modifier = Modifier.weight(1f),
                accent = DiaryColors.forLoad(s.medicationDaysPer30 / settings.overuseDays),
            )
        }
        if (!compact || page == 1) ComparisonPanel(comparison, "Изменения за период")
        if (!compact || page == 2) Panel(title = s.timelineTitle) {
            BarChart(
                bars = s.timeline,
                selected = selectedBar,
                onSelect = { selectedBar = it },
                colorBySeverity = s.totalDays <= 31,
                height = 120.dp,
            )
            if (s.totalDays <= 31) ColorLegend()
            val day = selectedBar?.let { s.timeline.getOrNull(it)?.epochDay }
            if (day != null) {
                TextButton(onClick = { onOpenDay(day) }) { Text("Открыть этот день") }
            }
        }
        if (!compact || page == 3) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(title = "По силе", modifier = Modifier.weight(1f)) { HorizontalBars(s.intensityLevels) }
            Panel(title = "Помогло ли", modifier = Modifier.weight(1f)) { HorizontalBars(s.relief) }
        }
        if (!compact || page == 4) Panel(title = "По дням недели") {
            BarChart(
                bars = s.weekdays,
                selected = selectedWeekday,
                onSelect = { selectedWeekday = it },
                height = 80.dp,
            )
        }
    }
    run {
        if (!compact || page == 5) Panel(title = "Время приступов") {
            HorizontalBars(s.timeOfDay)
            Text("Число записей по местному времени. В один день может быть несколько приступов.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!compact) SectionLabel("Факторы и симптомы")
        if (!compact || page == 6) Panel(title = "Что могло вызвать боль") { HorizontalBars(s.triggers, color = MaterialTheme.colorScheme.tertiary) }
        if (!compact || page == 7) Panel(title = "Сопутствующие симптомы") { HorizontalBars(s.symptoms) }
        if (!compact || page == 8) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(title = "Где болит", modifier = Modifier.weight(1f)) { HorizontalBars(s.locations, limit = 5) }
            Panel(title = "Характер", modifier = Modifier.weight(1f)) { HorizontalBars(s.painTypes, limit = 5) }
        }
        if ((!compact || page == 9) && s.durations.isNotEmpty()) {
            Panel(title = "Длительность приступов") { HorizontalBars(s.durations) }
        }
        if (compact && page == 9 && s.durations.isEmpty()) Text("Нет записей о длительности")
        if (!compact || page == 10) Panel(title = "Обезболивающие (приступов)") { HorizontalBars(s.medications) }
        if (!compact || page == 6) Text(
            "Факторы и симптомы отмечаются в расширенном опроснике. Свои факторы можно добавить прямо в опроснике " +
                "или в Настройках. Статистика описывает ваши записи и не является диагнозом.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
