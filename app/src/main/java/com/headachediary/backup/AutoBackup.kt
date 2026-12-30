package com.headachediary.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.headachediary.repository
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Еженедельная копия дневника в папку на телефоне, выбранную пользователем. */
object AutoBackup {
    private const val WORK = "auto-backup"
    private const val PREFIX = "Дневник головной боли — автокопия"
    private const val KEEP = 5

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun folderName(context: Context, uri: String?): String? =
        uri?.let { runCatching { DocumentFile.fromTreeUri(context, Uri.parse(it))?.name }.getOrNull() }

    /** Сохраняет копию сейчас; старые автокопии сверх пяти удаляет. */
    suspend fun runNow(context: Context) {
        val repo = context.repository
        val folder = repo.settings.current().backupFolderUri ?: error("Папка не выбрана")
        val tree = DocumentFile.fromTreeUri(context, Uri.parse(folder))
            ?.takeIf { it.canWrite() } ?: error("Нет доступа к папке — выберите её заново")
        val name = "$PREFIX ${LocalDate.now()}"
        tree.findFile("$name.json")?.delete()
        val file = tree.createFile("application/json", name) ?: error("Не удалось создать файл")
        val json = repo.exportBackup()
        context.contentResolver.openOutputStream(file.uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: error("Не удалось записать файл")
        tree.listFiles()
            .filter { it.name?.startsWith(PREFIX) == true }
            .sortedByDescending { it.lastModified() }
            .drop(KEEP)
            .forEach { it.delete() }
        repo.settings.setLastBackup(System.currentTimeMillis())
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!applicationContext.repository.settings.current().autoBackup) return Result.success()
        return try {
            AutoBackup.runNow(applicationContext)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
