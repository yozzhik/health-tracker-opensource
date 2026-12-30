package com.headachediary.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.headachediary.BuildConfig
import com.headachediary.data.AppSettings
import com.headachediary.data.Attack
import com.headachediary.data.computeTrend
import com.headachediary.data.lastMonthSameDays
import com.headachediary.data.medLoad
import com.headachediary.data.painFreeStreak
import com.headachediary.data.severity
import com.headachediary.data.PeriodCount
import com.headachediary.data.thisMonth
import com.headachediary.data.weekStart
import com.headachediary.repository
import com.headachediary.telegram.Updater
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.RU
import com.headachediary.ui.components.AnimatedNumber
import com.headachediary.ui.components.ColorLegend
import com.headachediary.ui.components.HeroCard
import com.headachediary.ui.components.MedicationBadge
import com.headachediary.ui.components.MonthCalendar
import com.headachediary.ui.components.Panel
import com.headachediary.ui.components.Pill
import com.headachediary.ui.components.ScreenHeader
import com.headachediary.ui.components.TrendChart
import com.headachediary.ui.components.reveal
import com.headachediary.ui.components.trendVerdict
import com.headachediary.ui.formatHeaderDate
import com.headachediary.ui.ruPlural
import com.headachediary.ui.theme.LocalAtmosphere
import com.headachediary.ui.theme.LocalAnimationsEnabled
import com.headachediary.ui.theme.LocalCompactDesign
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WEEK_LETTERS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", RU)
private val numLocale = Locale.forLanguageTag("ru")

private fun oneDecimal(value: Float): String = String.format(numLocale, "%.1f", value)

private fun greeting(now: LocalTime = LocalTime.now()): String = when (now.hour) {
    in 5..11 -> "Доброе утро"
    in 12..17 -> "Добрый день"
    in 18..22 -> "Добрый вечер"
    else -> "Доброй ночи"
}

/**
 * Главная — всё на одном экране, без прокрутки:
 * неделя (7 квадратов, свайп — прошлые недели, нажатие — календарь месяца),
 * тенденция (реже или чаще болит голова), месяц и дни без записей.
 * Запись приступа — на отдельной вкладке «Запись».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenDay: (Long) -> Unit,
    onAnalytics: () -> Unit,
    onAbout: () -> Unit,
    onPain: () -> Unit,
    onRecord: () -> Unit,
) {
    val repo = LocalContext.current.repository
    val today = LocalDate.now()
    val all by remember(repo, today) { repo.observeRange(0L, today.toEpochDay()) }.collectAsState(initial = null)
    val update by Updater.available.collectAsState()
    // Следим только за порогом таблеток: остальные записи настроек не перерисовывают главную.
    val overuseDays by remember(repo) {
        repo.settings.flow.map { it.overuseDays }.distinctUntilChanged()
    }.collectAsState(initial = AppSettings().overuseDays)
    var calendarFor by rememberSaveable { mutableStateOf<Long?>(null) }

    WhatsNewDialog()

    if (LocalCompactDesign.current) {
        CompactHome(attacks = all, today = today, onOpenDay = onOpenDay,
            onCalendar = { calendarFor = it }, onAnalytics = onAnalytics, onPain = onPain,
            onRecord = onRecord, onUpdate = if (update != null) onAbout else null)
    } else Column(
        Modifier
            .fillMaxSize()
            // Запас на маленькие экраны и крупный шрифт; на обычных телефонах всё помещается целиком.
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(
            title = greeting(),
            subtitle = formatHeaderDate(today),
            modifier = Modifier.reveal(0),
            actions = { MedicationBadge() },
        )
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            update?.let { info ->
                Panel(onClick = onAbout, contentPadding = 14.dp, color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text(
                        "Доступна версия ${info.versionName} — нажмите, чтобы обновить",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            val attacks = all
            if (attacks == null) {
                Panel(Modifier.fillMaxWidth().reveal(1), contentPadding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Загружаем дневник…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                return@Column
            }
            WeekHero(attacks, today, onOpen = { start -> calendarFor = start }, modifier = Modifier.reveal(1))
            if (attacks.isEmpty()) {
                Panel(
                    Modifier.fillMaxWidth().reveal(2),
                    onClick = onRecord,
                    contentPadding = 16.dp,
                ) {
                    Text("Дневник пока пуст", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Запишите первый приступ на вкладке «Запись» — здесь сразу появятся итоги месяца, дни без записей и тенденция.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Pill("Записать приступ →", color = MaterialTheme.colorScheme.primary)
                }
            } else {
                val month = remember(attacks, today) { thisMonth(attacks, today) }
                TrendCard(attacks, today, onClick = onAnalytics, modifier = Modifier.reveal(2))
                Column(Modifier.reveal(3), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MonthTile(month, attacks, today, { calendarFor = weekStart(today).toEpochDay() }, Modifier.weight(1f))
                        AttacksTile(month, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MedsTile(attacks, today, overuseDays, Modifier.weight(1f))
                        FreeTile(attacks, today, Modifier.weight(1f))
                    }
                }
            }
        }
    }

    val sheetWeek = calendarFor
    val attacks = all
    if (sheetWeek != null && attacks != null) {
        MonthSheet(
            attacks = attacks,
            initialMonth = YearMonth.from(LocalDate.ofEpochDay(sheetWeek).plusDays(6).let { if (it.isAfter(today)) today else it }),
            onDismiss = { calendarFor = null },
            onDay = { day ->
                calendarFor = null
                onOpenDay(day)
            },
        )
    }
}

// ───────────── Неделя ─────────────

/**
 * Карточка недели: 7 квадратов пн–вс, закрашены дни с болью (цвет — сила).
 * Листается свайпом вправо — прошлые недели. Нажатие — календарь месяца.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeekHero(attacks: List<Attack>, today: LocalDate, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val byDay = remember(attacks) { attacks.groupBy { it.epochDay } }
    // Граница листания считается один раз на новый список записей, а не при каждой перерисовке карточки.
    val weeksAvailable = remember(attacks, today) {
        val first = attacks.minOfOrNull { it.epochDay }?.let { weekStart(LocalDate.ofEpochDay(it)) } ?: weekStart(today)
        ((weekStart(today).toEpochDay() - first.toEpochDay()) / 7 + 1).toInt().coerceAtLeast(1)
    }
    val animations = LocalAnimationsEnabled.current
    val pager = rememberPagerState { weeksAvailable + 4 }
    val scope = rememberCoroutineScope()
    val a = LocalAtmosphere.current

    HeroCard(modifier.fillMaxWidth(), contentPadding = 0.dp) {
        // reverseLayout: страница 0 — эта неделя; свайп вправо открывает прошлые.
        HorizontalPager(state = pager, reverseLayout = true, modifier = Modifier.fillMaxWidth()) { page ->
            val start = weekStart(today).minusWeeks(page.toLong())
            val end = start.plusDays(6)
            val days = (0..6).map { start.plusDays(it.toLong()) }
            val painDays = days.count { byDay.containsKey(it.toEpochDay()) }
            val attacksCount = days.sumOf { byDay[it.toEpochDay()]?.size ?: 0 }
            val medDays = days.count { d -> byDay[d.toEpochDay()].orEmpty().any { it.medications.isNotEmpty() } }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .clickable { onOpen(start.toEpochDay()) }
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            when (page) {
                                0 -> "Эта неделя"
                                1 -> "Прошлая неделя"
                                else -> "${page} ${ruPlural(page, "неделю", "недели", "недель")} назад"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                        Text(
                            "${start.dayOfMonth}–${dayMonth.format(end)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        AnimatedNumber("$painDays", MaterialTheme.typography.displaySmall, Color.White)
                        Text(
                            ruPlural(painDays, "день с болью", "дня с болью", "дней с болью") +
                                (if (attacksCount > painDays) " · $attacksCount прист." else "") +
                                (if (medDays > 0) " · таблетки $medDays дн." else ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    days.forEachIndexed { i, date ->
                        val list = byDay[date.toEpochDay()].orEmpty()
                        val future = date.isAfter(today)
                        val isToday = date == today
                        val fill = when {
                            list.isNotEmpty() -> DiaryColors.forDay(list)
                            future -> Color.White.copy(alpha = 0.06f)
                            else -> a.onHeroEmpty
                        }
                        val sev = list.mapNotNull { it.severity }.maxOrNull()
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                WEEK_LETTERS[i],
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = if (isToday) 1f else 0.6f),
                            )
                            Spacer(Modifier.height(5.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(fill)
                                    .then(
                                        if (isToday) Modifier.border(2.dp, Color.White, RoundedCornerShape(11.dp)) else Modifier
                                    )
                                    .semantics {
                                        contentDescription = "${dayMonth.format(date)}: " + when {
                                            list.isEmpty() -> "без записей"
                                            sev != null -> DiaryColors.levelName(sev).lowercase() + " боль"
                                            else -> "боль без оценки"
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${date.dayOfMonth}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (list.isNotEmpty()) DiaryColors.contentOn(fill) else Color.White.copy(alpha = if (future) 0.35f else 0.9f),
                                )
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (page == 0) "нажмите — календарь месяца · свайп — прошлые недели" else "нажмите — календарь месяца",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    if (page > 0) {
                        Text(
                            "К этой неделе",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable { scope.launch { if (animations) pager.animateScrollToPage(0) else pager.scrollToPage(0) } }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

// ───────────── Тенденция ─────────────

@Composable
private fun TrendCard(attacks: List<Attack>, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val trend = remember(attacks, today) { computeTrend(attacks, 12, today) }
    val verdict = trendVerdict(trend)
    val recent = trend.recentAverage
    val previous = trend.previousAverage
    Panel(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Тенденция · 12 недель", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(verdict.arrow, style = MaterialTheme.typography.headlineSmall, color = verdict.color)
                    Spacer(Modifier.width(6.dp))
                    Text(verdict.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (recent != null) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        AnimatedNumber(oneDecimal(recent), MaterialTheme.typography.headlineSmall, verdict.color)
                        Text(
                            " дн./нед.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    if (previous != null) {
                        Text(
                            "было ${oneDecimal(previous)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text("нужно ещё", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${trend.weeksMissing} ${ruPlural(trend.weeksMissing, "неделя", "недели", "недель")}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Text(verdict.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TrendChart(trend, height = 78.dp, lineColor = verdict.color.takeIf { trend.direction != com.headachediary.data.TrendDirection.NOT_ENOUGH } ?: MaterialTheme.colorScheme.primary)
    }
}

// ───────────── Месяц и дни без записей ─────────────

@Composable
private fun MonthTile(month: PeriodCount, attacks: List<Attack>, today: LocalDate, onClick: () -> Unit, modifier: Modifier) {
    val prev = remember(attacks, today) { lastMonthSameDays(attacks, today) }
    val name = today.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, RU).replaceFirstChar { it.uppercase(RU) }
    Panel(modifier = modifier, onClick = onClick, contentPadding = 14.dp) {
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber("${month.painDays}", MaterialTheme.typography.headlineLarge, DiaryColors.forPainDays(month.painDays))
            Spacer(Modifier.width(6.dp))
            Text(
                ruPlural(month.painDays, "день", "дня", "дней") + "\nс болью",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        val diff = month.painDays - prev.painDays
        Pill(
            when {
                diff < 0 -> "на ${-diff} меньше"
                diff > 0 -> "на $diff больше"
                else -> "как в прошлом"
            },
            color = when {
                diff < 0 -> DiaryColors.Good
                diff > 0 -> DiaryColors.Alert
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            leading = if (diff < 0) "↓" else if (diff > 0) "↑" else "=",
        )
    }
}

@Composable
private fun AttacksTile(month: PeriodCount, modifier: Modifier) {
    val perPainDay = if (month.painDays > 0) month.attacks.toFloat() / month.painDays else null
    Panel(modifier = modifier, contentPadding = 14.dp) {
        Text("Приступы за месяц", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber("${month.attacks}", MaterialTheme.typography.headlineLarge, MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(6.dp))
            Text(
                ruPlural(month.attacks, "приступ", "приступа", "приступов") + "\nза месяц",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Pill(
            perPainDay?.let { "${oneDecimal(it)} на день с болью" } ?: "пока нет приступов",
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun MedsTile(attacks: List<Attack>, today: LocalDate, overuseDays: Int, modifier: Modifier) {
    val load = remember(attacks, today, overuseDays) { medLoad(attacks, overuseDays, today) }
    val (label, color) = when {
        load.exceeded -> "порог $overuseDays дн. достигнут" to DiaryColors.Bad
        load.close -> "осталось ${load.left} ${ruPlural(load.left, "день", "дня", "дней")}" to DiaryColors.Alert
        else -> "ниже порога" to DiaryColors.Good
    }
    Panel(modifier = modifier, contentPadding = 14.dp) {
        Text("Дни с обезболивающим", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber("${load.days}", MaterialTheme.typography.headlineLarge, DiaryColors.forLoad(load.fraction))
            Spacer(Modifier.width(6.dp))
            Text(
                "из ${load.limit} дн.\nлимит месяца",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Pill(label, color = color)
    }
}

@Composable
private fun FreeTile(attacks: List<Attack>, today: LocalDate, modifier: Modifier) {
    val streak = remember(attacks, today) { painFreeStreak(attacks, today) }
    Panel(modifier = modifier, contentPadding = 14.dp) {
        Text("С последней записи", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber(
                streak?.toString() ?: "—",
                MaterialTheme.typography.headlineLarge,
                if ((streak ?: 0) >= 3) DiaryColors.Good else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (streak == null) "записей\nпока нет" else ruPlural(streak, "день", "дня", "дней") + "\nподряд",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Pill(
            when {
                streak == null -> "начните дневник"
                streak == 0 -> "сегодня"
                streak == 1 -> "вчера"
                else -> "без новых записей"
            },
            color = if (streak == 0) DiaryColors.Alert else DiaryColors.Good,
        )
    }
}

// ───────────── Календарь месяца (лист снизу) ─────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthSheet(attacks: List<Attack>, initialMonth: YearMonth, onDismiss: () -> Unit, onDay: (Long) -> Unit) {
    var month by remember { mutableStateOf(initialMonth) }
    val byDay = remember(attacks) { attacks.groupBy { it.epochDay } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MonthCalendar(
                month = month,
                byDay = byDay,
                selectedDay = null,
                onPrev = { month = month.minusMonths(1) },
                onNext = { month = month.plusMonths(1) },
                onDayClick = onDay,
            )
            ColorLegend()
            Text(
                "Полоска в клетке — сила боли, «×N» — число приступов. Нажмите на день, чтобы открыть или заполнить запись.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
            )
        }
    }
}

@Composable
private fun WhatsNewDialog() {
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val seen = repo.settings.current().lastSeenVersion
        val current = BuildConfig.VERSION_CODE
        if (seen == 0 && repo.firstDay() == null) {
            repo.settings.setLastSeenVersion(current) // первая установка — не показываем
        } else if (seen < current && BuildConfig.RELEASE_NOTES.isNotBlank()) {
            show = true
        }
    }
    if (show) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Что нового в версии ${BuildConfig.VERSION_NAME}") },
            text = {
                Text(BuildConfig.RELEASE_NOTES, modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = {
                    show = false
                    scope.launch { repo.settings.setLastSeenVersion(BuildConfig.VERSION_CODE) }
                }) { Text("Понятно") }
            },
        )
    }
}
