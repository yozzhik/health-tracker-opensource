package com.headachediary.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import com.headachediary.ui.theme.LocalCompactDesign
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.headachediary.data.Attack
import com.headachediary.data.medicationNames
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.formatFullDate
import com.headachediary.ui.formatTime
import com.headachediary.ui.toLocalDate
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(
    day: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    val attacks by remember(day) { repo.observeDay(day) }.collectAsState(initial = null)
    var confirmDelete by remember { mutableStateOf(false) }
    val list = attacks
    val compact = LocalCompactDesign.current
    var page by rememberSaveable(day) { mutableStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(formatFullDate(day.toLocalDate())) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (!list.isNullOrEmpty()) {
                        IconButton(onClick = { onEdit(list.last().id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Изменить")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить день")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Добавить приступ") },
            )
        },
    ) { padding ->
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                Text("За этот день записей нет")
            }
            compact -> {
                val current = page.coerceIn(0, list.lastIndex)
                Column(Modifier.padding(padding).fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (list.size > 1) CompactPageControl(current, list.size) { page = it }
                    AttackCard(list[current], onClick = { onEdit(list[current].id) })
                }
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Приступы: " + list.joinToString { formatTime(it.timeMillis) },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(list, key = { it.id }) { attack ->
                    AttackCard(attack, onClick = { onEdit(attack.id) })
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить записи за день?") },
            text = { Text("Все приступы за этот день будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        repo.deleteDay(day)
                        onBack()
                    }
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttackCard(attack: Attack, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(DiaryColors.forDay(listOf(attack)))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Приступ в ${formatTime(attack.timeMillis)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (attack.quick) {
                Text("Быстрая запись без опросника.")
                if (attack.intensity != null && attack.scaleMax != null) {
                    Text("Сила боли: ${attack.intensity} из ${attack.scaleMax}")
                }
                if (attack.medications.isNotEmpty()) Text("Обезболивающее: ${attack.medicationNames}")
                attack.note?.let { Text("Заметка: $it") }
                Text(
                    "Нажмите, чтобы заполнить опросник подробно.",
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else {
                if (attack.intensity != null && attack.scaleMax != null) {
                    Text("Сила боли: ${attack.intensity} из ${attack.scaleMax}")
                }
                Text(
                    "Обезболивающее: " +
                        attack.medicationNames.ifEmpty { "не принимали" }
                )
                if (attack.medications.isNotEmpty()) {
                    Text("Помогло: ${attack.relief?.title ?: "пока не ответили"}")
                }
                Detail("Где болит", attack.locations)
                Detail("Характер", attack.painTypes)
                Detail("Симптомы", attack.symptoms)
                Detail("Причины", attack.triggers)
                attack.duration?.let { Text("Длительность: $it") }
                Text(
                    "Режим опроса: ${attack.mode.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                attack.note?.let { Text("Заметка: $it") }
            }
        }
    }
}

@Composable
private fun Detail(label: String, values: List<String>) {
    if (values.isNotEmpty()) Text("$label: ${values.joinToString()}")
}
