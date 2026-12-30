package com.headachediary

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.headachediary.widget.WidgetUpdater
import com.headachediary.data.DiaryRepository
import com.headachediary.notifications.Reminders
import com.headachediary.telegram.CrashReporter

class DiaryApp : Application() {
    val repository: DiaryRepository by lazy { DiaryRepository(this) }

    private var widgetConfig: Pair<Float, Int>? = null

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        Reminders.createChannels(this)
        widgetConfig = resources.configuration.widgetStyle()
    }

    private fun Configuration.widgetStyle() = fontScale to (uiMode and Configuration.UI_MODE_NIGHT_MASK)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val style = newConfig.widgetStyle()
        if (style != widgetConfig) {
            widgetConfig = style
            WidgetUpdater.scheduleRefresh(this, "widget-style", 250L)
        }
    }
}

val Context.repository: DiaryRepository
    get() = (applicationContext as DiaryApp).repository
