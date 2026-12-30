package com.headachediary.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.headachediary.data.*
import com.headachediary.repository
import com.headachediary.ui.*
import com.headachediary.ui.components.IntensityScale
import com.headachediary.ui.components.Panel
import com.headachediary.ui.components.ScreenHeader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

private class EntryData(
    val settings: AppSettings,
    val existing: Attack?,
    val recent: Attack?,
    val medicines: MedicationOptions,
    val initial: QuestionnaireDraft,
    val restored: QuestionnaireDraft?,
    val draftKey: String,
)

@Composable
fun QuestionnaireScreen(dayArg: Long, attackIdArg: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val repo = context.repository
    val tab = LocalInTab.current
    val day = rememberSaveable(dayArg) { if (dayArg == Routes.NO_ID) LocalDate.now().toEpochDay() else dayArg }
    var target by rememberSaveable(attackIdArg) { mutableLongStateOf(attackIdArg) }
    var refresh by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf<Attack?>(null) }
    val data by produceState<EntryData?>(null, target, refresh) {
        value = null
        val id = target
        val settings = repo.settings.current()
        val entry = if (id == Routes.NO_ID) null else repo.getAttack(id)
        if (id != Routes.NO_ID && entry == null) {
            if (tab) target = Routes.NO_ID else onClose()
            return@produceState
        }
        val stamp = entry?.let { millisToLocalTime(it.timeMillis) } ?: LocalTime.now()
        val draftKey = Drafts.key(day, id)
        val initial = QuestionnaireDraft(
            mode = entry?.mode ?: settings.defaultMode,
            medsAnswered = entry != null && !entry.quick,
            medications = entry?.medications.orEmpty(), relief = entry?.relief,
            intensity = entry?.intensity, note = entry?.note.orEmpty(), duration = entry?.duration,
            minuteOfDay = stamp.hour * 60 + stamp.minute, day = entry?.epochDay ?: day,
            locations = entry?.locations.orEmpty(), painTypes = entry?.painTypes.orEmpty(),
            symptoms = entry?.symptoms.orEmpty(), triggers = entry?.triggers.orEmpty(),
        )
        value = EntryData(settings, entry, if (tab && entry == null) saved ?: repo.recentAttack() else null,
            withContext(Dispatchers.Default) { repo.medicationOptions() },
            initial, Drafts.load(context, draftKey), draftKey)
    }
    val loaded = data
    if (loaded == null || (loaded.existing?.id ?: Routes.NO_ID) != target) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    key(loaded) {
        EntryForm(
            loaded, saved != null,
            onEdit = { saved = null; target = it },
            onBack = { if (tab) target = Routes.NO_ID else onClose() },
            onSaved = { entry ->
                if (!tab) onClose() else {
                    saved = entry
                    target = Routes.NO_ID
                    refresh++
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryForm(
    data: EntryData, justSaved: Boolean, onEdit: (Long) -> Unit, onBack: () -> Unit, onSaved: (Attack) -> Unit,
) {
    val context = LocalContext.current
    val repo = context.repository
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val tab = LocalInTab.current
    val existing = data.existing
    val settings = data.settings
    val scale = existing?.scaleMax ?: settings.scaleMax
    var d by remember { mutableStateOf(data.restored ?: data.initial) }
    var restored by remember { mutableStateOf(data.restored != null) }
    var saving by remember { mutableStateOf(false) }
    var committed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var invalidTime by remember { mutableStateOf(false) }
    var blockSecondTap by remember { mutableStateOf(justSaved) }
    var timeChanged by remember { mutableStateOf(false) }
    var reset by remember { mutableIntStateOf(0) }
    val date = LocalDate.ofEpochDay(d.day ?: requireNotNull(data.initial.day))
    var extraFactors by remember { mutableStateOf(settings.triggerOptions) }
    val questions = settings.questions(d.mode)
    val expanded = d.mode == QuestionnaireMode.EXTENDED
    val editingInTab = tab && existing != null
    if (editingInTab || saving) BackHandler { if (!saving) onBack() }
    LaunchedEffect(Unit) { if (justSaved) { delay(650); blockSecondTap = false } }

    fun persistDraft() {
        if (committed || d == data.initial) Drafts.clear(context, data.draftKey)
        else Drafts.save(context, data.draftKey, d)
    }
    LaunchedEffect(Unit) { snapshotFlow { d }.collectLatest { delay(350); persistDraft() } }
    DisposableEffect(Unit) { onDispose { persistDraft() } }

    fun save() {
        if (saving || committed || invalidTime || blockSecondTap) return
        val time = LocalTime.ofSecondOfDay(d.minuteOfDay * 60L)
        val stamp = when {
            existing != null && date.toEpochDay() == existing.epochDay &&
                d.minuteOfDay == data.initial.minuteOfDay -> existing.timeMillis
            existing == null && !restored && !timeChanged && date == LocalDate.now() -> System.currentTimeMillis()
            else -> toMillis(date, time)
        }
        if (stamp > System.currentTimeMillis()) {
            error = "Выберите время не позже текущего"
            return
        }
        focus.clearFocus()
        saving = true
        error = null
        val form = d
        scope.launch {
            try {
                val custom = if (form.newTrigger.isBlank()) "" else repo.settings.addCustomTrigger(form.newTrigger)
                val entry = form.copy(triggers = (form.triggers + listOfNotNull(custom.takeIf { it.isNotBlank() })).distinct())
                    .toAttack(date.toEpochDay(), stamp, scale, existing)
                val id = withContext(kotlinx.coroutines.NonCancellable) {
                    val savedId = repo.save(entry)
                    committed = true
                    Drafts.clear(context, data.draftKey)
                    savedId
                }
                onSaved(entry.copy(id = id))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                saving = false
                error = "Не удалось сохранить. Ответы остались в форме."
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().then(if (tab) Modifier else Modifier.navigationBarsPadding())) {
        val back = !tab || editingInTab
        val scroll = rememberScrollState()
        val more = remember { BringIntoViewRequester() }
        var reveal by remember { mutableStateOf(false) }
        LaunchedEffect(reveal) {
            if (reveal) {
                withFrameNanos { }
                more.bringIntoView(Rect(0f, 0f, 1f, scroll.viewportSize * 0.94f))
                reveal = false
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ScreenHeader(
                title = if (existing == null) "Запись" else "Изменить",
                leading = if (back) ({
                    IconButton(onClick = onBack, enabled = !saving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }) else null,
            ) {
                FilterChip(
                    selected = expanded,
                    onClick = {
                        reveal = !expanded
                        d = d.copy(mode = if (expanded) QuestionnaireMode.STANDARD else QuestionnaireMode.EXTENDED)
                    },
                    label = { Text(if (expanded) "− Свернуть" else "+ Подробнее") },
                )
            }
            Column(
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (restored) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Черновик восстановлен", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            d = data.initial; restored = false; invalidTime = false; timeChanged = false; error = null; reset++
                            Drafts.clear(context, data.draftKey)
                        }) { Text("Сбросить") }
                    }
                }
                data.recent?.let { recent ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val label = if (justSaved && d == data.initial) "Сохранено" else "Последняя запись"
                        Text("$label · ${formatTime(recent.timeMillis)}", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { onEdit(recent.id) }, enabled = !saving) { Text("Изменить") }
                    }
                }
                Panel(contentPadding = 14.dp) {
                    key(reset) {
                        EntryMoment(date, d.minuteOfDay, tab || Question.TIME in questions, invalidTime,
                            live = existing == null && !restored && !timeChanged && date == LocalDate.now(),
                            onInvalid = { invalidTime = it },
                            onChange = { day, minute ->
                                error = null
                                timeChanged = true
                                d = d.copy(day = day.toEpochDay(), minuteOfDay = minute)
                            })
                    }
                    if (Question.INTENSITY in questions || tab) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EntryLabel("Сила боли", Modifier.weight(1f))
                            val score = d.intensity
                            Text(if (score == null) "Без оценки" else "$score из $scale",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        IntensityScale(scale, d.intensity, { d = d.copy(intensity = it.takeUnless { it == d.intensity }) },
                            showLabels = false)
                    }
                    if (Question.LOCATION in questions) {
                        EntryLabel("Где болит")
                        EntryChoices(AnswerOptions.LOCATIONS, d.locations) { d = d.copy(locations = d.locations.toggleChoice(it)) }
                    }
                }
                if (Question.MEDICATION in questions || tab || d.medications.isNotEmpty() || d.newMedicine.isNotEmpty()) {
                    Panel(contentPadding = 14.dp) {
                        MedicineFields(d, data.medicines, Question.RELIEF in questions &&
                            (settings.reliefAsk != ReliefAsk.NOTIFICATION || existing?.quick == false)) { d = it }
                    }
                }
                if (questions.any { it in detailQuestions } || d.newTrigger.isNotBlank()) {
                    Panel(contentPadding = 14.dp) {
                        DetailFields(questions, d, extraFactors, Modifier.bringIntoViewRequester(more),
                            onAddFactor = {
                                focus.clearFocus()
                                val raw = d.newTrigger.trim()
                                if (raw.isNotEmpty()) scope.launch {
                                    val name = repo.settings.addCustomTrigger(raw)
                                    if (name.isNotEmpty() && !saving && !committed) {
                                        extraFactors = (extraFactors + name).distinct()
                                        d = d.copy(triggers = (d.triggers + name).distinct(),
                                            newTrigger = if (raw == d.newTrigger.trim()) "" else d.newTrigger)
                                    }
                                }
                            },
                        ) { d = it }
                    }
                }
                if (Question.NOTE in questions || tab || d.note.isNotEmpty()) {
                    EntryInput("Заметка", d.note, multiline = true) { d = d.copy(note = it) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            val message = if (invalidTime) "Проверьте часы и минуты" else error
            if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 5.dp))
            Button(
                onClick = ::save, enabled = !saving && !invalidTime && !blockSecondTap,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text(when {
                    saving -> "Сохраняем…"
                    existing != null -> "Сохранить изменения"
                    d.intensity == null -> "Записать без оценки"
                    else -> "Сохранить запись"
                })
            }
        }
    }
}

private val detailQuestions = setOf(Question.PAIN_TYPE, Question.SYMPTOMS, Question.TRIGGERS, Question.DURATION)

@Composable
private fun DetailFields(
    questions: Set<Question>, d: QuestionnaireDraft, factors: List<String>, anchor: Modifier,
    onAddFactor: () -> Unit, onChange: (QuestionnaireDraft) -> Unit,
) {
    Box(anchor.height(42.dp), contentAlignment = Alignment.CenterStart) { EntryLabel("Подробности") }
    if (Question.PAIN_TYPE in questions) {
        EntryLabel("Характер боли")
        EntryChoices(AnswerOptions.PAIN_TYPES, d.painTypes) { onChange(d.copy(painTypes = d.painTypes.toggleChoice(it))) }
    }
    if (Question.DURATION in questions) {
        EntryLabel("Длительность")
        EntryChoices(AnswerOptions.DURATIONS, listOfNotNull(d.duration)) { onChange(d.copy(duration = it.takeUnless { it == d.duration })) }
    }
    if (Question.SYMPTOMS in questions) {
        EntryLabel("Симптомы")
        EntryChoices(AnswerOptions.SYMPTOMS, d.symptoms) { onChange(d.copy(symptoms = d.symptoms.toggleChoice(it))) }
    }
    if (Question.TRIGGERS in questions || d.newTrigger.isNotBlank()) {
        EntryLabel("Возможные факторы")
        EntryChoices(factors, d.triggers) { onChange(d.copy(triggers = d.triggers.toggleChoice(it))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EntryInput("Свой фактор", d.newTrigger, Modifier.weight(1f)) { onChange(d.copy(newTrigger = it)) }
            TextButton(onClick = onAddFactor, enabled = d.newTrigger.isNotBlank()) { Text("Добавить") }
        }
    }
}
