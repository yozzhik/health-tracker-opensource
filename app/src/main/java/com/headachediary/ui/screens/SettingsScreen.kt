package com.headachediary.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.TextButton
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.headachediary.data.AnswerOptions
import com.headachediary.data.Question
import com.headachediary.data.QuestionnaireMode
import com.headachediary.data.ReliefAsk
import com.headachediary.data.ThemeMode
import com.headachediary.ui.LocalInTab
import com.headachediary.ui.components.Panel
import com.headachediary.ui.components.ScreenHeader
import com.headachediary.notifications.Reminders
import com.headachediary.repository
import com.headachediary.telegram.Updater
import com.headachediary.ui.formatTime
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onAbout: () -> Unit,
    onWidgets: () -> Unit,
    onExport: (Int) -> Unit,
    onTests: () -> Unit,
    onCourses: () -> Unit,
) {
    val inTab = LocalInTab.current
    // Настройки одинаково структурированы в обоих режимах оформления.
    val compact = true
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var itemPage by rememberSaveable(section) { mutableStateOf(0) }
    fun goBack() {
        if (section != null) section = null
        else if (category != null) category = null
        else onBack()
    }
    BackHandler(enabled = category != null || section != null) { goBack() }
    val context = LocalContext.current
    val repo = context.repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings = remember { repo.settings.flow }.collectAsState(initial = null).value
    var medications by remember { mutableStateOf<List<String>>(emptyList()) }
    var questionsMode by rememberSaveable { mutableStateOf(QuestionnaireMode.STANDARD) }

    LaunchedEffect(Unit) { medications = repo.medicationNames() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch { snackbar.showSnackbar("Без разрешения уведомления приходить не будут") }
        }
    }
    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.canNotify(context)) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        contentWindowInsets = if (inTab) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            ScreenHeader(
                title = section?.let { settingsShortTitle(it) } ?: category ?: "Настройки",
                subtitle = null,
                leading = if (!inTab || category != null || section != null) {
                    {
                        IconButton(onClick = { goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    }
                } else {
                    null
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (settings == null) {
            Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        var hours by remember(settings.windowHours) {
            mutableFloatStateOf(settings.windowHours.toFloat())
        }
        var reliefDelay by remember(settings.reliefDelayHours) {
            mutableFloatStateOf(settings.reliefDelayHours.toFloat())
        }

        if (section == null) {
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
                when (category) {
                    null -> {
                        SettingsLink("Оформление", "Дизайн, тема, анимации") { category = "Оформление" }
                        SettingsLink("Опросник и запись", "Вопросы, шкала, интервал") { category = "Опросник и запись" }
                        SettingsLink("Уведомления", "Напоминания и ответы о лекарствах") { category = "Уведомления" }
                        SettingsLink("Лекарства", "Ваш список и предупреждения") { category = "Лекарства" }
                        SettingsLink("Импорт и экспорт", "Перенос данных, резервные копии") { category = "Импорт и экспорт" }
                        SettingsLink("Отчёты и архив", "Экспорт и сохранённые результаты") { category = "Отчёты и архив" }
                        SettingsLink("Виджеты", null, onWidgets)
                        SettingsLink("О приложении", "Версия, обновления, обратная связь") { section = "О приложении" }
                    }
                    "Оформление" -> {
                        SettingsLink("Дизайн и цветовая тема") { section = "Оформление" }
                        SettingsLink("Размер текста и анимации") { section = "Размер и анимации" }
                    }
                    "Опросник и запись" -> {
                        SettingsLink("Режим опроса") { section = "Режим опроса по умолчанию" }
                        SettingsLink("Вопросы опросника") { section = "Вопросы опросника" }
                        SettingsLink("Шкала боли") { section = "Шкала силы боли" }
                        SettingsLink("Провоцирующие факторы") { section = "Провоцирующие факторы" }
                        SettingsLink("Интервал быстрой записи") { section = "Смена цвета кнопки «БОЛИТ ГОЛОВА»" }
                    }
                    "Уведомления" -> {
                        SettingsLink("Помогло ли лекарство?", "Ответ прямо из уведомления") { section = "Когда спрашивать «Помогло обезболивающее?»" }
                        SettingsLink("Ежедневное напоминание") { section = "Напоминание" }
                        SettingsLink("Короткий опрос после ГБ") { section = "Короткий опрос после быстрой записи" }
                    }
                    "Лекарства" -> {
                        SettingsLink("Мои лекарства") { section = "Мои лекарства" }
                        SettingsLink("Предупреждения") { section = "Предупреждение о частом приёме" }
                        SettingsLink("Курсы профилактики", null, onCourses)
                    }
                    "Импорт и экспорт" -> {
                        SettingsLink("Импорт / экспорт дневника", "Файл JSON") { onExport(1) }
                        SettingsLink("Импорт из Migrebot", "Файл CSV") { onExport(2) }
                        SettingsLink("Автоматические резервные копии") { onExport(3) }
                    }
                    "Отчёты и архив" -> {
                        SettingsLink("Отчёт для врача", "PDF и Excel") { onExport(0) }
                        SettingsLink("Архив результатов", null, onTests)
                    }
                }
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Несрочные разделы — плашками в начале настроек.
            if (!compact || section == "Для врача и лечение") {
            if (!compact) Text(
                "Для врача и лечение",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LinkTile("Отчёт для врача", "PDF, Excel", { onExport(0) }, Modifier.weight(1f))
                LinkTile("Архив", "Сохранённые результаты", onTests, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LinkTile("Профилактика", "курсы препаратов", onCourses, Modifier.weight(1f))
                LinkTile("Виджеты", "на рабочий стол", onWidgets, Modifier.weight(1f))
            }

            }
            if (!compact) Text(
                "Опросник",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!compact || section == "Режим опроса по умолчанию") Section("Режим опроса по умолчанию") {
                QuestionnaireMode.entries.forEach { mode ->
                    OptionRow(
                        text = mode.title,
                        selected = settings.defaultMode == mode,
                        onClick = { scope.launch { repo.settings.setDefaultMode(mode) } },
                    )
                }
            }

            if (!compact || section == "Вопросы опросника") Section("Вопросы опросника") {
                Text(
                    "Выберите, какие вопросы задавать в каждом режиме",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuestionnaireMode.entries.forEach { mode ->
                        FilterChip(
                            selected = questionsMode == mode,
                            onClick = { questionsMode = mode },
                            label = { Text(mode.title) },
                        )
                    }
                }
                val enabled = settings.questions(questionsMode)
                val questionPages = Question.entries.toList().chunked(4)
                val questionPage = itemPage.coerceIn(0, questionPages.lastIndex)
                (if (compact) questionPages[questionPage] else Question.entries).forEach { q ->
                    SwitchRow(
                        text = q.settingsTitle,
                        checked = q in enabled,
                        onChange = { on ->
                            scope.launch { repo.settings.setQuestionEnabled(questionsMode, q, on) }
                        },
                    )
                }
                if (compact && questionPages.size > 1) CompactPageControl(questionPage, questionPages.size) { itemPage = it }
            }

            if (!compact || section == "Когда спрашивать «Помогло обезболивающее?»") Section("Когда спрашивать «Помогло обезболивающее?»") {
                Text("Выберите, когда отвечать. В уведомлении доступны три кнопки: «Помогло», «Частично», «Не помогло».", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ReliefAsk.entries.forEach { ask ->
                    OptionRow(
                        text = ask.title,
                        selected = settings.reliefAsk == ask,
                        onClick = {
                            if (ask != ReliefAsk.QUESTIONNAIRE) ensureNotificationPermission()
                            scope.launch { repo.settings.setReliefAsk(ask) }
                        },
                    )
                }
                if (settings.reliefAsk != ReliefAsk.QUESTIONNAIRE) {
                    Text("Уведомление через ${reliefDelay.roundToInt()} ч после приёма")
                    Slider(
                        value = reliefDelay,
                        onValueChange = { reliefDelay = it },
                        onValueChangeFinished = {
                            scope.launch { repo.settings.setReliefDelayHours(reliefDelay.roundToInt()) }
                        },
                        valueRange = 1f..6f,
                        steps = 4,
                    )
                }
            }

            if (!compact || section == "Провоцирующие факторы") Section("Провоцирующие факторы") {
                TriggersEditor(
                    custom = settings.customTriggers,
                    hidden = settings.hiddenTriggers,
                    onAdd = { name -> scope.launch { repo.settings.addCustomTrigger(name) } },
                    onRemove = { name -> scope.launch { repo.settings.removeCustomTrigger(name) } },
                    onToggleHidden = { name, hide -> scope.launch { repo.settings.setTriggerHidden(name, hide) } },
                )
            }

            if (!compact || section == "Короткий опрос после быстрой записи") Section("Короткий опрос после быстрой записи") {
                SwitchRow(
                    text = "После быстрой записи на виджете или в напоминании спросить силу боли и таблетку кнопками в уведомлении",
                    checked = settings.notificationQuiz,
                    onChange = { on ->
                        if (on) ensureNotificationPermission()
                        scope.launch { repo.settings.setNotificationQuiz(on) }
                    },
                )
            }

            if (!compact) Text(
                "Отображение и шкалы",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!compact || section == "Шкала силы боли") Section("Шкала силы боли") {
                listOf(5, 10).forEach { scale ->
                    OptionRow(
                        text = "$scale баллов",
                        selected = settings.scaleMax == scale,
                        onClick = { scope.launch { repo.settings.setScaleMax(scale) } },
                    )
                }
            }

            if (!compact || section == "Предупреждение о частом приёме") Section("Предупреждение о частом приёме") {
                Text(
                    "Частый приём обезболивающих сам может вызывать головную боль. " +
                        "Это порог для кружка с таблетками (вверху экрана) и предупреждений в аналитике. Порог — дней в месяц с обезболивающим:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OptionRow(
                    text = "10 и более дней в месяц (триптаны, комбинированные)",
                    selected = settings.overuseDays == 10,
                    onClick = { scope.launch { repo.settings.setOveruseDays(10) } },
                )
                OptionRow(
                    text = "15 и более дней в месяц (простые: ибупрофен, парацетамол)",
                    selected = settings.overuseDays == 15,
                    onClick = { scope.launch { repo.settings.setOveruseDays(15) } },
                )
                SwitchRow(
                    text = "Уведомить, когда до порога останется 2 дня и когда он будет достигнут",
                    checked = settings.medWarnings,
                    onChange = { on ->
                        if (on) ensureNotificationPermission()
                        scope.launch { repo.settings.setMedWarnings(on) }
                    },
                )
            }

            if (!compact) Text(
                "Интервалы и напоминания",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!compact || section == "Смена цвета кнопки «БОЛИТ ГОЛОВА»") Section("Смена цвета кнопки «БОЛИТ ГОЛОВА»") {
                Text("Кнопка становится приглушённой с галочкой, если опросник заполняли за последние ${hours.roundToInt()} ч")
                Slider(
                    value = hours,
                    onValueChange = { hours = it },
                    onValueChangeFinished = {
                        scope.launch {
                            repo.settings.setWindowHours(hours.roundToInt())
                            repo.refreshWidgets()
                        }
                    },
                    valueRange = 1f..24f,
                    steps = 22,
                )
            }

            if (!compact || section == "Напоминание") Section("Напоминание") {
                SwitchRow(
                    text = "Каждый день спрашивать «Болела ли сегодня голова?», если записи нет",
                    checked = settings.dailyReminder,
                    onChange = { on ->
                        if (on) ensureNotificationPermission()
                        scope.launch {
                            repo.settings.setDailyReminder(on)
                            if (on) {
                                Reminders.scheduleDaily(context, settings.dailyReminderMinute)
                            } else {
                                Reminders.cancelDaily(context)
                            }
                        }
                    },
                )
                if (settings.dailyReminder) {
                    val time = LocalTime.of(settings.dailyReminderMinute / 60, settings.dailyReminderMinute % 60)
                    OutlinedButton(onClick = {
                        TimePickerDialog(
                            context,
                            { _, h, m ->
                                val minute = h * 60 + m
                                scope.launch {
                                    repo.settings.setDailyReminderMinute(minute)
                                    Reminders.scheduleDaily(context, minute)
                                }
                            },
                            time.hour,
                            time.minute,
                            true,
                        ).show()
                    }) { Text("Время: ${formatTime(time)}") }
                }
            }

            if (!compact) Text(
                "Список обезболивающих",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!compact || section == "Мои лекарства") Section("Мои лекарства") {
                var newMedication by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newMedication,
                        onValueChange = { newMedication = it },
                        label = { Text("Добавить лекарство") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val name = newMedication.trim()
                            if (name.isNotEmpty()) {
                                newMedication = ""
                                scope.launch {
                                    repo.addMedication(name)
                                    medications = repo.medicationNames()
                                }
                            }
                        },
                        enabled = newMedication.isNotBlank(),
                    ) { Icon(Icons.Default.Add, contentDescription = "Добавить") }
                }
                if (medications.isEmpty()) {
                    Text(
                        "Список пуст. Лекарства также добавляются прямо в опроснике.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val medPages = medications.chunked(4)
                val medPage = itemPage.coerceIn(0, (medPages.size - 1).coerceAtLeast(0))
                (if (compact) medPages.getOrNull(medPage).orEmpty() else medications).forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f))
                        IconButton(onClick = {
                            scope.launch {
                                repo.removeMedication(name)
                                medications = repo.medicationNames()
                            }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Убрать из списка")
                        }
                    }
                }
                if (compact && medPages.size > 1) CompactPageControl(medPage, medPages.size) { itemPage = it }
            }

            if (!compact) Text(
                "Оформление и прочее",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!compact || section == "Оформление") Section("Оформление") {
                ThemeMode.entries.forEach { mode ->
                    OptionRow(
                        text = mode.title,
                        selected = settings.themeMode == mode,
                        onClick = { scope.launch { repo.settings.setThemeMode(mode) } },
                    )
                }
            }
            if (section == "Размер и анимации") Section("Размер и анимации") {
                SwitchRow(
                    text = "Крупные кнопки и текст",
                    checked = settings.largeUi,
                    onChange = { on -> scope.launch { repo.settings.setLargeUi(on) } },
                )
                SwitchRow(
                    text = "Анимации интерфейса",
                    checked = settings.animationsEnabled,
                    onChange = { on -> scope.launch { repo.settings.setAnimationsEnabled(on) } },
                )
            }

            if (!compact || section == "О приложении") Section("О приложении") {
                Text("Версия ${Updater.currentVersionName}")
                SwitchRow(
                    text = "Хранить локальные отчёты о сбоях",
                    checked = settings.crashReports,
                    onChange = { on -> scope.launch { repo.settings.setCrashReports(on) } },
                )
                FilledTonalButton(onClick = onAbout, modifier = Modifier.fillMaxWidth()) {
                    Text("Обновления и обратная связь")
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

private fun settingsShortTitle(section: String): String = when (section) {
    "Режим опроса по умолчанию" -> "Режим опроса"
    "Когда спрашивать «Помогло обезболивающее?»" -> "Эффект лекарства"
    "Смена цвета кнопки «БОЛИТ ГОЛОВА»" -> "Интервал записи"
    "Предупреждение о частом приёме" -> "Предупреждения"
    "Короткий опрос после быстрой записи" -> "Быстрый опрос"
    else -> section
}

@Composable
private fun SettingsLink(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
}

@Composable
private fun LinkTile(title: String, sub: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Panel(
        onClick = onClick,
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentPadding = 14.dp,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
    }
}

/** Свои факторы (можно удалить) и стандартные (можно скрыть из опросника). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TriggersEditor(
    custom: List<String>,
    hidden: Set<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onToggleHidden: (String, Boolean) -> Unit,
) {
    var newTrigger by remember { mutableStateOf("") }
    val compact = true
    var page by rememberSaveable { mutableStateOf(0) }
    val customPages = custom.chunked(6)
    val standardPages = AnswerOptions.TRIGGERS.chunked(6)
    val pages = customPages.size + standardPages.size
    val current = page.coerceIn(0, (pages - 1).coerceAtLeast(0))
    if (!compact) Text(
        "Варианты для вопроса «Что могло вызвать боль?». Добавьте свои — например, «Сыр», «Перелёт», " +
            "«Долгая дорога». Свои факторы также можно вписать прямо в опроснике. " +
            "Нажмите на стандартный фактор, чтобы скрыть его или вернуть.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = newTrigger,
            onValueChange = { newTrigger = it },
            label = { Text("Добавить свой фактор") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {
                val name = newTrigger.trim()
                if (name.isNotEmpty()) {
                    newTrigger = ""
                    onAdd(name)
                }
            },
            enabled = newTrigger.isNotBlank(),
        ) { Icon(Icons.Default.Add, contentDescription = "Добавить") }
    }
    if (custom.isNotEmpty() && (!compact || current < customPages.size)) {
        Text("Мои факторы", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (if (compact) customPages.getOrNull(current).orEmpty() else custom).forEach { name ->
                androidx.compose.material3.InputChip(
                    selected = true,
                    onClick = { onRemove(name) },
                    label = { Text(name) },
                    trailingIcon = {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить", modifier = Modifier.size(18.dp))
                    },
                )
            }
        }
    }
    if (!compact || current >= customPages.size) {
    Text("Стандартные", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        (if (compact) standardPages.getOrNull(current - customPages.size).orEmpty() else AnswerOptions.TRIGGERS).forEach { name ->
            val shown = name !in hidden
            FilterChip(
                selected = shown,
                onClick = { onToggleHidden(name, shown) },
                label = { Text(name) },
            )
        }
    }
    }
    if (compact && pages > 1) CompactPageControl(current, pages) { page = it }
}

@Composable
private fun OptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
