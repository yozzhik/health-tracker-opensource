package com.headachediary.ui.screens

import android.app.DatePickerDialog
import androidx.compose.runtime.saveable.rememberSaveable
import com.headachediary.ui.theme.LocalCompactDesign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.headachediary.data.Course
import com.headachediary.data.CourseEffect
import com.headachediary.repository
import com.headachediary.ui.formatShortDate
import com.headachediary.ui.toLocalDate
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoursesScreen(onBack: () -> Unit) {
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    val courses by remember { repo.observeCourses() }.collectAsState(initial = emptyList())
    val compact = LocalCompactDesign.current
    var page by rememberSaveable { mutableStateOf(0) }
    val current = page.coerceIn(0, (courses.size - 1).coerceAtLeast(0))
    var effects by remember { mutableStateOf<Map<Long, CourseEffect>>(emptyMap()) }
    var editing by remember { mutableStateOf<Course?>(null) }

    LaunchedEffect(courses) {
        effects = courses.associate { it.id to repo.courseEffect(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Профилактическое лечение") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = Course(name = "", startDay = LocalDate.now().toEpochDay()) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Добавить курс") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .then(if (!compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Ежедневные препараты, назначенные врачом для профилактики приступов. " +
                    "Они учитываются отдельно от обезболивающих: здесь видно, стало ли меньше дней с болью.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (courses.isEmpty()) Text("Курсов пока нет.")
            if (compact && courses.size > 1) CompactPageControl(current, courses.size) { page = it }
            (if (compact) listOfNotNull(courses.getOrNull(current)) else courses).forEach { course ->
                CourseCard(
                    course = course,
                    effect = effects[course.id],
                    onEdit = { editing = course },
                    onFinish = {
                        scope.launch { repo.saveCourse(course.copy(endDay = LocalDate.now().toEpochDay())) }
                    },
                )
            }
            Text("") // место под кнопку
        }
    }

    editing?.let { course ->
        CourseDialog(
            initial = course,
            onDismiss = { editing = null },
            onSave = { updated ->
                editing = null
                scope.launch { repo.saveCourse(updated) }
            },
            onDelete = if (course.id != 0L) {
                {
                    editing = null
                    scope.launch { repo.deleteCourse(course.id) }
                }
            } else {
                null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseCard(course: Course, effect: CourseEffect?, onEdit: () -> Unit, onFinish: () -> Unit) {
    Card(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                course.name + (course.dose?.let { " — $it" } ?: ""),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "С ${formatShortDate(course.startDay.toLocalDate())}" +
                    (course.endDay?.let { " по ${formatShortDate(it.toLocalDate())}" } ?: " — продолжается"),
            )
            CourseEffectText(effect)
            if (course.endDay == null) {
                TextButton(onClick = onFinish) { Text("Завершить курс сегодня") }
            }
        }
    }
}

@Composable
fun CourseEffectText(effect: CourseEffect?) {
    if (effect == null) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        effect.duringDays < 14 -> Text(
            "Эффект можно будет оценить через 2 недели приёма.",
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        else -> {
            val before = effect.beforePer30?.let { "%.1f".format(it) } ?: "нет данных"
            val during = effect.duringPer30?.let { "%.1f".format(it) } ?: "нет данных"
            Text("Дней с болью в месяц: до курса — $before, на курсе — $during")
            val b = effect.beforePer30
            val d = effect.duringPer30
            if (b != null && d != null && b > 0f) {
                val change = ((d - b) / b * 100).toInt()
                Text(
                    when {
                        change <= -50 -> "Меньше на ${-change}% — заметное улучшение"
                        change < 0 -> "Меньше на ${-change}%"
                        change == 0 -> "Без изменений"
                        else -> "Больше на $change%"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
        }
    }
}

@Composable
private fun CourseDialog(
    initial: Course,
    onDismiss: () -> Unit,
    onSave: (Course) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var dose by remember { mutableStateOf(initial.dose.orEmpty()) }
    var start by remember { mutableStateOf(initial.startDay.toLocalDate()) }
    var end by remember { mutableStateOf(initial.endDay?.toLocalDate()) }

    fun pickDate(current: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Новый курс" else "Курс") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Препарат") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = it },
                    label = { Text("Доза (по желанию)") },
                    placeholder = { Text("например, 25 мг вечером") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { pickDate(start) { start = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Начало: ${formatShortDate(start)}")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate(end ?: LocalDate.now()) { end = it } }, modifier = Modifier.weight(1f)) {
                        Text(end?.let { "Конец: ${formatShortDate(it)}" } ?: "Конец: продолжается")
                    }
                    if (end != null) TextButton(onClick = { end = null }) { Text("Сбросить") }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Удалить курс") }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            dose = dose.trim().ifEmpty { null },
                            startDay = start.toEpochDay(),
                            endDay = end?.takeIf { !it.isBefore(start) }?.toEpochDay(),
                        )
                    )
                },
                enabled = name.isNotBlank(),
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
