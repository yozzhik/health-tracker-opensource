package com.headachediary.widget

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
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
import androidx.glance.layout.size
import androidx.glance.layout.padding
import com.headachediary.notifications.QuickQuiz
import com.headachediary.repository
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
        val initialUndo = repo.settings.undoFlow.first()
        provideContent {
            val entries by remember { repo.observeDay(today) }.collectAsState(initial)
            val undo by remember { repo.settings.undoFlow }.collectAsState(initial = initialUndo)
            val canUndo = undo?.let { System.currentTimeMillis() - it.second < UNDO_WINDOW_MS } == true
            QuickContent(entries.size, canUndo)
        }
    }
}

@Composable
internal fun QuickContent(count: Int, canUndo: Boolean, preview: Boolean = false) {
    val s = space()
    val c = Surface
    val add = actionRunCallback<QuickGbAction>()
    if (canUndo) {
        Column(tile(Forest).interactive(preview, actionRunCallback<UndoQuickAction>(), "Отменить запись"),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            if (s.height >= 91) {
                GlyphIcon(Glyph.BACK, Foam, 28)
                Gap(5)
            }
            if (s.height >= 63) Label("Записано", 12, Foam)
            Label(if (s.width < 86) "Отмена" else "Отменить", if (s.width < 86) 11 else 17, Snow, true)
        }
    } else if (s.w >= 202 && s.h >= 79) {
        val tall = s.height >= 116
        val wide = s.width >= 240
        val gap = if (tall) 8 else 4
        val pad = if (wide) 12 else 6
        val buttonHeight = (s.h - (if (tall) 70 else 46) * s.scale).coerceIn(39f, 104f)
        Column(tile(c.paper).padding(horizontal = pad.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (wide) {
                    GlyphIcon(Glyph.BOLT, c.accent, 20)
                    Gap(4)
                }
                Label(if (s.width >= 201) "Сила боли" else "Боль", if (wide) 16 else 13, c.ink, true)
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.height(if (tall) 46.dp else 34.dp).background(c.soft).cornerRadius(21.dp)
                    .interactive(preview, add, "Записать без оценки").padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (s.width > 198) {
                        GlyphIcon(Glyph.ADD, c.accent, 15)
                        Gap(4)
                    }
                    Label("Без оценки", if (wide) 13 else 11, c.accent, true)
                }
            }
            Gap(gap)
            Row(GlanceModifier.fillMaxWidth()) {
                val fills = listOf(
                    DayNight(Color(0xFFFFF1C4), Color(0xFF493C22)),
                    DayNight(Color(0xFFFFDDC2), Color(0xFF543525)),
                    DayNight(Color(0xFFFFCECF), Color(0xFF572E36)),
                )
                val inks = listOf(
                    DayNight(Color(0xFF76500B), Color(0xFFFFDF84)),
                    DayNight(Color(0xFF883B0B), Color(0xFFFFBD90)),
                    DayNight(Color(0xFF942838), Color(0xFFFFAEB3)),
                )
                val icons = listOf(Glyph.MILD, Glyph.MEDIUM, Glyph.STRONG)
                val names = listOf("Слабая", "Средняя", "Сильная")
                for (level in 0..2) {
                    if (level != 0) Gap(gap)
                    val action = actionRunCallback<QuickGbAction>(actionParametersOf(LevelKey to level))
                    Column(GlanceModifier.defaultWeight().height(buttonHeight.dp).background(fills[level])
                        .cornerRadius(if (tall) 18.dp else 12.dp).interactive(preview, action, "Записать: " + names[level] + " боль"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                        if (buttonHeight / s.scale >= 54) {
                            GlyphIcon(icons[level], inks[level], if (buttonHeight / s.scale >= 72) 27 else 20)
                            Gap(4)
                        }
                        Label(names[level], when { s.width >= 266 -> 14; s.width >= 197 -> 12; else -> 10 },
                            inks[level], true)
                    }
                }
            }
        }
    } else {
        Column(tile(Pine).interactive(preview, add, "Записать без оценки"),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            if (s.height >= 60) GlyphIcon(Glyph.BOLT, Foam, if (s.height > 100) 30 else 19)
            Label(if (s.width < 83) "+ ГБ" else "Записать", if (s.width < 83) 13 else 16, Snow, true)
            if (s.width >= 90 && s.height >= 82) Label("Без оценки", 12, Foam)
            if (s.height > 122 && s.width >= 107) Label("Сегодня  ·  $count", 12, Foam)
        }
    }
}

class QuickGbAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val repo = context.repository
        val level = parameters[LevelKey]
        val id = repo.recordQuick(level, allowUndo = true)
        if (id != null) {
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
        if (!undone) {
            repo.settings.setUndo(null)
            QuickGbWidget().updateAll(context)
        }
        withContext(Dispatchers.Main) {
            Toast.makeText(context, if (undone) "Запись отменена" else "Отменить уже нельзя", Toast.LENGTH_SHORT).show()
        }
    }
}
