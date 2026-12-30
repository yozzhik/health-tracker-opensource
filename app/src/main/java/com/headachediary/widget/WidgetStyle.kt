package com.headachediary.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlin.math.roundToInt

internal val Forest = ColorProvider(Color(0xFF12664F))
internal val Pine = ColorProvider(Color(0xFF0F3534))
internal val Foam = ColorProvider(Color(0xFFB4F0D8))
internal val Snow = ColorProvider(Color(0xFFF9FCFB))
internal val Coal = ColorProvider(Color(0xFF162824))

// Android 12+ меняет цвета уже размещённых RemoteViews даже при выгруженном приложении.
internal object Surface {
    val paper = DayNight(day = Color(0xFFFAFCF9), night = Color(0xFF192924))
    val ink = DayNight(day = Color(0xFF162824), night = Color(0xFFF9FCFB))
    val muted = DayNight(day = Color(0xFF526660), night = Color(0xFFB5C9C1))
    val accent = DayNight(day = Color(0xFF12664F), night = Color(0xFFB4F0D8))
    val soft = DayNight(day = Color(0xFFE0F3EA), night = Color(0xFF23493E))
    val today = DayNight(day = Color(0xFFD4F7E5), night = Color(0xFF1F473B))
    val medicine = DayNight(day = Color(0xFFF0EEFF), night = Color(0xFF282638))
}

internal data class WidgetSpace(val w: Float, val h: Float, val scale: Float) {
    val width = w / scale
    val height = h / scale
    val inset = when {
        w >= 250 -> 16
        w >= 166 -> 14
        w >= 115 -> 11
        else -> 5
    }
}

@Composable
internal fun space(): WidgetSpace = WidgetSpace(
    LocalSize.current.width.value, LocalSize.current.height.value,
    LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)
)

internal fun GlanceModifier.interactive(preview: Boolean, action: Action, label: String? = null): GlanceModifier {
    if (preview) return this
    val target = if (label == null) this else semantics { contentDescription = label }
    return target.clickable(action)
}

internal fun tile(color: ColorProvider) = GlanceModifier.fillMaxSize().background(color).cornerRadius(24.dp)

@Composable
internal fun Label(
    value: String, size: Int, ink: ColorProvider, bold: Boolean = false,
    modifier: GlanceModifier = GlanceModifier, lines: Int = 1, center: Boolean = false,
) {
    Text(value, modifier, style = TextStyle(
        color = ink, fontSize = size.sp,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
    ), maxLines = lines)
}

@Composable
internal fun Gap(dp: Int) = Spacer(GlanceModifier.size(dp.dp))

internal enum class Glyph { ADD, CHECK, PILL, CLOCK, CALENDAR, BOLT, BACK, NEXT, MILD, MEDIUM, STRONG }

/** Только пиктограммы и графика. Текст и кнопки остаются нативными элементами RemoteViews. */
internal fun artwork(width: Int, height: Int, draw: Canvas.() -> Unit): Bitmap {
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(image).apply(draw)
    return image
}

@Composable
internal fun GlyphIcon(icon: Glyph, color: ColorProvider, size: Int) {
    val image = remember(icon) {
        artwork(96, 96) {
            scale(4f, 4f)
            val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = android.graphics.Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2.1f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            fun line(vararg coords: Int) {
                for (i in 0 until coords.size - 2 step 2) {
                    drawLine(coords[i].toFloat(), coords[i+1].toFloat(), coords[i+2].toFloat(), coords[i+3].toFloat(), brush)
                }
            }
            when (icon) {
                Glyph.ADD -> { line(5,12,19,12); line(12,5,12,19) }
                Glyph.CHECK -> line(4,12,10,18,20,6)
                Glyph.NEXT -> line(9,5,16,12,9,19)
                Glyph.BACK -> { line(9,4,3,10,9,16); line(3,10,14,10); drawArc(RectF(8f,10f,20f,21f),-90f,150f,false,brush) }
                Glyph.CLOCK -> { drawCircle(12f,12f,9f,brush); line(12,6,12,12,16,14) }
                Glyph.PILL -> {
                    rotate(-45f,12f,12f)
                    drawRoundRect(2f,7f,22f,17f,5f,5f,brush)
                    line(12,7,12,17)
                }
                Glyph.CALENDAR -> {
                    drawRoundRect(3f,5f,21f,21f,4f,4f,brush)
                    line(8,3,8,7); line(16,3,16,7); line(4,10,20,10); line(8,15,10,15)
                }
                Glyph.BOLT -> {
                    brush.style = Paint.Style.FILL
                    drawPath(android.graphics.Path().apply {
                        moveTo(13f,1f); lineTo(3f,14f); lineTo(10f,14f); lineTo(9f,23f)
                        lineTo(21f,9f); lineTo(14f,9f); lineTo(15f,1f); close()
                    }, brush)
                }
                Glyph.MILD, Glyph.MEDIUM, Glyph.STRONG -> {
                    brush.strokeWidth = 4f
                    val level = when (icon) { Glyph.MILD -> 0; Glyph.MEDIUM -> 1; else -> 2 }
                    for (i in 0..2) {
                        brush.alpha = if (i <= level) 255 else 54
                        line(5 + 7*i,18,5 + 7*i,14 - 5*i)
                    }
                }
            }
        }
    }
    Image(ImageProvider(image), contentDescription = null, modifier = GlanceModifier.size(size.dp), colorFilter = ColorFilter.tint(color))
}

@Composable
internal fun RoundIcon(icon: Glyph, size: Int, fill: ColorProvider, ink: ColorProvider) {
    Box(GlanceModifier.size(size.dp).background(fill).cornerRadius((size / 2).dp), contentAlignment = Alignment.Center) {
        GlyphIcon(icon, ink, (size * .57f).roundToInt())
    }
}

@Composable
internal fun Dial(
    diameter: Int, value: Float?, accent: Color, track: Color,
    content: @Composable () -> Unit,
) {
    val bitmap = remember(value, accent, track) {
        artwork(240, 240) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 20f
                strokeCap = Paint.Cap.ROUND
                style = Paint.Style.STROKE
                color = track.toArgb()
            }
            val bounds = RectF(11f,11f,229f,229f)
            drawArc(bounds,-90f,360f,false,p)
            if (value != null && value > 0) {
                p.color = accent.toArgb()
                drawArc(bounds,-90f,value.coerceAtMost(1f) * 360f,false,p)
            }
        }
    }
    Box(GlanceModifier.size(diameter.dp), contentAlignment = Alignment.Center) {
        Image(ImageProvider(bitmap), contentDescription = null, modifier = GlanceModifier.fillMaxSize())
        content()
    }
}
