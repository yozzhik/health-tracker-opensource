package com.headachediary.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.headachediary.data.*
import com.headachediary.ui.formatShortDate
import com.headachediary.ui.formatTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
internal fun EntryLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryChoices(options: List<String>, selected: List<String>, onToggle: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        (options + selected).distinct().forEach { label ->
            FilterChip(selected = label in selected,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ), onClick = { onToggle(label) }, label = { Text(label) })
        }
    }
}

@Composable
internal fun EntryInput(
    title: String, value: String, modifier: Modifier = Modifier, multiline: Boolean = false,
    onValue: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value, onValue, modifier.fillMaxWidth(), label = { Text(title) }, singleLine = !multiline,
        maxLines = if (multiline) 4 else 1, shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MedicineFields(
    d: QuestionnaireDraft, options: MedicationOptions, showRelief: Boolean, change: (QuestionnaireDraft) -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val drugFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(typing) { if (typing) drugFocus.requestFocus() }
    val names = remember(options) {
        (listOfNotNull(options.mostFrequent, options.previous) + options.all).distinctBy { it.lowercase() }
    }
    val selected = d.medications
    val hasMedicine = selected.isNotEmpty() || d.newMedicine.isNotBlank()
    EntryLabel("Обезболивающее")
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        FilterChip(selected = d.medsAnswered && !hasMedicine, onClick = {
            change(d.copy(medsAnswered = true, medications = emptyList(), relief = null, newMedicine = ""))
            typing = false
        }, label = { Text("Нет") })
        names.filterNot { name -> selected.any { name.equals(it.name, true) } }.take(if (more) names.size else 2).forEach { name ->
            FilterChip(selected = false,
                onClick = { change(d.withMedicine(name, options.lastAmounts[name])) },
                label = { Text(name) })
        }
        if (names.count { name -> selected.none { name.equals(it.name, true) } } > 2) AssistChip(onClick = { more = !more }, label = { Text(if (more) "Скрыть" else "Все") })
        if (d.newMedicine.isEmpty()) AssistChip(onClick = { typing = !typing },
            label = { Text(if (typing) "Отмена" else "+ Препарат") })
    }
    selected.forEachIndexed { index, medicine ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(true, { change(d.withoutMedicine(index)) }, label = { Text(medicine.name + " ×") },
                modifier = Modifier.weight(1.25f))
            EntryInput("Количество", medicine.amount.orEmpty(), Modifier.weight(1f)) { amount ->
                change(d.copy(medications = selected.mapIndexed { i, med ->
                    if (index == i) med.copy(amount = amount.ifBlank { null }) else med
                }))
            }
        }
    }
    if (typing || d.newMedicine.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EntryInput("Название препарата", d.newMedicine, Modifier.weight(1f).focusRequester(drugFocus)) {
                change(d.copy(newMedicine = it, relief = d.relief.takeIf { _ -> it.isNotBlank() || selected.isNotEmpty() }))
            }
            TextButton(onClick = {
                focus.clearFocus()
                val added = medicationNamesFromInput(d.newMedicine).fold(d) { entry, name -> entry.withMedicine(name) }
                change(added.copy(newMedicine = ""))
                typing = false
            }, enabled = d.newMedicine.isNotBlank()) { Text("Добавить") }
        }
    }
    if (hasMedicine && showRelief) {
        EntryLabel("Помогло?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Relief.entries.forEach { reply ->
                FilterChip(reply == d.relief, { change(d.copy(relief = reply.takeUnless { it == d.relief })) },
                    label = { Text(reply.title) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EntryMoment(
    date: LocalDate, minute: Int, allowTime: Boolean, invalid: Boolean, live: Boolean, onInvalid: (Boolean) -> Unit,
    onChange: (LocalDate, Int) -> Unit,
) {
    val today = LocalDate.now()
    var picker by remember { mutableStateOf("") }
    val time = if (live) LocalTime.now().withSecond(0).withNano(0) else LocalTime.ofSecondOfDay(minute * 60L)
    val todayLabel = when (date) {
        today -> "Сегодня, ${formatShortDate(date)}"
        today.minusDays(1) -> "Вчера, ${formatShortDate(date)}"
        else -> "${formatShortDate(date)} ${date.year}"
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = { picker = if (picker == "date") "" else "date" },
            modifier = Modifier.weight(1f).heightIn(min = 46.dp), enabled = !invalid,
            contentPadding = PaddingValues(8.dp), shape = RoundedCornerShape(15.dp),
        ) { Text("▾  $todayLabel") }
        if (allowTime) FilledTonalButton(
            onClick = { if (!invalid) picker = if (picker == "time") "" else "time" },
            modifier = Modifier.heightIn(min = 46.dp), contentPadding = PaddingValues(horizontal = 15.dp),
            shape = RoundedCornerShape(15.dp),
        ) { Text(if (live) "▾  Сейчас" else "▾  ${formatTime(time)}") }
    }
    if (picker == "date") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(today to "Сегодня", today.minusDays(1) to "Вчера").forEach { (day, label) ->
                FilterChip(date == day, { onChange(day, minute); picker = "" }, label = { Text(label) })
            }
        }
        val zone = ZoneOffset.UTC
        val initial = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial, selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                utcTimeMillis <= today.atStartOfDay(zone).toInstant().toEpochMilli()
        })
        DatePicker(state, title = null, headline = null, showModeToggle = false)
        LaunchedEffect(state.selectedDateMillis) {
            val value = state.selectedDateMillis
            if (value != null && value != initial) {
                onChange(Instant.ofEpochMilli(value).atZone(zone).toLocalDate(), minute)
                picker = ""
            }
        }
    }
    if (picker == "time") {
        var hour by remember { mutableStateOf(time.hour.toString().padStart(2, '0')) }
        var minutes by remember { mutableStateOf(time.minute.toString().padStart(2, '0')) }
        fun update() {
            val value = clockMinute(hour, minutes)
            onInvalid(value == null)
            if (value != null) onChange(date, value)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0L to "Сейчас", 30L to "−30 мин", 60L to "−1 час").forEach { (offset, title) ->
                AssistChip(onClick = {
                    val point = if (offset == 0L) LocalDateTime.now() else date.atTime(time).minusMinutes(offset)
                    onInvalid(false)
                    onChange(point.toLocalDate(), point.hour * 60 + point.minute)
                    picker = ""
                }, label = { Text(title) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val numeric = KeyboardOptions(keyboardType = KeyboardType.Number)
            OutlinedTextField(hour, { hour = it.filter(Char::isDigit).take(2); update() },
                Modifier.weight(1f), label = { Text("Часы") }, singleLine = true, keyboardOptions = numeric)
            Text("∶")
            OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(2); update() },
                Modifier.weight(1f), label = { Text("Мин") }, singleLine = true, keyboardOptions = numeric)
            TextButton(onClick = { picker = "" }, enabled = !invalid) { Text("Готово") }
        }
    }
}
