package com.headachediary.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object WidgetUpdater {
    private const val EXPIRY_WORK = "widget-expiry"

    suspend fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (kind in WidgetKind.entries) {
            if (manager.getAppWidgetIds(ComponentName(context, kind.receiver)).isNotEmpty()) {
                kind.widget.updateAll(context)
            }
        }
    }

    /** Перерисовать виджеты через заданное время. */
    fun scheduleRefresh(context: Context, name: String, delayMillis: Long) {
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * Перерисовать виджеты ровно тогда, когда истекут N часов после последнего
     * опросника, — чтобы кнопка «БОЛИТ ГОЛОВА» сразу стала красной.
     */
    fun scheduleExpiry(context: Context, expiresAtMillis: Long?) {
        val workManager = WorkManager.getInstance(context)
        val delay = expiresAtMillis?.minus(System.currentTimeMillis())
        if (delay == null || delay <= 0) {
            workManager.cancelUniqueWork(EXPIRY_WORK)
            return
        }
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInitialDelay(delay + 5_000, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(EXPIRY_WORK, ExistingWorkPolicy.REPLACE, request)
    }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdater.refresh(applicationContext)
        return Result.success()
    }
}

class CalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

class PainButtonWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PainButtonWidget()
}

class QuickGbWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickGbWidget()
}

class StatsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StatsWidget()
}

class MedsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MedsWidget()
}

class SummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

class WeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodayWidget()
}

class LastEntryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = LastEntryWidget()
}

class FortnightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = FortnightWidget()
}
