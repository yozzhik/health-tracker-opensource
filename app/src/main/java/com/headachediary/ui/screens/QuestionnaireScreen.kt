package com.headachediary.ui.screens

import android.app.TimePickerDialog
import com.headachediary.ui.theme.LocalCompactDesign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.headachediary.data.AnswerOptions
import com.headachediary.data.AppSettings
import com.headachediary.data.Attack
import com.headachediary.data.MedIntake
import com.headachediary.data.MedicationOptions
import com.headachediary.data.Drafts
import com.headachediary.data.Question
import com.headachediary.data.QuestionnaireDraft
import com.headachediary.data.QuestionnaireMode
import com.headachediary.data.Relief
import com.headachediary.data.ReliefAsk
import com.headachediary.repository
import com.headachediary.ui.Routes
import com.headachediary.ui.components.IntensityScale
import com.headachediary.ui.formatFullDate
import com.headachediary.ui.formatTime
import com.headachediary.ui.millisToLocalTime
import com.headachediary.ui.toLocalDate
import com.headachediary.ui.toMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

private class QuestionnaireData(
    val settings: AppSettings,
    val existing: Attack?,
    val medications: MedicationOptions,
    val draft: QuestionnaireDraft?,
)

@Composable
fun QuestionnaireScreen(dayArg: Long, attackIdArg: Long, onClose: () -> Unit) {
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<QuestionnaireData?>(null) }

    val context = LocalContext.current
    val draftKey = Drafts.key(dayArg, attackIdArg)
    LaunchedEffect(dayArg, attackIdArg) {
        data = QuestionnaireData(
            settings = repo.settings.current(),
            existing = if (attackIdArg != Routes.NO_ID) repo.getAttack(attackIdArg) else null,
            medications = repo.medicationOptions(),
            draft = Drafts.load(context, draftKey),
        )
    }

    val loaded = data
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // key: после «Начать заново» форма пересоздаётся без черновика.
    androidx.compose.runtime.key(loaded) {
        QuestionnaireForm(
            data = loaded,
            dayArg = dayArg,
            draftKey = draftKey,
            onBack = onClose,
            onDiscardDraft = {
                Drafts.clear(context, draftKey)
                data = QuestionnaireData(loaded.settings, loaded.existing, loaded.medications, null)
            },
            onSave = { attack ->
                scope.launch {
                    repo.save(attack)
                    Drafts.clear(context, draftKey)
                    onClose()
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuestionnaireForm(
    data: QuestionnaireData,
    dayArg: Long,
    draftKey: String,
    onBack: () -> Unit,
    onDiscardDraft: () -> Unit,
    onSave: (Attack) -> Unit,
) {
    val context = LocalContext.current
    val repo = context.repository
    val scope = rememberCoroutineScope()
    val existing = data.existing
    val settings = data.settings
    val scaleMax = existing?.scaleMax ?: settings.scaleMax
    val date: LocalDate = existing?.epochDay?.toLocalDate()
        ?: if (dayArg != Routes.NO_ID) dayArg.toLocalDate() else LocalDate.now()
    val initialTime = existing?.let { millisToLocalTime(it.timeMillis) } ?: LocalTime.now()
    val wasFilled = existing != null && !existing.quick

    // Исходные ответы: из сохранённой записи (или пустые). Черновик, если есть, — поверх них.
    val initial = remember {
        QuestionnaireDraft(
            mode = existing?.mode ?: settings.defaultMode,
            medsAnswered = wasFilled,
            medications = existing?.medications.orEmpty(),
            relief = existing?.relief,
            intensity = existing?.intensity,
            note = existing?.note.orEmpty(),
            duration = existing?.duration,
            minuteOfDay = initialTime.hour * 60 + initialTime.minute,
            locations = existing?.locations.orEmpty(),
            painTypes = existing?.painTypes.orEmpty(),
            symptoms = existing?.symptoms.orEmpty(),
            triggers = existing?.triggers.orEmpty(),
        )
    }
    val start = data.draft ?: initial

    var mode by rememberSaveable { mutableStateOf(start.mode) }
    var medsAnswered by rememberSaveable { mutableStateOf(start.medsAnswered) }
    val meds = remember { start.medications.toMutableStateList() }
    var relief by rememberSaveable { mutableStateOf(start.relief) }
    var intensity by rememberSaveable { mutableStateOf(start.intensity) }
    var note by rememberSaveable { mutableStateOf(start.note) }
    var duration by rememberSaveable { mutableStateOf(start.duration) }
    var minuteOfDay by rememberSaveable { mutableIntStateOf(start.minuteOfDay) }
    val locations = remember { start.locations.toMutableStateList() }
    val painTypes = remember { start.painTypes.toMutableStateList() }
    val symptoms = remember { start.symptoms.toMutableStateList() }
    val triggers = remember { start.triggers.toMutableStateList() }

    // Автосохранение черновика: если ответы отличаются от исходных — сохраняем, иначе удаляем.
    LaunchedEffect(Unit) {
        snapshotFlow {
            QuestionnaireDraft(
                mode, medsAnswered, meds.toList(), relief, intensity, note, duration, minuteOfDay,
                locations.toList(), painTypes.toList(), symptoms.toList(), triggers.toList(),
            )
        }.collectLatest { current ->
            delay(400)
            if (current == initial) Drafts.clear(context, draftKey) else Drafts.save(context, draftKey, current)
        }
    }
    var showMedicationDialog by remember { mutableStateOf(false) }
    var showTriggerDialog by remember { mutableStateOf(false) }
    var triggerOptions by remember { mutableStateOf(settings.triggerOptions) }
    var knownMedications by remember { mutableStateOf(data.medications.all) }

    val questions = settings.questions(mode)
    val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    val quickMedications = (
        listOfNotNull(data.medications.mostFrequent, data.medications.previous) + meds.map { it.name }
        ).distinct()
    val showRelief = Question.RELIEF in questions && meds.isNotEmpty() &&
        (settings.reliefAsk != ReliefAsk.NOTIFICATION || wasFilled)
    val compact = LocalCompactDesign.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val steps = Question.entries.filter { it in questions && (it != Question.RELIEF || showRelief) }
    val currentStep = step.coerceIn(0, steps.size)
    val canSave = (Question.INTENSITY !in questions || intensity != null) &&
        (Question.MEDICATION !in questions || medsAnswered)

    fun toggleMedication(name: String) {
        medsAnswered = true
        val index = meds.indexOfFirst { it.name == name }
        if (index >= 0) {
            meds.removeAt(index)
        } else {
            meds.add(MedIntake(name, data.medications.lastAmounts[name]))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Головная боль")
                        Text(formatFullDate(date), style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        bottomBar = {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (compact && steps.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { step = currentStep - 1 }, enabled = currentStep > 0) { Text("‹ Назад") }
                        Text(if (currentStep == 0) "Режим" else "$currentStep / ${steps.size}", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { step = currentStep + 1 }, enabled = currentStep < steps.size) { Text("Далее ›") }
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            Attack(
                                id = existing?.id ?: 0L,
                                epochDay = date.toEpochDay(),
                                timeMillis = toMillis(date, time),
                                quick = false,
                                mode = mode,
                                medications = meds.toList(),
                                relief = if (meds.isNotEmpty()) relief else null,
                                intensity = intensity,
                                scaleMax = scaleMax,
                                note = note.trim().ifEmpty { null },
                                locations = locations.toList(),
                                painTypes = painTypes.toList(),
                                symptoms = symptoms.toList(),
                                triggers = triggers.toList(),
                                duration = duration,
                            )
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) { Text("Сохранить") }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .then(if (!compact || (currentStep > 0 && steps.getOrNull(currentStep - 1) == Question.MEDICATION && meds.size > 3)) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (data.draft != null && (!compact || currentStep == 0)) {
                androidx.compose.material3.Card(
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Восстановлены несохранённые ответы", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onDiscardDraft) { Text("Начать заново") }
                    }
                }
            }
            // Режим берётся из настроек; переключить можно, но это не отдельный вопрос.
            if (!compact || currentStep == 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Режим:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                QuestionnaireMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m; if (compact) step = 0 },
                        label = { Text(m.title) },
                    )
                }
            }

            for (question in Question.entries) {
                if (question !in questions) continue
                if (compact && steps.getOrNull(currentStep - 1) != question) continue
                when (question) {
                    Question.TIME -> QuestionBlock(question.title) {
                        OutlinedButton(onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> minuteOfDay = h * 60 + m },
                                time.hour,
                                time.minute,
                                true,
                            ).show()
                        }) { Text(formatTime(time)) }
                    }

                    Question.MEDICATION -> QuestionBlock(question.title) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = medsAnswered && meds.isEmpty(),
                                onClick = {
                                    medsAnswered = true
                                    meds.clear()
                                    relief = null
                                },
                                label = { Text("Нет") },
                            )
                            quickMedications.forEach { name ->
                                FilterChip(
                                    selected = meds.any { it.name == name },
                                    onClick = { toggleMedication(name) },
                                    label = { Text(name) },
                                )
                            }
                            AssistChip(
                                onClick = { showMedicationDialog = true },
                                label = { Text("Выбрать или вписать…") },
                            )
                        }
                        // Количество — по желанию, прямо здесь, без отдельных окон.
                        meds.forEachIndexed { index, intake ->
                            key(intake.name) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(intake.name, modifier = Modifier.weight(1f))
                                    OutlinedTextField(
                                        value = intake.amount.orEmpty(),
                                        onValueChange = { meds[index] = intake.copy(amount = it.ifEmpty { null }) },
                                        placeholder = { Text("кол-во") },
                                        singleLine = true,
                                        modifier = Modifier.width(130.dp),
                                    )
                                }
                            }
                        }
                    }

                    Question.RELIEF -> if (showRelief) {
                        QuestionBlock(question.title) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Relief.entries.forEach { r ->
                                    FilterChip(
                                        selected = relief == r,
                                        onClick = { relief = if (relief == r) null else r },
                                        label = { Text(r.title) },
                                    )
                                }
                            }
                            if (settings.reliefAsk == ReliefAsk.BOTH) {
                                Hint("Можно не отвечать сейчас — через ${settings.reliefDelayHours} ч придёт уведомление")
                            }
                        }
                    }

                    Question.INTENSITY -> QuestionBlock(question.title) {
                        IntensityScale(
                            scaleMax = scaleMax,
                            selected = intensity,
                            onSelect = { intensity = it },
                        )
                    }

                    Question.LOCATION -> QuestionBlock(question.title) {
                        MultiChoice(AnswerOptions.LOCATIONS, locations)
                    }

                    Question.PAIN_TYPE -> QuestionBlock(question.title) {
                        MultiChoice(AnswerOptions.PAIN_TYPES, painTypes)
                    }

                    Question.SYMPTOMS -> QuestionBlock(question.title) {
                        MultiChoice(AnswerOptions.SYMPTOMS, symptoms)
                    }

                    Question.TRIGGERS -> QuestionBlock(question.title) {
                        if (compact) {
                            var factorPage by rememberSaveable { mutableIntStateOf(0) }
                            val pages = (triggerOptions + triggers).distinct().chunked(8)
                            val current = factorPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                            MultiChoice(pages.getOrNull(current).orEmpty(), triggers, onAddCustom = { showTriggerDialog = true }, includeSelectedOutsideOptions = false)
                            if (pages.size > 1) CompactPageControl(current, pages.size) { factorPage = it }
                        } else MultiChoice(triggerOptions, triggers, onAddCustom = { showTriggerDialog = true })
                    }

                    Question.DURATION -> QuestionBlock(question.title) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AnswerOptions.DURATIONS.forEach { d ->
                                FilterChip(
                                    selected = duration == d,
                                    onClick = { duration = if (duration == d) null else d },
                                    label = { Text(d) },
                                )
                            }
                        }
                    }

                    Question.NOTE -> QuestionBlock(question.title) {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("По желанию") },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            minLines = 2,
                        )
                    }
                }
            }
        }
    }

    if (showTriggerDialog) {
        AddTriggerDialog(
            onDismiss = { showTriggerDialog = false },
            onAdd = { raw ->
                showTriggerDialog = false
                scope.launch {
                    // Фактор сохраняется в настройках и сразу отмечается в этой записи.
                    val name = repo.settings.addCustomTrigger(raw)
                    if (name.isNotEmpty()) {
                        if (name !in triggerOptions) triggerOptions = triggerOptions + name
                        if (name !in triggers) triggers.add(name)
                    }
                }
            },
        )
    }

    if (showMedicationDialog) {
        MedicationDialog(
            known = knownMedications,
            selected = meds.map { it.name }.toSet(),
            onDismiss = { showMedicationDialog = false },
            onPick = { name ->
                showMedicationDialog = false
                if (name !in knownMedications) knownMedications = knownMedications + name
                if (meds.none { it.name == name }) toggleMedication(name)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiChoice(
    options: List<String>,
    selected: SnapshotStateList<String>,
    onAddCustom: (() -> Unit)? = null,
    includeSelectedOutsideOptions: Boolean = true,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        (if (includeSelectedOutsideOptions) options + selected.filter { it !in options } else options).forEach { option ->
            FilterChip(
                selected = option in selected,
                onClick = { if (option in selected) selected.remove(option) else selected.add(option) },
                label = { Text(option) },
            )
        }
        if (onAddCustom != null) {
            AssistChip(
                onClick = onAddCustom,
                label = { Text("Свой фактор") },
                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
            )
        }
    }
}

@Composable
private fun AddTriggerDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Свой фактор") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint("Что, по-вашему, могло вызвать боль? Фактор сохранится и будет в списке в следующий раз.")
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Например, «Сыр» или «Перелёт»") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(text.trim()) }, enabled = text.isNotBlank()) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun QuestionBlock(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MedicationDialog(
    known: List<String>,
    selected: Set<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var custom by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Обезболивающее") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (known.isEmpty()) {
                    Hint("Список пока пуст. Впишите название — оно сохранится.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(known) { name ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(name) }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                if (name in selected) {
                                    Icon(Icons.Default.Check, contentDescription = "Выбрано")
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text("Вписать своё") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPick(custom.trim()) },
                enabled = custom.isNotBlank(),
            ) { Text("Добавить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}
