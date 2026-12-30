package com.headachediary.widget

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.size
import androidx.glance.action.actionParametersOf
import java.time.LocalDate
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.headachediary.notifications.QuickQuiz
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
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
            val size = LocalSize.current
            val radius = (minOf(size.height.value, size.width.value) / 3f).coerceIn(12f, 22f).dp
            val undo by remember { repo.settings.undoFlow }.collectAsState(initial = null)
            val now = System.currentTimeMillis()
            val canUndo = undo?.let { now - it.second < UNDO_WINDOW_MS } == true
            val white = ColorProvider(Color.White)

            if (canUndo) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(DiaryColors.ButtonPending)
                        .cornerRadius(radius)
                        .padding(4.dp)
                        .clickable(actionRunCallback<UndoQuickAction>()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Записано",
                        style = TextStyle(color = white, fontSize = 11.sp, textAlign = TextAlign.Center),
                        maxLines = 1,
                    )
                    Text(
                        "Отменить",
                        style = TextStyle(color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                        maxLines = 1,
                    )
                }
            } else if (size.width.value >= 196f && size.height.value >= 88f) {
                Column(
                    modifier = GlanceModifier.fillMaxSize().background(DiaryColors.QuickButton)
                        .cornerRadius(radius).padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Быстрая запись · сегодня ${entries.size}",
                        modifier = GlanceModifier.clickable(actionRunCallback<QuickGbAction>()).padding(4.dp),
                        style = TextStyle(color = white, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                    Row {
                        val colors = listOf(DiaryColors.Mild, DiaryColors.Moderate, DiaryColors.Severe)
                        val names = listOf("Слабая", "Средняя", "Сильная")
                        for (level in 0..2) {
                            Box(GlanceModifier.size(((size.width.value - 12) / 3).dp, 48.dp).padding(2.dp)) {
                                Box(
                                    modifier = GlanceModifier.fillMaxSize().background(colors[level])
                                        .cornerRadius(14.dp)
                                        .clickable(actionRunCallback<QuickGbAction>(actionParametersOf(LevelKey to level))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(names[level], style = TextStyle(color = ColorProvider(Color(0xFF16201B)),
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(DiaryColors.QuickButton)
                        .cornerRadius(radius)
                        .clickable(actionRunCallback<QuickGbAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (size.width.value < 68f) "+ ГБ" else if (size.height.value >= 86f) "Быстрая запись\nСегодня: ${entries.size}" else "Быстрая\nзапись",
                        style = TextStyle(color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                        maxLines = 3,
                    )
                }
            }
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
