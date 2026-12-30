package com.headachediary.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).selectableGroup(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Category.entries.forEach { item ->
                    val selected = item == category
                    val scheme = MaterialTheme.colorScheme
                    Box(
                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .selectable(selected, role = Role.Tab) { category = item },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(item.label, style = MaterialTheme.typography.labelLarge,
                            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                            modifier = Modifier.background(if (selected) scheme.primary else Color.Transparent,
                                RoundedCornerShape(18.dp)).padding(horizontal = 9.dp, vertical = 8.dp))
                    }
                }
            }
            if (compact) CompactPageControl(page, widgets.size) { page = it }
            key(category, page) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    item {
                        Text(if (supportsPin) "В галерее — пример, на экране — ваши данные."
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
    val title = stringResource(kind.title)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = minOf(maxWidth - 28.dp, (kind.columns * 78 - 8).dp)
        val height = when (kind.rows) {
            1 -> 82.dp
            2 -> 168.dp
            else -> 322.dp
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
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    val extra = if (count > 0) "  ·  На экране $count" else if (kind.isNew) "  ·  Новый" else ""
                    Text("${kind.columns} × ${kind.rows}$extra", style = MaterialTheme.typography.labelMedium, color = muted)
                }
                if (canPin) {
                    Button(onClick = { pin(preview) },
                        modifier = Modifier.semantics { contentDescription = "Добавить виджет «$title»" },
                        contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        if (configuration.fontScale < 1.25f && this@BoxWithConstraints.maxWidth >= 314.dp) {
                            Spacer(Modifier.width(4.dp))
                            Text("Добавить")
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(height + 36.dp).clip(RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center) {
                PreviewBackdrop(Modifier.matchParentSize())
                Box(Modifier.size(width, height).shadow(7.dp, RoundedCornerShape(24.dp)),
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
            }
            Text(stringResource(kind.description), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}

/** Спокойный фон отделяет границы виджета от фона галереи в обеих темах. */
@Composable
private fun PreviewBackdrop(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.linearGradient(listOf(Color(0xFFDCE4EF), Color(0xFFBCD7DA), Color(0xFFA3CAC4))))
        fun ridge(start: Float, end: Float, control: Float, color: Color) {
            val shape = Path().apply {
                moveTo(0f, h * start)
                cubicTo(w * .3f, h * control, w * .61f, h * (1f - control), w, h * end)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(shape, color)
        }
        ridge(.21f, .8f, .02f, Color(0x507E9FB6))
        ridge(.83f, .23f, .98f, Color(0x5D548E89))
        ridge(.54f, .79f, .34f, Color(0x35306470))
    }
}
