package com.headachediary.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.headachediary.data.Relief
import com.headachediary.repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Кнопки в уведомлениях: ответ «помогло?» и быстрая запись «ГБ». */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_RELIEF -> {
                        val id = intent.getLongExtra(EXTRA_ATTACK_ID, -1L)
                        val relief = Relief.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_RELIEF) }
                        if (id >= 0 && relief != null) {
                            val saved = runCatching { app.repository.answerReliefFromNotification(id, relief) }
                            if (saved.isSuccess) {
                                Reminders.cancelRelief(app, id)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(app, if (saved.getOrThrow()) "Ответ сохранён" else "Ответ уже записан или запись недоступна", Toast.LENGTH_SHORT).show()
                                }
                                if (saved.getOrThrow()) runCatching { app.repository.refreshWidgets() }
                            } else {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(app, "Не удалось сохранить ответ. Попробуйте ещё раз.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                    ACTION_QUICK -> {
                        val id = app.repository.recordQuick()
                        NotificationManagerCompat.from(app).cancel(Reminders.DAILY_NOTIFICATION_ID)
                        if (id != null) QuickQuiz.startIfEnabled(app, id)
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                app,
                                if (id != null) "Головная боль записана" else "Запись уже есть",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    QuickQuiz.ACTION_INTENSITY -> {
                        val id = intent.getLongExtra(QuickQuiz.EXTRA_ATTACK_ID, -1L)
                        if (id >= 0) {
                            app.repository.quizIntensity(id, intent.getIntExtra(QuickQuiz.EXTRA_LEVEL, 1))
                            QuickQuiz.showMedication(app, id)
                        }
                    }
                    QuickQuiz.ACTION_MEDICATION -> {
                        val id = intent.getLongExtra(QuickQuiz.EXTRA_ATTACK_ID, -1L)
                        if (id >= 0) {
                            app.repository.quizMedication(id, intent.getStringExtra(QuickQuiz.EXTRA_MEDICATION))
                            QuickQuiz.cancel(app, id)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(app, "Записано, спасибо", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    ACTION_DISMISS ->
                        NotificationManagerCompat.from(app).cancel(Reminders.DAILY_NOTIFICATION_ID)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_RELIEF = "com.headachediary.opensource.action.RELIEF"
        const val ACTION_QUICK = "com.headachediary.opensource.action.QUICK"
        const val ACTION_DISMISS = "com.headachediary.opensource.action.DISMISS"
        const val EXTRA_ATTACK_ID = "attack_id"
        const val EXTRA_RELIEF = "relief"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
