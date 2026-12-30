package com.headachediary.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.headachediary.ui.theme.LocalCompactDesign
import com.headachediary.telegram.CrashReporter
import com.headachediary.telegram.Feedback
import com.headachediary.telegram.UpdateInfo
import com.headachediary.telegram.Updater
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data object UpToDate : UpdateUi
    data class Available(val info: UpdateInfo) : UpdateUi
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateUi
    data class Ready(val info: UpdateInfo, val file: File) : UpdateUi
    data class Failed(val message: String) : UpdateUi
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val compact = LocalCompactDesign.current
    var page by rememberSaveable { mutableStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var canInstall by remember { mutableStateOf(Updater.canInstall(context)) }
    var installing by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canInstall = Updater.canInstall(context) }
    var update by remember {
        mutableStateOf<UpdateUi>(Updater.available.value?.let { UpdateUi.Available(it) } ?: UpdateUi.Idle)
    }
    var message by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    var includeDevice by rememberSaveable { mutableStateOf(false) }
    var crashPreview by remember { mutableStateOf<String?>(null) }
    var licensePreview by remember { mutableStateOf<String?>(null) }

    fun checkUpdates() {
        update = UpdateUi.Checking
        scope.launch {
            update = try {
                Updater.check()?.let { UpdateUi.Available(it) } ?: UpdateUi.UpToDate
            } catch (e: Exception) {
                UpdateUi.Failed(e.message ?: "Нет связи")
            }
        }
    }

    fun download(info: UpdateInfo) {
        update = UpdateUi.Downloading(info, 0f)
        scope.launch {
            update = try {
                val file = Updater.download(context, info) { p -> update = UpdateUi.Downloading(info, p) }
                UpdateUi.Ready(info, file)
            } catch (e: Exception) {
                UpdateUi.Failed(e.message ?: "Не удалось скачать")
            }
        }
    }

    licensePreview?.let { text ->
        AlertDialog(
            onDismissRequest = { licensePreview = null },
            title = { Text("Лицензии и исходный код") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
            confirmButton = { TextButton(onClick = { licensePreview = null }) { Text("Закрыть") } },
        )
    }

    crashPreview?.let { report ->
        AlertDialog(
            onDismissRequest = { crashPreview = null },
            title = { Text("Отчёт о сбое") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text("Проверьте текст перед отправкой. Не передавайте медицинские и личные данные."); Text(report) } },
            confirmButton = { TextButton(onClick = { Feedback.shareText(context, report); crashPreview = null }) { Text("Поделиться") } },
            dismissButton = { TextButton(onClick = { crashPreview = null }) { Text("Закрыть") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("О приложении") },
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
                .then(if (!compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (compact) CompactPageControl(page, 2) { page = it }
            if (!compact || page == 0) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Дневник головной боли", style = MaterialTheme.typography.titleMedium)
                    Text("Версия ${Updater.currentVersionName} (сборка ${Updater.currentVersionCode})")
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                listOf("SOURCE-URL.txt", "APP-NOTICE.md", "GPL-3.0.txt", "Apache-2.0.txt", "FONT-NOTICES.txt", "Manrope-OFL.txt", "Unbounded-OFL.txt").joinToString("\n\n") { name ->
                                    context.assets.open("licenses/$name").bufferedReader().use { it.readText() }
                                }
                            }.onSuccess { licensePreview = it }.onFailure { scope.launch { snackbar.showSnackbar("Не удалось открыть лицензии") } }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Лицензии и исходный код") }


                    if (!Updater.isConfigured) {
                        Muted("Канал обновлений пока не настроен.")
                        return@Column
                    }

                    when (val u = update) {
                        UpdateUi.Idle -> Unit
                        UpdateUi.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        UpdateUi.UpToDate -> Muted("У вас последняя версия.")
                        is UpdateUi.Failed -> Muted("Не получилось: ${u.message}")
                        is UpdateUi.Available -> {
                            Text("Доступна версия ${u.info.versionName}", style = MaterialTheme.typography.titleSmall)
                            if (u.info.notes.isNotEmpty()) Muted("Что нового: ${u.info.notes}")
                        }
                        is UpdateUi.Downloading -> {
                            Text("Скачивание версии ${u.info.versionName}…")
                            LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
                        }
                        is UpdateUi.Ready -> Text("Версия ${u.info.versionName} скачана")
                    }

                    when (val u = update) {
                        is UpdateUi.Available -> Button(
                            onClick = { download(u.info) },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) { Text("Скачать и установить") }
                        is UpdateUi.Ready -> Button(
                            onClick = {
                                if (!installing) scope.launch {
                                    installing = true
                                    try {
                                        if (Updater.canInstall(context)) Updater.install(context, u.file, u.info)
                                        else Updater.openInstallPermissionSettings(context)
                                    } catch (e: Exception) {
                                        update = UpdateUi.Failed(e.message ?: "Не удалось открыть установщик")
                                    } finally {
                                        installing = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            Text(if (canInstall) "Установить" else "Разрешить установку")
                        }
                        UpdateUi.Checking, is UpdateUi.Downloading -> Unit
                        else -> FilledTonalButton(
                            onClick = { checkUpdates() },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) { Text("Проверить обновления") }
                    }
                    if (update is UpdateUi.Ready && !canInstall) {
                        Muted("Android попросит разрешить установку из этого приложения — включите переключатель и вернитесь.")
                    }
                }
            }

            if (!compact || page == 1) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Обратная связь", style = MaterialTheme.typography.titleMedium)
                    Muted("Напишите отзыв, затем сами выберите приложение и получателя. Не включайте медицинские и личные данные без необходимости.")
                    OutlinedTextField(
                        value = message,
                        onValueChange = { if (it.length <= Feedback.MAX_LENGTH) message = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Сообщение") },
                        minLines = 4,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    OutlinedTextField(
                        value = contact,
                        onValueChange = { contact = it.take(100) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Как с вами связаться (по желанию)") },
                        placeholder = { Text("@ник в Telegram или телефон") },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = includeDevice, onValueChange = { includeDevice = it }, role = Role.Switch),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Приложить модель телефона и версию Android", Modifier.weight(1f).padding(end = 8.dp))
                        Switch(checked = includeDevice, onCheckedChange = null)
                    }
                    Button(
                        onClick = {
                            runCatching { Feedback.share(context, message, contact, includeDevice) }.onFailure { scope.launch { snackbar.showSnackbar("Не удалось открыть меню обмена") } }
                        },
                        enabled = message.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Поделиться отзывом") }
                    FilledTonalButton(
                        onClick = { scope.launch { val report = CrashReporter.pendingReport(context); if (report != null) crashPreview = report else snackbar.showSnackbar("Сохранённого отчёта нет") } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Посмотреть отчёт о сбое") }
                }
            }
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
