package com.headachediary.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.headachediary.R
import com.headachediary.data.ThemeMode

/*
 * Дизайн-система «Лес».
 * — Типографика: Unbounded (широкий геометрический гротеск) для цифр и заголовков,
 *   Manrope — для текста. Оба шрифта с кириллицей, лежат в res/font (лицензия OFL).
 * — Цвет: глубокий хвойно-зелёный фон, мятный акцент, тёплый янтарь — второй акцент.
 *   Боль — отдельная тёплая шкала (жёлтый → коралловый), не спорит с зелёным.
 * — Глубина: фон не плоский — мягкие световые пятна (см. [Backdrop]), карточки «стеклянные».
 */

val Display = FontFamily(
    Font(R.font.unbounded_medium, FontWeight.Medium),
    Font(R.font.unbounded_semibold, FontWeight.SemiBold),
    Font(R.font.unbounded_bold, FontWeight.Bold),
)

val Body = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

private fun display(size: Int, weight: FontWeight, line: Int, spacing: Float = -0.5f) =
    TextStyle(fontFamily = Display, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private fun body(size: Int, weight: FontWeight, line: Int, spacing: Float = 0f) =
    TextStyle(fontFamily = Body, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private val AppTypography = Typography(
    displayLarge = display(52, FontWeight.Bold, 56, -1.5f),
    displayMedium = display(42, FontWeight.Bold, 46, -1f),
    displaySmall = display(32, FontWeight.SemiBold, 36, -0.8f),
    headlineLarge = display(28, FontWeight.SemiBold, 34),
    headlineMedium = display(23, FontWeight.SemiBold, 30),
    headlineSmall = display(19, FontWeight.Medium, 26, -0.2f),
    titleLarge = display(18, FontWeight.Medium, 24, -0.2f),
    titleMedium = body(16, FontWeight.Bold, 22),
    titleSmall = body(14, FontWeight.Bold, 20),
    bodyLarge = body(16, FontWeight.Medium, 24),
    bodyMedium = body(14, FontWeight.Medium, 20),
    bodySmall = body(12, FontWeight.Medium, 16),
    labelLarge = body(14, FontWeight.Bold, 20, 0.1f),
    labelMedium = body(12, FontWeight.SemiBold, 16, 0.2f),
    labelSmall = body(11, FontWeight.SemiBold, 14, 0.3f),
)

/** Цвета, которых нет в Material-схеме: градиент героя, фон, стекло. */
data class Atmosphere(
    val dark: Boolean,
    val base: Color,
    val glowA: Color,
    val glowB: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val glass: Color,
    val glassBorder: Color,
    /** Пустая клетка на тёмном градиенте героя. */
    val onHeroEmpty: Color,
)

private val DarkAtmosphere = Atmosphere(
    dark = true,
    base = Color(0xFF07100C),
    glowA = Color(0x406EE7A8),
    glowB = Color(0x24F5C46B),
    heroStart = Color(0xFF1E7F55),
    heroEnd = Color(0xFF0A3A27),
    glass = Color(0xD9122019),
    glassBorder = Color(0x1AFFFFFF),
    onHeroEmpty = Color(0x26FFFFFF),
)

private val LightAtmosphere = Atmosphere(
    dark = false,
    base = Color(0xFFEDF3EF),
    glowA = Color(0x669BE3BE),
    glowB = Color(0x3DF7CF85),
    heroStart = Color(0xFF1F8A5B),
    heroEnd = Color(0xFF0D4A32),
    glass = Color(0xE6FFFFFF),
    glassBorder = Color(0x14113322),
    onHeroEmpty = Color(0x33FFFFFF),
)

val LocalAtmosphere = staticCompositionLocalOf { DarkAtmosphere }
val LocalAnimationsEnabled = staticCompositionLocalOf { true }
val LocalCompactDesign = staticCompositionLocalOf { false }

// Фон и поверхности прозрачные: под всем приложением рисуется [Backdrop] со свечением.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF6EE7A8),
    onPrimary = Color(0xFF00381F),
    primaryContainer = Color(0xFF15432F),
    onPrimaryContainer = Color(0xFFBDF5D6),
    secondary = Color(0xFF9ED8BA),
    onSecondary = Color(0xFF06291A),
    secondaryContainer = Color(0xFF1E3A2D),
    onSecondaryContainer = Color(0xFFD3EEDF),
    tertiary = Color(0xFFF5C46B),
    onTertiary = Color(0xFF3D2A00),
    tertiaryContainer = Color(0xFF3A2F15),
    onTertiaryContainer = Color(0xFFFCE4B2),
    error = Color(0xFFFF8A80),
    background = Color.Transparent,
    onBackground = Color(0xFFE6F0EA),
    surface = Color.Transparent,
    onSurface = Color(0xFFE6F0EA),
    surfaceVariant = Color(0xFF1C2E25),
    onSurfaceVariant = Color(0xFF9DB3A7),
    surfaceContainerLowest = Color(0xFF07100C),
    surfaceContainerLow = Color(0xFF0E1A14),
    surfaceContainer = Color(0xFF122019),
    surfaceContainerHigh = Color(0xFF16261E),
    surfaceContainerHighest = Color(0xFF1C2E25),
    inverseSurface = Color(0xFFE6F0EA),
    inverseOnSurface = Color(0xFF0E1A14),
    outline = Color(0xFF5E7368),
    outlineVariant = Color(0xFF22352B),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF136B45),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEFD9),
    onPrimaryContainer = Color(0xFF00311B),
    secondary = Color(0xFF4A6B59),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEBE2),
    onSecondaryContainer = Color(0xFF0B2016),
    tertiary = Color(0xFF9A6200),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4B5),
    onTertiaryContainer = Color(0xFF2C1A00),
    background = Color.Transparent,
    onBackground = Color(0xFF13201A),
    surface = Color.Transparent,
    onSurface = Color(0xFF13201A),
    surfaceVariant = Color(0xFFE0EAE3),
    onSurfaceVariant = Color(0xFF4A5C52),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7FAF8),
    surfaceContainer = Color(0xFFF2F7F3),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE6EEE8),
    inverseSurface = Color(0xFF13201A),
    inverseOnSurface = Color(0xFFEDF3EF),
    outline = Color(0xFF7A8B81),
    outlineVariant = Color(0xFFD3DED7),
)

private val RoundedShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun DiaryTheme(
    large: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    animationsEnabled: Boolean = true,
    compactDesign: Boolean = false,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    // Крупный режим: всё (кнопки, кружки, текст) чуть больше.
    val scaled = if (large) {
        Density(density = density.density * 1.15f, fontScale = density.fontScale * 1.15f)
    } else {
        density
    }
    val dark = isDarkTheme(themeMode)
    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalAtmosphere provides if (dark) DarkAtmosphere else LightAtmosphere,
        LocalAnimationsEnabled provides animationsEnabled,
        LocalCompactDesign provides compactDesign,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            shapes = RoundedShapes,
            typography = AppTypography,
        ) {
            Backdrop(content)
        }
    }
}

/** Атмосферный фон: основной цвет + два мягких световых пятна (мята сверху, янтарь снизу). */
@Composable
fun Backdrop(content: @Composable () -> Unit) {
    val a = LocalAtmosphere.current
    Box(
        Modifier
            .fillMaxSize()
            .background(a.base)
            .drawWithCache {
                val topGlow = Brush.radialGradient(
                    colors = listOf(a.glowA, Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.02f),
                    radius = (size.width * 1.05f).coerceAtLeast(1f),
                )
                val bottomGlow = Brush.radialGradient(
                    colors = listOf(a.glowB, Color.Transparent),
                    center = Offset(size.width, size.height * 0.92f),
                    radius = (size.width * 0.9f).coerceAtLeast(1f),
                )
                onDrawBehind {
                    drawRect(topGlow)
                    drawRect(bottomGlow)
                }
            }
    ) { content() }
}
