package com.headachediary.telegram

import android.content.Context
import android.content.Intent
import android.os.Build
import com.headachediary.BuildConfig

/** A user chooses a recipient and sends manually; no network credentials in the client. */
object Feedback {
    const val MAX_LENGTH = 3000

    fun share(context: Context, message: String, contact: String, includeDevice: Boolean) {
        require(message.isNotBlank())
        val text = buildString {
            appendLine("Отзыв — Дневник головной боли")
            appendLine("Версия: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            if (includeDevice) appendLine("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
            if (contact.isNotBlank()) appendLine("Контакт: ${contact.trim().take(100)}")
            appendLine("—")
            append(message.trim().take(MAX_LENGTH))
        }
        shareText(context, text)
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Выберите получателя"))
    }
}
