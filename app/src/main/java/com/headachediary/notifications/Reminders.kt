package com.headachediary.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.headachediary.MainActivity
import com.headachediary.R
import com.headachediary.data.HOUR_MS
import com.headachediary.data.Relief
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

object Reminders {
    const val CHANNEL_RELIEF = "relief"
    const val CHANNEL_DAILY = "daily"
    const val CHANNEL_MEDS = "meds"
    const val MEDS_NOTIFICATION_ID = 7
    private const val DAILY_WORK = "daily-reminder"
    const val DAILY_NOTIFICATION_ID = 1

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RELIEF, "Помогло ли обезболивающее", NotificationManager.IMPORTANCE_DEFAULT)
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DAILY, "Ежедневное напоминание", NotificationManager.IMPORTANCE_DEFAULT)
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MEDS, "Порог обезболивающих", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun reliefNotificationId(attackId: Long): Int = (1000 + attackId).toInt()
    private fun reliefWork(attackId: Long) = "relief-$attackId"

    fun scheduleRelief(context: Context, attackId: Long, intakeMillis: Long, delayHours: Int) {
        val delay = (intakeMillis + delayHours * HOUR_MS - System.currentTimeMillis())
            .coerceAtLeast(60_000L)
        val request = OneTimeWorkRequestBuilder<ReliefReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReliefReminderWorker.KEY_ATTACK_ID to attackId))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(reliefWork(attackId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelRelief(context: Context, attackId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(reliefWork(attackId))
        NotificationManagerCompat.from(context).cancel(reliefNotificationId(attackId))
    }

    fun scheduleDaily(context: Context, minuteOfDay: Int) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(DAILY_WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    fun cancelDaily(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DAILY_WORK)
    }

    fun showRelief(context: Context, attackId: Long, text: String) {
        if (!canNotify(context)) return
        val notificationId = reliefNotificationId(attackId)
        val builder = NotificationCompat.Builder(context, CHANNEL_RELIEF)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Помогло обезболивающее?")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\nВыберите ответ ниже"))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(false)
            .setContentIntent(activityIntent(context, MainActivity.attackIntent(context, attackId), notificationId))
        Relief.entries.forEach { relief ->
            val intent = Intent(context, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_RELIEF)
                .putExtra(NotificationActionReceiver.EXTRA_ATTACK_ID, attackId)
                .putExtra(NotificationActionReceiver.EXTRA_RELIEF, relief.name)
            val label = when (relief) {
                Relief.YES -> "Помогло"
                Relief.LITTLE -> "Частично"
                Relief.NO -> "Не помогло"
            }
            builder.addAction(0, label, broadcast(context, intent, notificationId * 10 + relief.ordinal))
        }
        notify(context, notificationId, builder)
    }

    fun showDaily(context: Context) {
        if (!canNotify(context)) return
        val yes = Intent(context, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_QUICK)
        val no = Intent(context, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_DISMISS)
        val builder = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Болела ли сегодня голова?")
            .setContentText("Отметьте в дневнике — это займёт секунду")
            .setAutoCancel(true)
            .setContentIntent(activityIntent(context, MainActivity.questionnaireIntent(context), DAILY_NOTIFICATION_ID))
            .addAction(0, "Да, болела", broadcast(context, yes, 1))
            .addAction(
                0,
                "Заполнить",
                activityIntent(context, MainActivity.questionnaireIntent(context), 2),
            )
            .addAction(0, "Нет", broadcast(context, no, 3))
        notify(context, DAILY_NOTIFICATION_ID, builder)
    }

    /** Предупреждение: дней с обезболивающим в этом месяце почти или уже столько, сколько порог. */
    fun showMedWarning(context: Context, days: Int, limit: Int) {
        if (!canNotify(context)) return
        val reached = days >= limit
        val builder = NotificationCompat.Builder(context, CHANNEL_MEDS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (reached) "Порог обезболивающих достигнут" else "Близко к порогу обезболивающих")
            .setContentText("В этом месяце таблетки принимались $days из $limit дней")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "В этом месяце таблетки принимались $days из $limit дней. Частый приём обезболивающих " +
                        "сам может учащать головную боль — " + if (reached) "обсудите это с врачом." else "по возможности поберегитесь."
                )
            )
            .setAutoCancel(true)
            .setContentIntent(activityIntent(context, MainActivity.statsIntent(context), MEDS_NOTIFICATION_ID))
        notify(context, MEDS_NOTIFICATION_ID, builder)
    }

    private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Разрешение на уведомления отозвано — просто ничего не показываем.
        }
    }

    private fun activityIntent(context: Context, intent: Intent, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun broadcast(context: Context, intent: Intent, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
