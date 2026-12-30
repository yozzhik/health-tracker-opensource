package com.headachediary.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.headachediary.data.AppSettings
import com.headachediary.data.Attack
import com.headachediary.data.MedIntake
import com.headachediary.ui.theme.LocalCompactDesign
import com.headachediary.widget.Category
import com.headachediary.widget.WidgetData
import com.headachediary.widget.WidgetKind
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Галерея и системное окно закрепления никогда не получают реальные записи дневника.
private fun example(today: LocalDate): WidgetData {
    val entries = listOf(30, 25, 21, 19, 16, 12, 9, 4, 0).mapIndexed { i, back ->
        val date = today.minusDays(back.toLong())
        Attack(
            epochDay = date.toEpochDay(),
            timeMillis = date.atTime(8, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            quick = false, intensity = listOf(2, 4, 7, 9, 5)[i % 5], scaleMax = 10,
            medications = if (i % 2 == 0) listOf(MedIntake("Пример")) else emptyList(),
        )
    }
    return WidgetData(today, entries, AppSettings(), entries.last(), entries.first().epochDay)
}

private const val PIN_HELP = "Удерживайте пустое место на рабочем столе, откройте «Виджеты» и выберите дневник."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val supportsPin = manager.isRequestPinAppWidgetSupported
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val compact = LocalCompactDesign.current
    var category by rememberSaveable { mutableStateOf(Category.ALL) }
    var page by rememberSaveable(category) { mutableIntStateOf(0) }
    val widgets = remember(category) {
        WidgetKind.entries.filter { category == Category.ALL || category == it.category || category == Category.NEW && it.isNew }
    }
    val today = LocalDate.now()
    val data = remember(today) { example(today) }
    var counts by remember { mutableStateOf(emptyMap<WidgetKind, Int>()) }
    LaunchedEffect(owner, manager) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            counts = withContext(Dispatchers.IO) {
                WidgetKind.entries.associateWith { manager.getAppWidgetIds(ComponentName(context, it.receiver)).size }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Виджеты") }, navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { item ->
                    FilterChip(selected = category == item, onClick = { category = item },
                        label = { Text(item.label) }, shape = RoundedCornerShape(18.dp))
                }
            }
            if (compact) CompactPageControl(page, widgets.size) { page = it }
            key(category, page) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item {
                        Text(if (supportsPin) "На примерах — вымышленные записи. На рабочем столе видны ваши данные."
                            else "Примеры с вымышленными записями. $PIN_HELP",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val visible = if (compact) listOf(widgets[page.coerceIn(widgets.indices)]) else widgets
                    items(visible, key = { it.name }) { kind ->
                        GalleryCard(kind, data, counts[kind] ?: 0, supportsPin) { preview ->
                            val extras = Bundle().apply {
                                if (preview != null) putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview)
                            }
                            val sent = runCatching {
                                manager.requestPinAppWidget(ComponentName(context, kind.receiver), extras, null)
                            }.getOrDefault(false)
                            if (!sent) scope.launch { snackbar.showSnackbar(PIN_HELP) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
private fun GalleryCard(
    kind: WidgetKind, data: WidgetData, count: Int, canPin: Boolean, pin: (RemoteViews?) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
            val width = minOf(maxWidth, (kind.columns * 84).dp)
            val height = when (kind.rows) {
                1 -> 86.dp
                2 -> 134.dp
                else -> 270.dp
            }
            val size = DpSize(width, height)
            val renderer = remember(kind) { GlanceRemoteViews() }
            var preview by remember(kind, size, configuration, data) { mutableStateOf<RemoteViews?>(null) }
            var failed by remember(kind, size, configuration, data) { mutableStateOf(false) }
            LaunchedEffect(kind, size, configuration, data) {
                try {
                    preview = withContext(Dispatchers.Default) {
                        renderer.compose(context, size) { kind.Preview(data) }.remoteViews
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(kind.title), style = MaterialTheme.typography.titleMedium)
                        val extra = if (count > 0) "  ·  На экране $count" else if (kind.isNew) "  ·  Новый" else ""
                        Text("${kind.columns} × ${kind.rows}$extra", style = MaterialTheme.typography.labelMedium,
                            color = if (count > 0 || kind.isNew) MaterialTheme.colorScheme.primary else muted)
                    }
                    if (canPin) FilledTonalButton(onClick = { pin(preview) },
                        contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Добавить")
                    }
                }
                Box(Modifier.align(Alignment.CenterHorizontally).size(width, height).clip(RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center) {
                    val views = preview
                    when {
                        failed -> Text("Предпросмотр недоступен", color = muted)
                        views == null -> CircularProgressIndicator(Modifier.size(24.dp))
                        else -> key(views) {
                            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    try {
                                        addView(views.apply(ctx, this), FrameLayout.LayoutParams(-1, -1))
                                    } catch (_: RuntimeException) {
                                        post { failed = true }
                                    }
                                }
                            })
                        }
                    }
                }
                Text(stringResource(kind.description), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
}
