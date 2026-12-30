package com.headachediary.telegram

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.headachediary.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val tag: String,
    val sha256: String,
    val size: Long,
)

/** Updates from tokenless public GitHub releases. No Telegram bot credentials. */
object Updater {
    private const val RELEASE_API = "https://api.github.com/repos/yozzhik/health-tracker-opensource/releases/latest"
    private const val MAX_APK_BYTES = 100L * 1024 * 1024
    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available: StateFlow<UpdateInfo?> = _available

    val currentVersionName: String = BuildConfig.VERSION_NAME
    val currentVersionCode: Int = BuildConfig.VERSION_CODE
    val isConfigured: Boolean get() = true

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        _available.value = null
        val release = JSONObject(readText(URL(RELEASE_API), metadata = true, maxBytes = 1_000_000))
        check(!release.getBoolean("draft") && !release.getBoolean("prerelease")) { "Релиз не является стабильным" }
        val tag = release.getString("tag_name")
        val code = ReleasePolicy.newerVersion(tag, 0) ?: error("Неизвестный формат версии")
        if (code <= currentVersionCode) return@withContext null
        val assets = release.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .singleOrNull { it.optString("name") == "headache-diary.apk" }
            ?: error("Релиз не содержит APK")
        val checksum = (0 until assets.length()).map { assets.getJSONObject(it) }
            .singleOrNull { it.optString("name") == "SHA256SUMS.txt" }
            ?: error("Релиз не содержит SHA256SUMS.txt")
        check(checksum.optLong("size") in 1L..8192L) { "Некорректный файл контрольных сумм" }
        val size = apk.optLong("size")
        check(size in 1L..MAX_APK_BYTES) { "Недопустимый размер APK" }
        val digest = ReleasePolicy.apkChecksum(readText(ReleasePolicy.assetUrl(tag, "SHA256SUMS.txt"), maxBytes = 8192))
        val apiDigest = apk.optString("digest")
        if (apiDigest.isNotBlank() && apiDigest != "null") {
            check(apiDigest.equals("sha256:$digest", ignoreCase = true)) { "Контрольные суммы релиза не совпадают" }
        }
        UpdateInfo(code, tag.removePrefix("v"), release.optString("body").take(10_000), tag, digest, size)
            .also { _available.value = it }
    }

    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            check(ReleasePolicy.newerVersion(info.tag, currentVersionCode) == info.versionCode)
            check(info.size in 1L..MAX_APK_BYTES)
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "headache-diary-${info.versionCode}.apk")
            val temp = File.createTempFile("update-", ".apk", dir)
            var connection: HttpURLConnection? = null
            try {
                connection = connect(ReleasePolicy.assetUrl(info.tag, "headache-diary.apk"))
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                connection.inputStream.use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= info.size) { "Размер загрузки больше ожидаемого" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            onProgress((total.toDouble() / info.size).toFloat().coerceIn(0f, 1f))
                        }
                    }
                }
                check(total == info.size) { "APK скачан не полностью" }
                val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                check(actual.equals(info.sha256, ignoreCase = true)) { "SHA256 APK не совпадает" }
                verifyArchive(context, temp, info.versionCode.toLong())
                check(temp.renameTo(target)) { "Не удалось сохранить проверенный APK" }
                target
            } finally {
                connection?.disconnect()
                temp.delete()
            }
        }

    private fun readText(url: URL, metadata: Boolean = false, maxBytes: Int): String {
        val connection = connect(url, metadata)
        try {
            return connection.inputStream.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    check(out.size() + count <= maxBytes) { "Слишком большой ответ сервера" }
                    out.write(buffer, 0, count)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(url: URL, metadata: Boolean = false): HttpURLConnection {
        var current = url
        repeat(5) {
            check(if (metadata) current.toString() == RELEASE_API else ReleasePolicy.isDownloadHost(current)) {
                "Недопустимый адрес обновления"
            }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "HeadacheDiary/${BuildConfig.VERSION_NAME}")
                if (metadata) setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = connection.responseCode
            if (code == 200) return connection
            if (!metadata && code in 300..399) {
                val redirect = connection.getHeaderField("Location")
                connection.disconnect()
                check(!redirect.isNullOrBlank()) { "Пустой адрес загрузки" }
                current = URL(current, redirect)
            } else {
                connection.disconnect()
                error(if (code == 404 && metadata) "Публичный канал обновлений пока недоступен" else "Ошибка проверки обновления (HTTP $code)")
            }
        }
        error("Слишком много перенаправлений")
    }

    @Suppress("DEPRECATION")
    private fun verifyArchive(context: Context, apk: File, expectedCode: Long) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val current = pm.getPackageInfo(context.packageName, flags)
        val candidate = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: error("Некорректный APK")
        check(context.packageName == "com.headachediary.opensource" && candidate.packageName == context.packageName) {
            "APK другого приложения"
        }
        fun code(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        check(code(candidate) > code(current) && code(candidate) == expectedCode) {
            "Версия APK не подходит для обновления"
        }
        fun signers(info: PackageInfo): List<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
            return signatures.orEmpty().map { signature ->
                MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            }.sorted()
        }
        check(candidate.versionName == "0.3.${code(candidate)}") { "Имя версии APK не совпадает с номером сборки" }
        val installed = signers(current)
        check(installed.isNotEmpty() && installed == signers(candidate)) { "Подпись APK не совпадает с установленной" }
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    suspend fun install(context: Context, apk: File, info: UpdateInfo) {
        withContext(Dispatchers.IO) {
            check(ReleasePolicy.newerVersion(info.tag, currentVersionCode) == info.versionCode)
            check(apk.length() == info.size) { "Размер APK изменился" }
            val digest = MessageDigest.getInstance("SHA-256")
            apk.inputStream().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(actual.equals(info.sha256, ignoreCase = true)) { "SHA256 APK не совпадает" }
            verifyArchive(context, apk, info.versionCode.toLong())
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
