package com.headachediary.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.headachediary.data.Attack
import com.headachediary.data.severity

/**
 * Цвета дневника. Общие для приложения и виджетов.
 * Зелёный — цвет интерфейса; сила боли — от жёлтого к красному, чтобы не путаться с зелёным акцентом.
 */
object DiaryColors {
    val Mild = Color(0xFFF2D06B)
    val Moderate = Color(0xFFF39A55)
    val Severe = Color(0xFFEE5D5D)
    /** Запись без оценки силы (быстрая запись): тоже красная, но темнее — винный оттенок. */
    val Unrated = Color(0xFFB04A62)

    // Пустые клетки виджета-календаря.
    val Empty = Color(0xFFE2EBE5)
    val EmptyDark = Color(0xFF1F3329)
    val TodayLight = Color(0xFFCBEFD9)
    val TodayDark = Color(0xFF15432F)
    val WidgetLight = Color.White
    val WidgetDark = Color(0xFF0F1C16)

    /** Кнопка «БОЛИТ ГОЛОВА»: насыщенный зелёный — предлагает заполнить; приглушённый — заполнено. */
    val ButtonPending = Color(0xFF1E7F55)
    val ButtonDone = Color(0xFF243A30)
    val QuickButton = Color(0xFF173126)

    // Шкала «хорошо → плохо» для счётчиков (таблетки, дни с болью в месяц).
    val Good = Color(0xFF4FC98A)
    val Warn = Color(0xFFEFC64F)
    val Alert = Color(0xFFF38D48)
    val Bad = Color(0xFFE9524F)

    fun forSeverity(fraction: Float): Color = when {
        fraction <= 0.4f -> Mild
        fraction <= 0.7f -> Moderate
        else -> Severe
    }

    fun levelName(fraction: Float): String = when {
        fraction <= 0.4f -> "Слабая"
        fraction <= 0.7f -> "Умеренная"
        else -> "Сильная"
    }

    /** Цвет дня: по самому сильному приступу; винный — записи без оценки. */
    fun forDay(attacks: List<Attack>): Color {
        if (attacks.isEmpty()) return Empty
        val max = attacks.mapNotNull { it.severity }.maxOrNull() ?: return Unrated
        return forSeverity(max)
    }

    /**
     * Плавный цвет от зелёного к красному: 0 — далеко от порога, 1 и больше — порог достигнут.
     * Используется для кружка с таблетками: чем ближе к лимиту, тем краснее.
     */
    fun forLoad(fraction: Float): Color {
        val f = fraction.coerceIn(0f, 1f)
        return when {
            f < 0.5f -> lerp(Good, Warn, f / 0.5f)
            f < 0.8f -> lerp(Warn, Alert, (f - 0.5f) / 0.3f)
            else -> lerp(Alert, Bad, (f - 0.8f) / 0.2f)
        }
    }

    /**
     * Цвет месяца по числу дней с головной болью:
     * до 3 — зелёный, 4–7 — жёлтый, 8–14 — оранжевый (частые), 15+ — красный (хроническая частота).
     */
    fun forPainDays(days: Int): Color = when {
        days <= 3 -> Good
        days <= 7 -> Warn
        days <= 14 -> Alert
        else -> Bad
    }

    fun contentOn(background: Color): Color =
        if (background.luminance() > 0.4f) Color(0xFF16201B) else Color.White

    val legend = listOf(
        Mild to "Слабая",
        Moderate to "Умеренная",
        Severe to "Сильная",
        Unrated to "Без оценки",
    )
}
