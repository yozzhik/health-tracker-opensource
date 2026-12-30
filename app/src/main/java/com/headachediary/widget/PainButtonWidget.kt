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
import androidx.glance.LocalContext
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
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.layout.height
import androidx.glance.layout.padding
import com.headachediary.MainActivity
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
    val s = space()
    val done = filledAt != null
    val title = if (done && level != null && s.width >= 123) "$level боль" else "Болит голова"
    val subtitle = if (filledAt == null) "Добавить запись" else "Запись в ${formatTime(filledAt)}"
    val dark = if (done) Pine else Forest
    Column(
        tile(dark).interactive(preview, actionStartActivity(MainActivity.questionnaireIntent(context)), "$title. $subtitle")
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (s.height >= 92) {
            val size = if (s.height >= 139) 68 else 42
            Box(GlanceModifier.size(size.dp).background(Color(0x33FFFFFF)).cornerRadius((size / 2).dp),
                contentAlignment = Alignment.Center) {
                RoundIcon(if (done) Glyph.CHECK else Glyph.ADD, size * 3 / 4, Foam, Pine)
            }
            Gap(if (s.height >= 139) 12 else 6)
        }
        Label(title, if (s.width >= 129 && s.height >= 95) 17 else 14, Snow, true, lines = 2, center = true)
        if (s.height >= 67 && s.width >= 104) {
            Gap(3)
            Label(subtitle, 12, Foam)
        }
    }
}
