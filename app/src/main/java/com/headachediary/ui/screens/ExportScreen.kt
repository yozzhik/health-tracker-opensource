package com.headachediary.ui.screens

import com.headachediary.ui.theme.LocalCompactDesign
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.headachediary.backup.AutoBackup
import com.headachediary.data.Period
import com.headachediary.data.Statistics
import com.headachediary.export.PdfReport
import com.headachediary.export.XlsxWriter
import com.headachediary.repository
import com.headachediary.ui.components.PeriodPicker
import com.headachediary.ui.formatShortDate
import com.headachediary.ui.toLocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDate

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(onBack: () -> Unit, initialPage: Int = 0) {
    val page = initialPage.coerceIn(0, 3)
    val context = LocalContext.current
    val repo = context.repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var customFrom by rememberSaveable { mutableStateOf(-1L) }
    var customTo by rememberSaveable { mutableStateOf(-1L) }
    val custom = if (customFrom >= 0 && customTo >= 0) customFrom.toLocalDate() to customTo.toLocalDate() else null
    val settings = remember { repo.settings.flow }.collectAsState(initial = null).value
    var busy by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    fun runTask(success: String, block: suspend () -> Unit) {
        scope.launch {
            busy = true
            val message = try {
                withContext(Dispatchers.IO) { block() }
                success
            } catch (e: Exception) {
                "Не получилось: ${e.message ?: "ошибка"}"
            }
            busy = false
            snackbar.showSnackbar(message)
        }
    }

    fun writeTo(uri: Uri, write: (OutputStream) -> Unit) {
        val stream = context.contentResolver.openOutputStream(uri) ?: error("Не удалось открыть файл")
        stream.use(write)
    }

    suspend fun periodData(): Pair<List<com.headachediary.data.Attack>, Statistics> {
        val (from, to) = period.range(LocalDate.now(), repo.firstDay(), custom)
        val attacks = repo.range(from.toEpochDay(), to.toEpochDay())
        val s = repo.settings.current()
        return attacks to Statistics(attacks, from, to, s.scaleMax, s.overuseDays)
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) runTask("Отчёт PDF сохранён") {
            val (attacks, stats) = periodData()
            val courses = repo.allCourses().map { it to repo.courseEffect(it) }
            val tests = repo.allTests()
            writeTo(uri) { PdfReport(attacks, stats, tests, courses).write(it) }
        }
    }
    val xlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(XLSX_MIME)
    ) { uri ->
        if (uri != null) runTask("Таблица Excel сохранена") {
            val (attacks, _) = periodData()
            writeTo(uri) { XlsxWriter.write(it, attacks) }
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) runTask("Копия дневника сохранена") {
            val json = repo.exportBackup()
            writeTo(uri) { it.write(json.toByteArray(Charsets.UTF_8)) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingImport = uri }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val message = try {
                    val summary = withContext(Dispatchers.IO) {
                        val text = context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes().toString(Charsets.UTF_8) }
                            ?: error("Не удалось открыть файл")
                        repo.importMigrebotCsv(text)
                    }
                    buildString {
                        append("Добавлено записей: ${summary.imported}")
                        if (summary.duplicates > 0) append(", уже были: ${summary.duplicates}")
                        if (summary.noPainDays > 0) append(", дней без боли пропущено: ${summary.noPainDays}")
                        if (summary.badRows > 0) append(", не удалось прочитать строк: ${summary.badRows}")
                    }
                } catch (e: Exception) {
                    "Не получилось: ${e.message ?: "ошибка"}"
                }
                busy = false
                snackbar.showSnackbar(message, withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long)
            }
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) runTask("Автокопия включена, первая копия сохранена") {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            repo.settings.setBackupFolder(uri.toString())
            repo.settings.setAutoBackup(true)
            AutoBackup.schedule(context)
            AutoBackup.runNow(context)
        }
    }

    val today = LocalDate.now().toString()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(listOf("Отчёт для врача", "Импорт и экспорт", "Импорт Migrebot", "Резервные копии")[page]) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            if (page == 0) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Отчёт для врача", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Сводка и все записи за выбранный период",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PeriodPicker(period, custom) { p, range ->
                        period = p
                        if (range != null) {
                            customFrom = range.first.toEpochDay()
                            customTo = range.second.toEpochDay()
                        }
                    }
                    Button(
                        onClick = { pdfLauncher.launch("Дневник головной боли $today.pdf") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Сохранить PDF") }
                    FilledTonalButton(
                        onClick = { xlsxLauncher.launch("Дневник головной боли $today.xlsx") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Сохранить таблицу Excel") }
                }
            }

            if (page == 1) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Весь дневник", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Данные хранятся только на телефоне. Сохраните копию, чтобы перенести " +
                            "дневник на другой телефон или не потерять его.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { backupLauncher.launch("Дневник головной боли — копия $today.json") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Экспортировать дневник") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Импортировать дневник") }
                }
            }

            if (page == 2) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Перенос из другого приложения", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Загрузите CSV-файл, выгруженный из Migrebot. Записи добавятся к дневнику, " +
                            "текущие данные не удаляются; повторный импорт не создаёт дубликатов.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = {
                            csvLauncher.launch(
                                arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/csv", "*/*")
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Импорт из Migrebot (CSV)") }
                }
            }

            if (settings != null && (page == 3)) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Автоматическая копия", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Раз в неделю сохранять копию дневника в выбранную папку на телефоне. Хранятся 5 последних копий.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = settings.autoBackup,
                                    role = Role.Switch,
                                    onValueChange = { on ->
                                        if (on && settings.backupFolderUri == null) {
                                            folderLauncher.launch(null)
                                        } else {
                                            scope.launch {
                                                repo.settings.setAutoBackup(on)
                                                if (on) AutoBackup.schedule(context) else AutoBackup.cancel(context)
                                            }
                                        }
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Каждую неделю", Modifier.weight(1f))
                            Switch(checked = settings.autoBackup, onCheckedChange = null)
                        }
                        if (settings.backupFolderUri != null) {
                            Text("Папка: ${AutoBackup.folderName(context, settings.backupFolderUri) ?: "недоступна"}")
                            if (settings.lastBackupMillis > 0) {
                                Text(
                                    "Последняя копия: ${formatShortDate(java.time.Instant.ofEpochMilli(settings.lastBackupMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate())}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { folderLauncher.launch(null) }, enabled = !busy) {
                                    Text("Сменить папку")
                                }
                                OutlinedButton(
                                    onClick = { runTask("Копия сохранена") { AutoBackup.runNow(context) } },
                                    enabled = !busy,
                                ) { Text("Копия сейчас") }
                            }
                        }
                    }
                }
            }
        }
    }

    val importUri = pendingImport
    if (importUri != null) {
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Заменить дневник?") },
            text = { Text("Все текущие записи будут заменены данными из файла.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        busy = true
                        val message = try {
                            val count = withContext(Dispatchers.IO) {
                                val json = context.contentResolver.openInputStream(importUri)
                                    ?.use { it.readBytes().toString(Charsets.UTF_8) }
                                    ?: error("Не удалось открыть файл")
                                repo.importBackup(json)
                            }
                            "Импортировано записей: $count"
                        } catch (e: Exception) {
                            "Не получилось: ${e.message ?: "ошибка"}"
                        }
                        busy = false
                        snackbar.showSnackbar(message)
                    }
                }) { Text("Заменить") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("Отмена") }
            },
        )
    }
}
