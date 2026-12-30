package com.headachediary.widget

import android.content.Context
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.headachediary.MainActivity
import com.headachediary.data.severity
import com.headachediary.data.HOUR_MS
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.formatTime

/**
 * Кнопка «БОЛИТ ГОЛОВА». Зелёная — опросник заполняли за последние N часов,
 * красная — нет. Цвет меняется сразу после сохранения и ровно по истечении N часов.
 */
class PainButtonWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = context.repository
        val initialSettings = repo.settings.current()
        val initialLatest = repo.latestFilled()
        provideContent {
            val settings by remember { repo.settings.flow }.collectAsState(initialSettings)
            val latest by remember { repo.observeLatestFilled() }.collectAsState(initialLatest)
            val now = System.currentTimeMillis()
            val filledAt = latest?.timeMillis?.takeIf { now - it < settings.windowHours * HOUR_MS }
            val size = LocalSize.current
            val level = latest?.severity?.let { DiaryColors.levelName(it) }
            val roomy = size.height.value >= 82f && size.width.value >= 110f
            val white = ColorProvider(Color.White)

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(if (filledAt != null) DiaryColors.ButtonDone else DiaryColors.ButtonPending)
                    .cornerRadius((size.height.value / 3).coerceIn(12f, 22f).dp)
                    .padding(if (roomy) 10.dp else 3.dp)
                    .clickable(actionStartActivity(MainActivity.questionnaireIntent(context))),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (filledAt != null && level != null && roomy) "$level боль" else "Болит голова",
                    style = TextStyle(
                        color = white,
                        fontSize = if (roomy) 16.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 2,
                )
                if (size.height.value >= 50f && size.width.value >= 100f) Text(
                    if (filledAt != null) "✓ Опрос в ${formatTime(filledAt)}" else "Заполнить опросник",
                    style = TextStyle(color = white, fontSize = 11.sp, textAlign = TextAlign.Center),
                    maxLines = 1,
                )
                if (roomy && filledAt != null) {
                    Text("Изменить запись", style = TextStyle(color = white, fontSize = 12.sp), maxLines = 1)
                }
            }
        }
    }
}
