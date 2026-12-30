package com.headachediary.widget

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import com.headachediary.notifications.QuickQuiz
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Сколько секунд после «ГБ» можно отменить запись. */
private val LevelKey = ActionParameters.Key<Int>("intensityLevel")

const val UNDO_WINDOW_MS = 10_000L

/** Кнопка «Быстрая запись»: фиксирует головную боль без опросника. */
class QuickGbWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val today = LocalDate.now().toEpochDay()
        val initial = repo.range(today, today)
        provideContent {
            val entries by remember { repo.observeDay(today) }.collectAsState(initial)
            val undo by remember { repo.settings.undoFlow }.collectAsState(initial = null)
            val canUndo = undo?.let { System.currentTimeMillis() - it.second < UNDO_WINDOW_MS } == true
            QuickContent(entries.size, canUndo)
        }
    }
}

@Composable
internal fun QuickContent(count: Int, canUndo: Boolean, preview: Boolean = false) {
    val size = LocalSize.current
    val scale = androidx.glance.LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)
    val width = size.width.value / scale
    val height = size.height.value / scale
    val shape = GlanceModifier.fillMaxSize().background(DiaryColors.QuickButton).cornerRadius(24.dp)
    if (canUndo) {
        Column(shape.interactive(preview, actionRunCallback<UndoQuickAction>()),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            if (height >= 50) WidgetLabel("Записано", 12, mintInk)
            WidgetLabel(if (width < 67) "Отмена" else "Отменить", if (width < 78) 11 else 16, bold = true)
        }
    } else if (width >= 196 && height >= 88) {
        Column(shape.padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                WidgetLabel("Сегодня  ·  $count", 12, mintInk)
                Spacer(GlanceModifier.defaultWeight())
                WidgetLabel("+  Без оценки", 12, whiteInk, true,
                    GlanceModifier.background(Color(0xFF29563F)).cornerRadius(16.dp)
                        .interactive(preview, actionRunCallback<QuickGbAction>()).padding(horizontal = 9.dp, vertical = 6.dp))
            }
            Spacer(GlanceModifier.height(if (height >= 103) 8.dp else 2.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                val colors = listOf(DiaryColors.Mild, DiaryColors.Moderate, Color(0xFFFF8984))
                val names = listOf("Слабая", "Средняя", "Сильная")
                for (level in 0..2) {
                    Box(GlanceModifier.defaultWeight().height((size.height.value - 49).coerceIn(40f, 68f).dp).padding(2.dp)) {
                        Box(GlanceModifier.fillMaxSize().background(colors[level]).cornerRadius(16.dp)
                            .interactive(preview, actionRunCallback<QuickGbAction>(actionParametersOf(LevelKey to level))),
                            contentAlignment = Alignment.Center) {
                            WidgetLabel(names[level], if (width >= 250) 13 else 11, darkInk, true)
                        }
                    }
                }
            }
        }
    } else {
        Column(shape.interactive(preview, actionRunCallback<QuickGbAction>()),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            WidgetLabel(if (width < 74) "+ ГБ" else "Быстрая запись", 13, bold = true, lines = 2)
            if (height >= 80 && width >= 85) WidgetLabel("Сегодня  ·  $count", 11, mintInk)
        }
    }
}

class QuickGbAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val repo = context.repository
        val id = repo.recordQuick()
        if (id != null) {
            val level = parameters[LevelKey]
            if (level != null) repo.quizIntensity(id, level)
            repo.settings.setUndo(id)
            QuickGbWidget().updateAll(context)
            // Вернуть обычный вид кнопки, когда время на отмену выйдет.
            WidgetUpdater.scheduleRefresh(context, "quick-undo", UNDO_WINDOW_MS + 500)
            if (level == null) QuickQuiz.startIfEnabled(context, id)
        } else {
            val hours = repo.settings.current().windowHours
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "За последние $hours ч уже есть запись", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

class UndoQuickAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val repo = context.repository
        val undo = repo.settings.undoFlow.first()
        val undone = undo != null && System.currentTimeMillis() - undo.second < UNDO_WINDOW_MS + 5_000 &&
            repo.undoQuick(undo.first)
        repo.settings.setUndo(null)
        QuickGbWidget().updateAll(context)
        withContext(Dispatchers.Main) {
            Toast.makeText(context, if (undone) "Запись отменена" else "Отменить уже нельзя", Toast.LENGTH_SHORT).show()
        }
    }
}
