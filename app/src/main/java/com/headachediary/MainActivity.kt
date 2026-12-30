package com.headachediary

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.lifecycle.lifecycleScope
import com.headachediary.telegram.CrashReporter
import com.headachediary.telegram.Updater
import kotlinx.coroutines.launch
import com.headachediary.data.ThemeMode
import com.headachediary.ui.DiaryNavHost
import com.headachediary.ui.theme.DiaryTheme

/** С чем открыли приложение (из виджета). */
sealed interface LaunchRequest {
    data class Day(val day: Long) : LaunchRequest
    data object Questionnaire : LaunchRequest
    data class EditAttack(val attackId: Long) : LaunchRequest
    data object Stats : LaunchRequest

    companion object {
        fun from(intent: Intent?): LaunchRequest? = when {
            intent == null -> null
            intent.hasExtra(MainActivity.EXTRA_DAY) ->
                Day(intent.getLongExtra(MainActivity.EXTRA_DAY, 0L))
            intent.hasExtra(MainActivity.EXTRA_ATTACK) ->
                EditAttack(intent.getLongExtra(MainActivity.EXTRA_ATTACK, 0L))
            intent.getBooleanExtra(MainActivity.EXTRA_QUESTIONNAIRE, false) -> Questionnaire
            intent.getBooleanExtra(MainActivity.EXTRA_STATS, false) -> Stats
            else -> null
        }
    }
}

private data class Appearance(val large: Boolean = false, val theme: ThemeMode = ThemeMode.SYSTEM, val animations: Boolean = true)

class MainActivity : ComponentActivity() {
    private val pendingLaunch = mutableStateOf<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingLaunch.value = LaunchRequest.from(intent)
            lifecycleScope.launch { runCatching { Updater.check() } }
            lifecycleScope.launch { runCatching { CrashReporter.prunePending(this@MainActivity) } }
        }
        val look = repository.settings.flow.map { Appearance(it.largeUi, it.themeMode, it.animationsEnabled) }.distinctUntilChanged()
        setContent {
            val (large, themeMode, animations) = look.collectAsState(initial = Appearance()).value
            DiaryTheme(large = large, themeMode = themeMode, animationsEnabled = animations) {
                DiaryNavHost(
                    launch = pendingLaunch.value,
                    onLaunchHandled = { pendingLaunch.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLaunch.value = LaunchRequest.from(intent)
    }

    companion object {
        const val EXTRA_DAY = "com.headachediary.opensource.extra.DAY"
        const val EXTRA_QUESTIONNAIRE = "com.headachediary.opensource.extra.QUESTIONNAIRE"
        const val EXTRA_ATTACK = "com.headachediary.opensource.extra.ATTACK"
        const val EXTRA_STATS = "com.headachediary.opensource.extra.STATS"

        fun statsIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("headachediary://stats"))
                .putExtra(EXTRA_STATS, true)

        fun homeIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("headachediary://home"))

        fun dayIntent(context: Context, day: Long): Intent =
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("headachediary://day/$day"))
                .putExtra(EXTRA_DAY, day)

        fun attackIntent(context: Context, attackId: Long): Intent =
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("headachediary://attack/$attackId"))
                .putExtra(EXTRA_ATTACK, attackId)

        fun questionnaireIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("headachediary://questionnaire"))
                .putExtra(EXTRA_QUESTIONNAIRE, true)
    }
}
