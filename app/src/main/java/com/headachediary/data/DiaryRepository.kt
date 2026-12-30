package com.headachediary.data

import android.content.Context
import androidx.room.withTransaction
import com.headachediary.notifications.QuickQuiz
import com.headachediary.notifications.Reminders
import com.headachediary.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate

const val HOUR_MS = 3_600_000L

data class ImportSummary(val imported: Int, val duplicates: Int, val noPainDays: Int, val badRows: Int)

/** Дней с головной болью в месяц до курса и во время него. */
data class CourseEffect(val beforePer30: Float?, val duringPer30: Float?, val duringDays: Int)

internal fun quickIntensity(level: Int, scale: Int): Int =
    when (level) {
        0 -> kotlin.math.ceil(scale * 0.3).toInt()
        1 -> kotlin.math.round(scale * 0.6).toInt()
        else -> kotlin.math.round(scale * 0.9).toInt()
    }.coerceIn(1, scale)

class DiaryRepository(context: Context) {
    private val app = context.applicationContext
    private val db = DiaryDatabase.get(app)
    private val attacks = db.attacks()
    private val medications = db.medications()
    private val tests = db.tests()
    private val courses = db.courses()

    val settings = SettingsRepository(app)

    fun observeDay(day: Long): Flow<List<Attack>> = attacks.observeDay(day)
    fun observeRange(from: Long, to: Long): Flow<List<Attack>> = attacks.observeRange(from, to)
    suspend fun range(from: Long, to: Long): List<Attack> = attacks.range(from, to)
    suspend fun allAttacks(): List<Attack> = attacks.all()
    suspend fun latestEntry(through: Long): Attack? = attacks.latestEntry(through)

    suspend fun firstDay(): Long? = attacks.firstDay()
    fun observeLatestFilled(): Flow<Attack?> = attacks.observeLatestFilled()
    suspend fun latestFilled(): Attack? = attacks.latestFilled()
    suspend fun getAttack(id: Long): Attack? = attacks.get(id)
    suspend fun hasEntries(day: Long): Boolean = attacks.countForDay(day) > 0

    /** Приступ, записанный за последние N часов (N — из настроек). */
    suspend fun recentAttack(): Attack? {
        val hours = settings.current().windowHours
        return attacks.latestSince(System.currentTimeMillis() - hours * HOUR_MS)
    }

    /** Проверяем интервал и сохраняем выбранную оценку одной транзакцией, включая быстрые повторные нажатия. */
    suspend fun recordQuick(level: Int? = null, allowUndo: Boolean = false): Long? {
        val prefs = settings.current()
        val id = db.withTransaction {
            val now = System.currentTimeMillis()
            if (attacks.latestSince(now - prefs.windowHours * HOUR_MS) != null) return@withTransaction null
            attacks.insert(
                Attack(
                    epochDay = LocalDate.now().toEpochDay(),
                    timeMillis = now,
                    quick = true,
                    intensity = level?.let { quickIntensity(it, prefs.scaleMax) },
                    scaleMax = if (level != null) prefs.scaleMax else null,
                )
            )
        } ?: return null
        if (allowUndo) settings.setUndo(id)
        refreshWidgets()
        return id
    }

    /** Отмена случайного нажатия «ГБ»: удаляет запись, только если её ещё не заполняли. */
    suspend fun undoQuick(id: Long): Boolean {
        val attack = attacks.get(id) ?: return false
        if (!attack.quick) return false
        attacks.delete(id)
        settings.setUndo(null)
        QuickQuiz.cancel(app, id)
        refreshWidgets()
        return true
    }

    /** Ответ на опрос в уведомлении: сила боли (уровень 0 — слабая, 1 — средняя, 2 — сильная). */
    suspend fun quizIntensity(id: Long, level: Int) {
        val attack = attacks.get(id) ?: return
        val scale = attack.scaleMax ?: settings.current().scaleMax
        val value = quickIntensity(level, scale)
        // Быстрая запись остаётся быстрой: статус кнопки считается только по подробному опроснику.
        attacks.update(attack.copy(intensity = value, scaleMax = scale))
        refreshWidgets()
    }

    /** Ответ на опрос в уведомлении: обезболивающее (null — не принимали). */
    suspend fun quizMedication(id: Long, name: String?) {
        val attack = attacks.get(id) ?: return
        val meds = if (name == null) {
            emptyList()
        } else {
            listOf(MedIntake(name, medicationOptions().lastAmounts[name]))
        }
        save(attack.copy(medications = meds))
    }

    suspend fun save(attack: Attack): Long {
        val s = settings.current()
        val id = db.withTransaction {
            val saved = if (attack.id == 0L) attacks.insert(attack) else {
                check(attacks.update(attack) == 1) { "Entry no longer exists" }
                attack.id
            }
            medications.insertAll(attack.medications.map { Medication(it.name) })
            saved
        }
        // После фиксации записи сбой уведомления не должен приводить к повторной вставке.
        try {
            afterSave(attack, id, s)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            android.util.Log.w("Diary", "Entry saved, could not refresh reminders or widgets")
        }
        return id
    }

    private suspend fun afterSave(attack: Attack, id: Long, s: AppSettings) {
        if (attack.medications.isNotEmpty() && attack.relief == null && s.reliefAsk != ReliefAsk.QUESTIONNAIRE) {
            Reminders.scheduleRelief(app, id, attack.timeMillis, s.reliefDelayHours)
        } else {
            Reminders.cancelRelief(app, id)
        }
        if (attack.medications.isNotEmpty()) checkMedLimit()
        refreshWidgets()
    }

    /**
     * Одно уведомление за месяц на каждый уровень: «осталось 2 дня до порога» и «порог достигнут».
     * Включается в настройках (по умолчанию включено).
     */
    private suspend fun checkMedLimit() {
        val s = settings.current()
        if (!s.medWarnings) return
        val today = java.time.LocalDate.now()
        val list = attacks.range(today.withDayOfMonth(1).toEpochDay(), today.toEpochDay())
        val load = medLoad(list, s.overuseDays, today)
        val level = when {
            load.exceeded -> 2
            load.close -> 1
            else -> return
        }
        val key = "${java.time.YearMonth.from(today)}:$level"
        if (key in s.medWarned) return
        settings.addMedWarned(key)
        Reminders.showMedWarning(app, load.days, load.limit)
    }

    /** Атомарный ответ из уведомления: не перезаписывает уже сохранённый ответ. */
    suspend fun answerReliefFromNotification(attackId: Long, relief: Relief): Boolean =
        attacks.answerRelief(attackId, relief.name) > 0

    suspend fun setRelief(attackId: Long, relief: Relief) {
        val attack = attacks.get(attackId) ?: return
        attacks.update(attack.copy(relief = relief))
        refreshWidgets()
    }

    suspend fun deleteAttack(id: Long) {
        attacks.delete(id)
        Reminders.cancelRelief(app, id)
        refreshWidgets()
    }

    suspend fun deleteDay(day: Long) {
        attacks.range(day, day).forEach { Reminders.cancelRelief(app, it.id) }
        attacks.deleteDay(day)
        refreshWidgets()
    }

    suspend fun medicationNames(): List<String> = medications.names()

    suspend fun addMedication(name: String) = medications.insert(Medication(name))

    suspend fun removeMedication(name: String) = medications.delete(name)

    /**
     * Варианты быстрого выбора обезболивающего:
     * самое частое и последнее из остальных (запоминаются сами).
     */
    suspend fun medicationOptions(): MedicationOptions {
        val uses = mutableMapOf<String, Int>()
        val lastUsed = mutableMapOf<String, Long>()
        val lastAmounts = mutableMapOf<String, String>()
        for (attack in attacks.withMedications()) {
            for (m in attack.medications) {
                uses[m.name] = (uses[m.name] ?: 0) + 1
                lastUsed[m.name] = maxOf(lastUsed[m.name] ?: 0L, attack.timeMillis)
                if (!m.amount.isNullOrBlank()) lastAmounts[m.name] = m.amount
            }
        }
        val mostFrequent = uses.keys.maxWithOrNull(
            compareBy<String>({ uses[it] ?: 0 }, { lastUsed[it] ?: 0L })
        )
        val previous = lastUsed.keys.filter { it != mostFrequent }.maxByOrNull { lastUsed[it] ?: 0L }
        val all = (medications.names() + uses.keys).distinct().sortedBy { it.lowercase() }
        return MedicationOptions(mostFrequent, previous, all, lastAmounts)
    }

    // --- Тесты MIDAS / HIT-6 ---

    fun observeTests(): Flow<List<TestResult>> = tests.observeAll()
    suspend fun allTests(): List<TestResult> = tests.all()
    suspend fun saveTest(result: TestResult): Long = tests.insert(result)
    suspend fun deleteTest(id: Long) = tests.delete(id)

    // --- Профилактические курсы ---

    fun observeCourses(): Flow<List<Course>> = courses.observeAll()
    suspend fun allCourses(): List<Course> = courses.all()
    suspend fun saveCourse(course: Course) {
        if (course.id == 0L) courses.insert(course) else courses.update(course)
    }
    suspend fun deleteCourse(id: Long) = courses.delete(id)

    /** Дней с болью в пересчёте на 30 дней: за 90 дней до курса и во время курса. */
    suspend fun courseEffect(course: Course): CourseEffect {
        val today = LocalDate.now().toEpochDay()
        val end = minOf(course.endDay ?: today, today)
        val duringDays = (end - course.startDay + 1).toInt()
        fun per30(from: Long, to: Long, painDays: Int): Float {
            val length = (to - from + 1).coerceAtLeast(1)
            return painDays * 30f / length
        }
        val beforeFrom = course.startDay - 90
        val beforeTo = course.startDay - 1
        val firstDay = attacks.firstDay()
        val before = if (firstDay != null && firstDay <= beforeTo) {
            val from = maxOf(beforeFrom, firstDay)
            per30(from, beforeTo, attacks.painDays(from, beforeTo))
        } else {
            null
        }
        val during = if (duringDays > 0) {
            per30(course.startDay, end, attacks.painDays(course.startDay, end))
        } else {
            null
        }
        return CourseEffect(before, during, duringDays.coerceAtLeast(0))
    }

    /**
     * Импорт из CSV Migrebot: записи добавляются к дневнику.
     * Запись, совпадающая по дню и времени (±1 мин) с уже существующей, пропускается.
     */
    suspend fun importMigrebotCsv(text: String): ImportSummary {
        // Разбор файла и поиск дублей — не в главном потоке: импорт вызывается из корутины экрана.
        val result = withContext(Dispatchers.Default) { CsvImport.importMigrebot(text) }
        val imported = db.withTransaction {
            val fresh = CsvImport.freshRows(result.attacks, attacks.recordedMinutes())
            if (fresh.isNotEmpty()) {
                attacks.insertAll(fresh)
                medications.insertAll(fresh.flatMap { a -> a.medications.map { Medication(it.name) } }.distinct())
            }
            fresh.size
        }
        if (imported > 0) refreshWidgets()
        return ImportSummary(
            imported = imported,
            duplicates = result.attacks.size - imported,
            noPainDays = result.noPainRows,
            badRows = result.badRows,
        )
    }

    /** Полная копия дневника (JSON). */
    suspend fun exportBackup(): String = withContext(Dispatchers.Default) {
        val snapshot = db.withTransaction {
            Backup.Data(attacks.all(), medications.names(), tests.all(), courses.all())
        }
        Backup.toJson(snapshot.attacks, snapshot.medications, snapshot.tests, snapshot.courses, settings.current())
    }

    /** Заменяет весь дневник данными из копии. Возвращает количество приступов. */
    suspend fun importBackup(json: String): Int {
        val data = withContext(Dispatchers.Default) { Backup.fromJson(json) }
        db.runInTransactionSuspend {
            attacks.deleteAll()
            medications.deleteAll()
            tests.deleteAll()
            courses.deleteAll()
            attacks.insertAll(data.attacks)
            medications.insertAll(data.medications.map { Medication(it) })
            tests.insertAll(data.tests)
            courses.insertAll(data.courses)
        }
        settings.mergeCustomTriggers(data.customTriggers)
        refreshWidgets()
        return data.attacks.size
    }

    /**
     * Перерисовка виджетов вызывается после каждой записи, обычно из корутины экрана
     * (главный поток). Установленные виджеты Glance собираются и читают базу —
     * поэтому вся работа уходит с главного потока.
     */
    suspend fun refreshWidgets() = withContext(Dispatchers.Default) {
        WidgetUpdater.refresh(app)
        val expiresAt = attacks.latestFilled()?.let { it.timeMillis + settings.current().windowHours * HOUR_MS }
        WidgetUpdater.scheduleExpiry(app, expiresAt)
    }
}
