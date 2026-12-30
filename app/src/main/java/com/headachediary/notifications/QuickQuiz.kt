package com.headachediary.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.headachediary.MainActivity
import com.headachediary.R
import com.headachediary.repository

/**
 * Короткий опрос кнопками в уведомлении после «ГБ»:
 * 1) сила боли (слабая / средняя / сильная), 2) обезболивающее (нет / частое / предыдущее).
 */
object QuickQuiz {
    const val ACTION_INTENSITY = "com.headachediary.opensource.action.QUIZ_INTENSITY"
    const val ACTION_MEDICATION = "com.headachediary.opensource.action.QUIZ_MEDICATION"
    const val EXTRA_ATTACK_ID = "attack_id"
    const val EXTRA_LEVEL = "level"
    const val EXTRA_MEDICATION = "medication"

    fun notificationId(attackId: Long): Int = (2_000_000 + attackId).toInt()

    /** Запускает опрос, если он включён в настройках. */
    suspend fun startIfEnabled(context: Context, attackId: Long) {
        if (context.repository.settings.current().notificationQuiz) showIntensity(context, attackId)
    }

    fun showIntensity(context: Context, attackId: Long) {
        if (!Reminders.canNotify(context)) return
        val builder = base(context, attackId)
            .setContentTitle("Головная боль записана")
            .setContentText("Насколько сильная боль?")
        listOf("Слабая", "Средняя", "Сильная").forEachIndexed { level, title ->
            val intent = Intent(context, NotificationActionReceiver::class.java)
                .setAction(ACTION_INTENSITY)
                .putExtra(EXTRA_ATTACK_ID, attackId)
                .putExtra(EXTRA_LEVEL, level)
            builder.addAction(0, title, broadcast(context, intent, attackId, level))
        }
        notify(context, attackId, builder)
    }

    suspend fun showMedication(context: Context, attackId: Long) {
        if (!Reminders.canNotify(context)) return
        val options = context.repository.medicationOptions()
        val builder = base(context, attackId)
            .setContentTitle("Принимали обезболивающее?")
            .setContentText("Нажмите на уведомление, чтобы заполнить подробно")
        val choices = listOf<String?>(null) + listOfNotNull(options.mostFrequent, options.previous)
        choices.forEachIndexed { index, name ->
            val intent = Intent(context, NotificationActionReceiver::class.java)
                .setAction(ACTION_MEDICATION)
                .putExtra(EXTRA_ATTACK_ID, attackId)
                .apply { if (name != null) putExtra(EXTRA_MEDICATION, name) }
            builder.addAction(0, name ?: "Нет", broadcast(context, intent, attackId, 10 + index))
        }
        if (choices.size == 1) {
            builder.addAction(0, "Выбрать лекарство", openQuestionnaire(context, attackId))
        }
        notify(context, attackId, builder)
    }

    fun cancel(context: Context, attackId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(attackId))
    }

    private fun base(context: Context, attackId: Long) =
        NotificationCompat.Builder(context, Reminders.CHANNEL_RELIEF)
            .setSmallIcon(R.drawable.ic_notification)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openQuestionnaire(context, attackId))

    private fun openQuestionnaire(context: Context, attackId: Long): PendingIntent =
        PendingIntent.getActivity(
            context,
            notificationId(attackId),
            MainActivity.attackIntent(context, attackId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun broadcast(context: Context, intent: Intent, attackId: Long, slot: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (attackId * 100 + slot).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notify(context: Context, attackId: Long, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(notificationId(attackId), builder.build())
        } catch (_: SecurityException) {
        }
    }
}
