package com.headachediary.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import com.headachediary.MainActivity
import com.headachediary.R
import com.headachediary.data.HOUR_MS
import com.headachediary.data.severity
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.formatTime

/** После заполнения опросника показываем время и возможность исправить запись. */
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
            PainContent(filledAt, latest?.severity?.let { DiaryColors.levelName(it) })
        }
    }
}

@Composable
internal fun PainContent(filledAt: Long?, level: String?, preview: Boolean = false) {
    val context = LocalContext.current
    val size = LocalSize.current
    val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val roomy = size.height.value / scale >= 88 && size.width.value / scale >= 110
    val shape = GlanceModifier.fillMaxSize()
    val bg = if (filledAt == null) shape.background(ImageProvider(R.drawable.widget_hero_bg))
        else shape.background(DiaryColors.ButtonDone)
    Column(
        bg.cornerRadius(24.dp).padding(3.dp)
            .interactive(preview, actionStartActivity(MainActivity.questionnaireIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (roomy) {
            WidgetLabel(if (filledAt == null) "+" else "✓", 19, darkInk, true,
                GlanceModifier.background(Color(0xFFB7F9D8)).cornerRadius(18.dp).padding(horizontal = 10.dp, vertical = 3.dp))
            Spacer(GlanceModifier.height(5.dp))
        }
        WidgetLabel(if (filledAt != null && level != null && roomy) "$level боль" else "Болит голова",
            if (roomy) 16 else 13, bold = true, lines = 2)
        if (size.height.value / scale >= 54 && size.width.value / scale >= 106) {
            WidgetLabel(if (filledAt != null) "Опрос в ${formatTime(filledAt)}" else "Опросник", 11, mintInk)
        }
        if (roomy && filledAt != null && size.height.value / scale >= 110) WidgetLabel("Изменить запись", 11, mintInk)
    }
}
