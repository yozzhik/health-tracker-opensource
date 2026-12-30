package com.headachediary.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Когда спрашивать «Помогло обезболивающее?». */
enum class ReliefAsk(val title: String) {
    QUESTIONNAIRE("Сразу в опроснике"),
    NOTIFICATION("Уведомлением позже"),
    BOTH("В опроснике и уведомлением, если не ответили"),
}

enum class ThemeMode(val title: String) {
    SYSTEM("Как в телефоне"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
}

data class AppSettings(
    /** Сколько часов кнопка «БОЛИТ ГОЛОВА» считает опросник заполненным. */
    val windowHours: Int = 8,
    /** Шкала силы боли: 5 или 10. */
    val scaleMax: Int = 5,
    val defaultMode: QuestionnaireMode = QuestionnaireMode.STANDARD,
    val standardQuestions: Set<Question> = Question.DEFAULT_STANDARD,
    val extendedQuestions: Set<Question> = Question.DEFAULT_EXTENDED,
    val reliefAsk: ReliefAsk = ReliefAsk.BOTH,
    /** Через сколько часов после приёма спросить уведомлением. */
    val reliefDelayHours: Int = 2,
    val dailyReminder: Boolean = false,
    val dailyReminderMinute: Int = 21 * 60,
    /** После «ГБ» предложить короткий опрос кнопками в уведомлении. */
    val notificationQuiz: Boolean = true,
    /** Крупные кнопки и текст. */
    val largeUi: Boolean = false,
    /** С какого числа дней с обезболивающим в месяц предупреждать (10 или 15). */
    val overuseDays: Int = 10,
    /** Хранить локальные отчёты о сбоях до ручного просмотра. */
    val crashReports: Boolean = true,
    /** Еженедельная автокопия в выбранную папку. */
    val autoBackup: Boolean = false,
    val backupFolderUri: String? = null,
    val lastBackupMillis: Long = 0L,
    /** Последняя показанная «Что нового» версия (0 — ещё не запускали). */
    val lastSeenVersion: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Свои провоцирующие факторы — добавляются в настройках или прямо в опроснике. */
    val customTriggers: List<String> = emptyList(),
    /** Стандартные факторы, которые пользователь скрыл из опросника. */
    val hiddenTriggers: Set<String> = emptySet(),
    /** Уведомлять о приближении к порогу обезболивающих. */
    val medWarnings: Boolean = true,
    /** Какие предупреждения уже показаны: «2026-11:1». */
    val medWarned: Set<String> = emptySet(),
    val animationsEnabled: Boolean = true,
    val compactDesign: Boolean = false,
) {
    /** Варианты для вопроса «Что могло вызвать боль?»: стандартные без скрытых + свои. */
    val triggerOptions: List<String>
        get() = (AnswerOptions.TRIGGERS.filter { it !in hiddenTriggers } + customTriggers).distinct()

    fun questions(mode: QuestionnaireMode): Set<Question> = when (mode) {
        QuestionnaireMode.STANDARD -> standardQuestions
        QuestionnaireMode.EXTENDED -> extendedQuestions
    }
}

class SettingsRepository(private val context: Context) {
    private val windowKey = intPreferencesKey("reminder_hours")
    private val scaleKey = intPreferencesKey("scale_max")
    private val modeKey = stringPreferencesKey("default_mode")
    private val standardKey = stringSetPreferencesKey("questions_standard")
    private val extendedKey = stringSetPreferencesKey("questions_extended")
    private val reliefAskKey = stringPreferencesKey("relief_ask")
    private val reliefDelayKey = intPreferencesKey("relief_delay_hours")
    private val dailyKey = booleanPreferencesKey("daily_reminder")
    private val dailyMinuteKey = intPreferencesKey("daily_reminder_minute")
    private val notificationQuizKey = booleanPreferencesKey("notification_quiz")
    private val largeUiKey = booleanPreferencesKey("large_ui")
    private val animationsKey = booleanPreferencesKey("animations_enabled")
    private val compactDesignKey = booleanPreferencesKey("compact_design")
    private val overuseKey = intPreferencesKey("overuse_days")
    private val crashKey = booleanPreferencesKey("crash_reports")
    private val autoBackupKey = booleanPreferencesKey("auto_backup")
    private val backupUriKey = stringPreferencesKey("backup_folder_uri")
    private val lastBackupKey = longPreferencesKey("last_backup")
    private val lastSeenKey = intPreferencesKey("last_seen_version")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val customTriggersKey = stringPreferencesKey("custom_triggers")
    private val hiddenTriggersKey = stringSetPreferencesKey("hidden_triggers")
    private val medWarningsKey = booleanPreferencesKey("med_warnings")
    private val medWarnedKey = stringSetPreferencesKey("med_warned")
    private val undoIdKey = longPreferencesKey("undo_quick_id")
    private val undoAtKey = longPreferencesKey("undo_quick_at")

    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            windowHours = p[windowKey] ?: 8,
            scaleMax = p[scaleKey] ?: 5,
            defaultMode = enumOrNull<QuestionnaireMode>(p[modeKey]) ?: QuestionnaireMode.STANDARD,
            standardQuestions = p[standardKey]?.toQuestions() ?: Question.DEFAULT_STANDARD,
            extendedQuestions = p[extendedKey]?.toQuestions() ?: Question.DEFAULT_EXTENDED,
            reliefAsk = enumOrNull<ReliefAsk>(p[reliefAskKey]) ?: ReliefAsk.BOTH,
            reliefDelayHours = p[reliefDelayKey] ?: 2,
            dailyReminder = p[dailyKey] ?: false,
            dailyReminderMinute = p[dailyMinuteKey] ?: (21 * 60),
            notificationQuiz = p[notificationQuizKey] ?: true,
            largeUi = p[largeUiKey] ?: false,
            animationsEnabled = p[animationsKey] ?: true,
            compactDesign = false,
            overuseDays = p[overuseKey] ?: 10,
            crashReports = p[crashKey] ?: true,
            autoBackup = p[autoBackupKey] ?: false,
            backupFolderUri = p[backupUriKey],
            lastBackupMillis = p[lastBackupKey] ?: 0L,
            lastSeenVersion = p[lastSeenKey] ?: 0,
            themeMode = enumOrNull<ThemeMode>(p[themeKey]) ?: ThemeMode.SYSTEM,
            customTriggers = p[customTriggersKey].toLines(),
            hiddenTriggers = p[hiddenTriggersKey] ?: emptySet(),
            medWarnings = p[medWarningsKey] ?: true,
            medWarned = p[medWarnedKey] ?: emptySet(),
        )
    }

    /** Последняя запись «ГБ», которую ещё можно отменить: (id, время нажатия). */
    val undoFlow: Flow<Pair<Long, Long>?> = context.dataStore.data.map { p ->
        val id = p[undoIdKey]
        val at = p[undoAtKey]
        if (id != null && at != null) id to at else null
    }

    suspend fun current(): AppSettings = flow.first()

    suspend fun setWindowHours(hours: Int) = edit { it[windowKey] = hours }
    suspend fun setScaleMax(scale: Int) = edit { it[scaleKey] = scale }
    suspend fun setDefaultMode(mode: QuestionnaireMode) = edit { it[modeKey] = mode.name }
    suspend fun setReliefAsk(ask: ReliefAsk) = edit { it[reliefAskKey] = ask.name }
    suspend fun setReliefDelayHours(hours: Int) = edit { it[reliefDelayKey] = hours }
    suspend fun setDailyReminder(enabled: Boolean) = edit { it[dailyKey] = enabled }
    suspend fun setDailyReminderMinute(minute: Int) = edit { it[dailyMinuteKey] = minute }

    suspend fun setNotificationQuiz(enabled: Boolean) = edit { it[notificationQuizKey] = enabled }
    suspend fun setLargeUi(enabled: Boolean) = edit { it[largeUiKey] = enabled }
    suspend fun setAnimationsEnabled(enabled: Boolean) = edit { it[animationsKey] = enabled }
    suspend fun setCompactDesign(enabled: Boolean) = edit { it[compactDesignKey] = enabled }
    suspend fun setOveruseDays(days: Int) = edit { it[overuseKey] = days }
    suspend fun setCrashReports(enabled: Boolean) = edit { it[crashKey] = enabled }
    suspend fun setAutoBackup(enabled: Boolean) = edit { it[autoBackupKey] = enabled }
    suspend fun setBackupFolder(uri: String?) = edit {
        if (uri == null) it.remove(backupUriKey) else it[backupUriKey] = uri
    }
    suspend fun setLastBackup(millis: Long) = edit { it[lastBackupKey] = millis }
    suspend fun setLastSeenVersion(code: Int) = edit { it[lastSeenKey] = code }
    suspend fun setThemeMode(mode: ThemeMode) = edit { it[themeKey] = mode.name }

    /** Добавляет свой фактор (или возвращает скрытый стандартный). Возвращает итоговое название. */
    suspend fun addCustomTrigger(name: String): String {
        val clean = name.trim().replace('\n', ' ')
        if (clean.isEmpty()) return clean
        val standard = AnswerOptions.TRIGGERS.firstOrNull { it.equals(clean, ignoreCase = true) }
        edit { p ->
            if (standard != null) {
                p[hiddenTriggersKey] = (p[hiddenTriggersKey] ?: emptySet()) - standard
            } else {
                val list = p[customTriggersKey].toLines()
                if (list.none { it.equals(clean, ignoreCase = true) }) {
                    p[customTriggersKey] = (list + clean).joinToString("\n")
                }
            }
        }
        return standard ?: current().customTriggers.firstOrNull { it.equals(clean, ignoreCase = true) } ?: clean
    }

    suspend fun removeCustomTrigger(name: String) = edit { p ->
        p[customTriggersKey] = p[customTriggersKey].toLines().filter { it != name }.joinToString("\n")
    }

    suspend fun setTriggerHidden(name: String, hidden: Boolean) = edit { p ->
        val set = p[hiddenTriggersKey] ?: emptySet()
        p[hiddenTriggersKey] = if (hidden) set + name else set - name
    }

    /** Восстановление из копии: свои факторы добавляются к уже имеющимся. */
    suspend fun mergeCustomTriggers(names: List<String>) {
        names.forEach { addCustomTrigger(it) }
    }

    suspend fun setMedWarnings(enabled: Boolean) = edit { it[medWarningsKey] = enabled }

    /** Запоминает показанное предупреждение; хранит только последние 6 записей. */
    suspend fun addMedWarned(key: String) = edit { p ->
        p[medWarnedKey] = ((p[medWarnedKey] ?: emptySet()) + key).sorted().takeLast(6).toSet()
    }

    suspend fun setUndo(id: Long?) = edit {
        if (id == null) {
            it.remove(undoIdKey)
            it.remove(undoAtKey)
        } else {
            it[undoIdKey] = id
            it[undoAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setQuestionEnabled(mode: QuestionnaireMode, question: Question, enabled: Boolean) {
        val current = current().questions(mode)
        val updated = if (enabled) current + question else current - question
        val key = if (mode == QuestionnaireMode.STANDARD) standardKey else extendedKey
        edit { it[key] = updated.map { q -> q.name }.toSet() }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    private fun String?.toLines(): List<String> =
        this?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun Set<String>.toQuestions(): Set<Question> =
        mapNotNull { name -> Question.entries.firstOrNull { it.name == name } }.toSet()

    private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } }
}
