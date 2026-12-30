package com.headachediary.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.headachediary.LaunchRequest
import com.headachediary.data.Attack
import com.headachediary.data.TestType
import com.headachediary.repository
import com.headachediary.ui.screens.AboutScreen
import com.headachediary.ui.screens.CoursesScreen
import com.headachediary.ui.screens.DayScreen
import com.headachediary.ui.screens.ExportScreen
import com.headachediary.ui.screens.HomeScreen
import com.headachediary.ui.screens.RecordScreen
import com.headachediary.ui.components.FloatingNavBar
import com.headachediary.ui.components.NavItem
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.Add
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.headachediary.ui.theme.LocalAnimationsEnabled
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import com.headachediary.ui.screens.QuestionnaireScreen
import com.headachediary.ui.screens.SettingsScreen
import com.headachediary.ui.screens.StatsScreen
import com.headachediary.ui.screens.TestRunScreen
import com.headachediary.ui.screens.TestsScreen
import com.headachediary.ui.screens.WidgetsScreen
import kotlinx.coroutines.launch
import java.time.LocalDate

object Routes {
    const val HOME = "home"
    const val RECORD = "record"
    const val SETTINGS = "settings"
    const val STATS = "stats"
    const val EXPORT = "export/{page}"
    fun export(page: Int) = "export/$page"
    const val ABOUT = "about"
    const val TESTS = "tests"
    const val TEST_RUN = "test/{type}"
    const val COURSES = "courses"
    const val WIDGETS = "widgets"
    const val DAY = "day/{day}"
    const val QUESTIONNAIRE = "questionnaire?day={day}&attackId={attackId}"

    fun day(day: Long) = "day/$day"
    fun testRun(type: TestType) = "test/${type.name}"
    fun questionnaire(day: Long = NO_ID, attackId: Long = NO_ID) =
        "questionnaire?day=$day&attackId=$attackId"

    const val NO_ID = -1L
}

/** true — экран показан во вкладке нижней навигации (без кнопки «назад»). */
val LocalInTab = staticCompositionLocalOf { false }


@Composable
fun DiaryNavHost(launch: LaunchRequest?, onLaunchHandled: () -> Unit) {
    val animations = LocalAnimationsEnabled.current
    val navController = rememberNavController()
    val repo = LocalContext.current.repository
    val scope = rememberCoroutineScope()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val tabs = listOf(
        NavItem(Routes.HOME, "Главная", Icons.Default.Home),
        NavItem(Routes.RECORD, "Запись", Icons.Default.Add),
        NavItem(Routes.STATS, "Аналитика", DiaryIcons.BarChart),
        NavItem(Routes.SETTINGS, "Настройки", Icons.Default.Settings),
    )
    val typingEntry = currentRoute == Routes.RECORD && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showBar = !typingEntry && tabs.any { it.route == currentRoute }
    var editOrNew by remember { mutableStateOf<Attack?>(null) }

    fun openTab(route: String) {
        if (navController.currentDestination?.route == route) return
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateFromHome(route: String) {
        navController.navigate(route) { popUpTo(Routes.HOME) }
    }

    // С вкладки «Запись» — обычный переход, чтобы «назад» возвращал на неё.
    fun openQuestionnaire(route: String) {
        if (navController.currentDestination?.route == Routes.RECORD) navController.navigate(route) else navigateFromHome(route)
    }

    // День из виджета или статистики: заполнен — записи дня, пуст — опросник на этот день.
    fun openDay(day: Long, fromHome: Boolean) {
        scope.launch {
            val route = if (repo.hasEntries(day)) Routes.day(day) else Routes.questionnaire(day = day)
            if (fromHome) navigateFromHome(route) else navController.navigate(route)
        }
    }

    // «БОЛИТ ГОЛОВА»: если недавно уже была запись — спросить, изменить её или записать новый приступ.
    fun openPain() {
        scope.launch {
            val recent = repo.recentAttack()
            if (recent != null) {
                editOrNew = recent
            } else {
                openQuestionnaire(Routes.questionnaire(day = LocalDate.now().toEpochDay()))
            }
        }
    }

    LaunchedEffect(launch) {
        when (launch) {
            is LaunchRequest.Day -> openDay(launch.day, fromHome = true)
            LaunchRequest.Questionnaire -> openPain()
            is LaunchRequest.EditAttack -> navigateFromHome(Routes.questionnaire(attackId = launch.attackId))
            LaunchRequest.Stats -> openTab(Routes.STATS)
            null -> return@LaunchedEffect
        }
        onLaunchHandled()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color.Transparent,
        bottomBar = {
            if (showBar) {
                FloatingNavBar(tabs, currentRoute) { openTab(it) }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
            enterTransition = { if (animations) fadeIn(tween(220)) else EnterTransition.None },
            exitTransition = { if (animations) fadeOut(tween(160)) else ExitTransition.None },
            popEnterTransition = { if (animations) fadeIn(tween(220)) else EnterTransition.None },
            popExitTransition = { if (animations) fadeOut(tween(160)) else ExitTransition.None },
        ) {
            composable(Routes.HOME) {
                CompositionLocalProvider(LocalInTab provides true) {
                    HomeScreen(
                        onOpenDay = { day -> openDay(day, fromHome = false) },
                        onAnalytics = { openTab(Routes.STATS) },
                        onPain = { openPain() },
                        onRecord = { openTab(Routes.RECORD) },
                        onAbout = { navController.navigate(Routes.ABOUT) },
                    )
                }
            }
            composable(Routes.RECORD) {
                CompositionLocalProvider(LocalInTab provides true) {
                    RecordScreen(
                        onEditAttack = { id -> navController.navigate(Routes.questionnaire(attackId = id)) },
                    )
                }
            }
            composable(Routes.STATS) {
                CompositionLocalProvider(LocalInTab provides true) {
                    StatsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDay = { day -> openDay(day, fromHome = false) },
                    )
                }
            }
            composable(Routes.SETTINGS) {
                CompositionLocalProvider(LocalInTab provides true) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onAbout = { navController.navigate(Routes.ABOUT) },
                        onWidgets = { navController.navigate(Routes.WIDGETS) },
                        onExport = { page -> navController.navigate(Routes.export(page)) },
                        onTests = { navController.navigate(Routes.TESTS) },
                        onCourses = { navController.navigate(Routes.COURSES) },
                    )
                }
            }
            composable(
                Routes.DAY,
                arguments = listOf(navArgument("day") { type = NavType.LongType }),
            ) { entry ->
                val day = entry.arguments?.getLong("day") ?: 0L
                DayScreen(
                    day = day,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.questionnaire(attackId = id)) },
                    onAdd = { navController.navigate(Routes.questionnaire(day = day)) },
                )
            }
            composable(
                Routes.QUESTIONNAIRE,
                arguments = listOf(
                    navArgument("day") {
                        type = NavType.LongType
                        defaultValue = Routes.NO_ID
                    },
                    navArgument("attackId") {
                        type = NavType.LongType
                        defaultValue = Routes.NO_ID
                    },
                ),
            ) { entry ->
                QuestionnaireScreen(
                    dayArg = entry.arguments?.getLong("day") ?: Routes.NO_ID,
                    attackIdArg = entry.arguments?.getLong("attackId") ?: Routes.NO_ID,
                    onClose = { navController.popBackStack() },
                )
            }
            composable(Routes.EXPORT, arguments = listOf(navArgument("page") { type = NavType.IntType })) { entry ->
                ExportScreen(onBack = { navController.popBackStack() }, initialPage = entry.arguments?.getInt("page") ?: 0)
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.WIDGETS) {
                WidgetsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.TESTS) {
                TestsScreen(
                    onBack = { navController.popBackStack() },
                    onStart = { type -> navController.navigate(Routes.testRun(type)) },
                )
            }
            composable(
                Routes.TEST_RUN,
                arguments = listOf(navArgument("type") { type = NavType.StringType }),
            ) { entry ->
                val type = TestType.entries.firstOrNull { it.name == entry.arguments?.getString("type") }
                    ?: TestType.MIDAS
                TestRunScreen(type = type, onDone = { navController.popBackStack() })
            }
            composable(Routes.COURSES) {
                CoursesScreen(onBack = { navController.popBackStack() })
            }
        }
    }

    editOrNew?.let { recent ->
        AlertDialog(
            onDismissRequest = { editOrNew = null },
            title = { Text("Уже есть запись в ${formatTime(recent.timeMillis)}") },
            text = { Text("Это тот же приступ или началась новая боль?") },
            confirmButton = {
                TextButton(onClick = {
                    editOrNew = null
                    openQuestionnaire(Routes.questionnaire(day = LocalDate.now().toEpochDay()))
                }) { Text("Новый приступ") }
            },
            dismissButton = {
                TextButton(onClick = {
                    editOrNew = null
                    openQuestionnaire(Routes.questionnaire(attackId = recent.id))
                }) { Text("Изменить запись") }
            },
        )
    }
}
