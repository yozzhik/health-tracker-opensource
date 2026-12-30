package com.headachediary.telegram

import android.content.Context
import android.os.Build
import com.headachediary.BuildConfig
import com.headachediary.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Отчёты о сбоях: при падении текст ошибки сохраняется в файл,
 * и остаётся локально до явного просмотра/обмена с пользователем.
 */
object CrashReporter {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_AGE_MS = 7L * 24 * 3_600_000

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { File(app.filesDir, FILE_NAME).writeText(report(error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Чтение файла отчёта — не в главном потоке: вызывается при запуске, пока рисуется первый экран. */
    suspend fun prunePending(context: Context) = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return@withContext
        val enabled = context.repository.settings.current().crashReports
        if (!enabled || System.currentTimeMillis() - file.lastModified() > MAX_AGE_MS) {
            file.delete()
            return@withContext
        }
    }

    suspend fun pendingReport(context: Context): String? = withContext(Dispatchers.IO) {
        prunePending(context)
        File(context.filesDir, FILE_NAME).takeIf { it.isFile }?.readText()?.take(3900)
    }

    private fun report(error: Throwable): String {
        // Exception messages may contain medical/user text. Keep only the class and frame names.
        val trace = error.stackTrace.take(32).joinToString("\n") { "${it.className}.${it.methodName}:${it.lineNumber}" }
        return buildString {
            appendLine("⚠️ Сбой — Дневник головной боли")
            appendLine("Версия: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Время: ${LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"))}")
            appendLine("Тип: ${error.javaClass.name}")
            appendLine("—")
            append(trace.take(3300))
        }
    }
}
