package com.headachediary.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.headachediary.data.TestResult
import com.headachediary.data.TestType
import com.headachediary.repository
import com.headachediary.ui.formatShortDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun TestResult.date(): LocalDate = Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()).toLocalDate()

/** Legacy assessment records remain readable and exportable. No questionnaire is distributed. */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestsScreen(onBack: () -> Unit, onStart: (TestType) -> Unit) {
    val repo = LocalContext.current.repository
    val results by remember { repo.observeTests() }.collectAsState(initial = emptyList())
    ArchiveLayout(title = "Архив результатов", onBack = onBack) {
        Text(
            "Новые специализированные анкеты недоступны. Ранее сохранённые результаты и ответы остаются в дневнике и резервной копии. Здесь отображаются исходные баллы без медицинской интерпретации.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (results.isEmpty()) Text("Архив пока пуст.")
        results.forEach { result ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(result.type.title, style = MaterialTheme.typography.titleMedium)
                    Text("${formatShortDate(result.date())} · сохранённый результат: ${result.score}")
                }
            }
        }
    }
}

/** A bookmarked legacy route must not start a retired assessment. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun TestRunScreen(type: TestType, onDone: () -> Unit) {
    ArchiveLayout(title = "Анкета недоступна", onBack = onDone) {
        Text("Пройти специализированную анкету в этой версии нельзя. Ранее сохранённые результаты доступны в архиве.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveLayout(
    title: String,
    onBack: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(title) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
        })
    }) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
