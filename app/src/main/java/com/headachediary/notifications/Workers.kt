package com.headachediary.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.headachediary.data.medicationNames
import com.headachediary.repository
import com.headachediary.ui.formatTime
import java.time.LocalDate

class ReliefReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ATTACK_ID, -1L)
        val attack = applicationContext.repository.getAttack(id) ?: return Result.success()
        if (attack.relief == null && attack.medications.isNotEmpty()) {
            Reminders.showRelief(
                applicationContext,
                id,
                "${attack.medicationNames}, приём в ${formatTime(attack.timeMillis)}",
            )
        }
        return Result.success()
    }

    companion object {
        const val KEY_ATTACK_ID = "attack_id"
    }
}

class DailyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = applicationContext.repository
        if (!repo.settings.current().dailyReminder) return Result.success()
        if (!repo.hasEntries(LocalDate.now().toEpochDay())) {
            Reminders.showDaily(applicationContext)
        }
        return Result.success()
    }
}
