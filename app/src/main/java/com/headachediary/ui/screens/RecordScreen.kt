package com.headachediary.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.headachediary.data.AppSettings
import com.headachediary.data.medicationNamesFromInput
import com.headachediary.data.recordEntry
import com.headachediary.data.toggleMedication
import com.headachediary.repository
import com.headachediary.ui.RU
import com.headachediary.ui.components.IntensityScale
import com.headachediary.ui.components.Panel
import com.headachediary.ui.components.ScreenHeader
import com.headachediary.ui.formatTime
import com.headachediary.ui.toMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val recordDayMonth = DateTimeFormatter.ofPattern("d MMMM", RU)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(onEditAttack: (Long) -> Unit) {
    val context = LocalContext.current
    val repo = context.repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by remember(repo) { repo.settings.flow }.collectAsState(initial = AppSettings())
    val today = LocalDate.now()
    var selectedDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var minute by rememberSaveable { mutableIntStateOf(-1) }
    var intensity by rememberSaveable { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    var medication by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var known by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(repo) {
        val options = withContext(Dispatchers.Default) { repo.medicationOptions() }
        known = (known + listOfNotNull(options.mostFrequent, options.previous) + options.all).distinct()
    }
    var pickDay by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf(false) }
    val date = LocalDate.ofEpochDay(selectedDay)
    val time = if (minute < 0) null else LocalTime.of(minute / 60, minute % 60)
    val rating = intensity.takeIf { it in 1..settings.scaleMax }

    fun save() {
        if (saving || justSaved) return
        focus.clearFocus()
        val timestamp = toMillis(date, time ?: LocalTime.now())
        snackbar.currentSnackbarData?.dismiss()
        if (timestamp > System.currentTimeMillis()) {
            scope.launch { snackbar.showSnackbar("Выберите время не позже текущего") }
            return
        }
        val entry = recordEntry(selectedDay, timestamp, settings.scaleMax, intensity,
            medication, note, settings.defaultMode)
        saving = true
        scope.launch {
            val id = try {
                repo.save(entry)
            } finally {
                saving = false
            }
            selectedDay = LocalDate.now().toEpochDay()
            minute = -1
            intensity = 0
            known = (entry.medications.map { it.name } + known).distinct()
            medication = ""
            note = ""
            justSaved = true
            launch { delay(650); justSaved = false }
            val result = snackbar.showSnackbar(
                "Запись сохранена", actionLabel = "Изменить", duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onEditAttack(id)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val availableHeight = maxHeight
        val split = maxWidth >= 560.dp
        val dense = availableHeight < 610.dp || LocalDensity.current.fontScale > 1.2f
        val short = availableHeight < 530.dp
        val inset = if (dense) 12.dp else 20.dp
        val whenFields: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = when (date) {
                    today -> "Сегодня, ${recordDayMonth.format(date)}"
                    else -> "${recordDayMonth.format(date)} ${date.year}"
                }
                EntryField("Дата", label, Modifier.weight(1.7f), !saving, dense) { pickDay = true }
                EntryField("Время", time?.let { formatTime(it) } ?: "Сейчас", Modifier.weight(1f), !saving, dense) {
                    val initial = time ?: LocalTime.now()
                    TimePickerDialog(context, { _, h, m -> minute = h * 60 + m }, initial.hour, initial.minute, true).show()
                }
            }
        }
        val pain: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(if (dense) 0.dp else 8.dp)) {
                Text("Сила боли", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                IntensityScale(
                    scaleMax = settings.scaleMax, selected = rating,
                    onSelect = { if (!saving) intensity = if (it == rating) 0 else it },
                    compact = dense, showLabels = !short,
                )
            }
        }
        val tiny = availableHeight < 360.dp
        val showSuggestions = if (split) availableHeight >= 310.dp else availableHeight >= (if (settings.scaleMax > 5) 490.dp else 435.dp)
        val medicationField: @Composable () -> Unit = {
            Column {
                OutlinedTextField(
                    value = medication,
                    onValueChange = { medication = it },
                    enabled = !saving,
                    label = { Text("Обезболивающее") },
                    placeholder = { Text("Название препарата") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next,
                    ),
                )
                if (showSuggestions && known.isNotEmpty()) {
                    val names = remember(medication) { medicationNamesFromInput(medication) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        known.take(2).forEach { name ->
                            FilterChip(
                                selected = names.any { it.equals(name, ignoreCase = true) },
                                onClick = { medication = toggleMedication(medication, name) },
                                enabled = !saving,
                                modifier = Modifier.weight(1f, fill = false),
                                label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }
        }
        val comment: @Composable () -> Unit = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                enabled = !saving,
                label = { Text("Заметка") },
                placeholder = { Text("Что важно запомнить?") },
                singleLine = dense,
                minLines = if (dense) 1 else 2,
                maxLines = if (dense) 1 else 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
        }

        val submit: @Composable () -> Unit = {
            Button(
                onClick = { save() },
                enabled = !saving && !justSaved,
                modifier = Modifier.fillMaxWidth().height(if (dense) 48.dp else 56.dp),
            ) {
                Text(if (saving) "Сохраняем…" else "Сохранить запись", maxLines = 1)
            }
        }
        Column(Modifier.fillMaxSize()) {
            if (!short) ScreenHeader(title = "Запись", subtitle = if (dense) null else "Как вы себя чувствуете?")
            Panel(
                modifier = Modifier.weight(1f)
                    .then(if (short) Modifier.statusBarsPadding() else Modifier)
                    .padding(horizontal = if (dense) 12.dp else 16.dp, vertical = if (short) 4.dp else 12.dp),
                contentPadding = if (short) 8.dp else inset,
            ) {
                if (split) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                            if (availableHeight >= 250.dp) whenFields()
                            if (availableHeight >= 200.dp) pain()
                            if (availableHeight < 250.dp) submit()
                        }
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                            medicationField()
                            comment()
                            if (availableHeight >= 250.dp) submit()
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        if (!tiny) whenFields()
                        if (availableHeight >= (if (settings.scaleMax > 5) 390.dp else 330.dp)) pain()
                        if (!dense && availableHeight >= 650.dp) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        medicationField()
                        comment()
                        submit()
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp))
    }

    if (pickDay) {
        val zone = java.time.ZoneOffset.UTC
        val todayMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(zone).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDay = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        pickDay = false
                        state.selectedDateMillis?.let { ms ->
                            selectedDay = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
                        }
                    },
                ) { Text("Выбрать") }
            },
            dismissButton = { TextButton(onClick = { pickDay = false }) { Text("Отмена") } },
        ) {
            DatePicker(state = state, title = { Text("За какой день?", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun EntryField(
    title: String, value: String, modifier: Modifier, enabled: Boolean, dense: Boolean, onClick: () -> Unit,
) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (dense) 10.dp else 14.dp, vertical = if (dense) 7.dp else 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
