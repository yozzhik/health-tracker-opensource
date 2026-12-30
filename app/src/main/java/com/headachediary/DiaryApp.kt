package com.headachediary

import android.app.Application
import android.content.Context
import com.headachediary.data.DiaryRepository
import com.headachediary.notifications.Reminders
import com.headachediary.telegram.CrashReporter

class DiaryApp : Application() {
    val repository: DiaryRepository by lazy { DiaryRepository(this) }

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        Reminders.createChannels(this)
    }
}

val Context.repository: DiaryRepository
    get() = (applicationContext as DiaryApp).repository
