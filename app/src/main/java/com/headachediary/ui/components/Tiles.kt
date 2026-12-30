package com.headachediary.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.headachediary.data.AppSettings
import com.headachediary.data.MedLoad
import com.headachediary.data.medLoad
import com.headachediary.repository
import com.headachediary.ui.DiaryColors
import com.headachediary.ui.ruPlural
import com.headachediary.ui.theme.LocalAtmosphere
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import java.time.LocalDate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Плашка-карточка в «стеклянном» стиле: полупрозрачная поверхность с тонкой светлой рамкой,
 * сквозь которую чуть видно свечение фона. Основной строительный блок экранов.
 */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    color: Color = LocalAtmosphere.current.glass,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .border(1.dp, LocalAtmosphere.current.glassBorder, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null || trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (title != null) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                trailing?.invoke()
            }
        }
        content()
    }
}

/**
 * Плашка с числом: «Эта неделя — 3 дня с болью». Слева — цветная полоска-акцент.
 * [compare] — короткое сравнение с прошлым периодом.
 */
@Composable
fun NumberTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    compare: Comparison? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
) {
    Panel(modifier = modifier, onClick = onClick, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                unit,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
                maxLines = 2,
            )
        }
        if (sub != null) {
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (compare != null) {
            val (arrow, color) = when {
                compare.now < compare.before -> "↓" to DiaryColors.Good
                compare.now > compare.before -> "↑" to DiaryColors.Alert
                else -> "=" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(arrow, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(4.dp))
                Text(
                    "${compare.label}: ${compare.before}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Сравнение с прошлым периодом: стрелка ↓ (зелёная) — стало меньше, ↑ (оранжевая) — больше. */
data class Comparison(val now: Int, val before: Int, val label: String)

/**
 * Живой счётчик обезболивающих за этот месяц; сам читает дневник и настройки.
 * Из настроек следит только за порогом: остальные записи в хранилище настроек
 * (например, время отмены «ГБ» при каждом нажатии) не перерисовывают кружок.
 */
@Composable
fun rememberMedLoad(): MedLoad? {
    val repo = LocalContext.current.repository
    val today = LocalDate.now()
    val from = today.withDayOfMonth(1).minusDays(31).toEpochDay()
    val attacks by remember(from) { repo.observeRange(from, today.toEpochDay()) }.collectAsState(initial = null)
    val overuseDays by remember(repo) {
        repo.settings.flow.map { it.overuseDays }.distinctUntilChanged()
    }.collectAsState(initial = AppSettings().overuseDays)
    return remember(attacks, overuseDays) {
        attacks?.let { medLoad(it, overuseDays, today) }
    }
}

/**
 * Кружок «таблетки в этом месяце» для верхней панели: число дней с обезболивающим и порог.
 * Фон плавно краснеет по мере приближения к порогу. Нажатие — подробности.
 */
@Composable
fun MedicationBadge(modifier: Modifier = Modifier, size: Dp = 48.dp) {
    var details by remember { mutableStateOf(false) }
    val load = rememberMedLoad() ?: return
    val bg = DiaryColors.forLoad(load.fraction)
    val fg = DiaryColors.contentOn(bg)
    Box(
        modifier
            .shadow(10.dp, CircleShape, ambientColor = bg, spotColor = bg)
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable { details = true }
            .semantics {
                contentDescription = "Обезболивающее в этом месяце: ${load.days} из ${load.limit} дней"
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${load.days}", color = fg, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 17.sp)
            Text("из ${load.limit}", color = fg.copy(alpha = 0.85f), fontSize = 9.sp, lineHeight = 10.sp)
        }
    }
    if (details) MedLoadDialog(load) { details = false }
}

@Composable
fun MedLoadDialog(load: MedLoad, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { MedLoadRing(load, diameter = 96.dp) },
        title = { Text("Обезболивающие в этом месяце", textAlign = TextAlign.Center) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(medLoadSummary(load), fontWeight = FontWeight.SemiBold)
                Text("Приёмов лекарств в этом месяце: ${load.month.intakes}")
                Text("За последние 30 дней: ${load.last30.medDays} ${ruPlural(load.last30.medDays, "день", "дня", "дней")} с обезболивающим")
                Text(
                    "Порог считается в днях: при частом приёме обезболивающих (абузус) головная боль может " +
                        "учащаться. Порог (10 или 15 дней) меняется в Настройках. Кружок зеленеет, когда приёмов мало, " +
                        "и краснеет по мере приближения к порогу.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Понятно") } },
    )
}

fun medLoadSummary(load: MedLoad): String = when {
    load.exceeded -> "${load.days} ${ruPlural(load.days, "день", "дня", "дней")} с таблетками — порог ${load.limit} дней достигнут"
    else -> "${load.days} ${ruPlural(load.days, "день", "дня", "дней")} с таблетками из ${load.limit}. " +
        "До порога: ${load.left} ${ruPlural(load.left, "день", "дня", "дней")}"
}

/** Кольцо заполнения «дни с таблетками / порог». */
@Composable
fun MedLoadRing(load: MedLoad, diameter: Dp = 140.dp, stroke: Dp = 12.dp) {
    val color = DiaryColors.forLoad(load.fraction)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = Stroke(w))
            drawArc(
                color, -90f, 360f * load.fraction.coerceIn(0f, 1f), false, topLeft, arcSize,
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${load.days}",
                style = if (diameter >= 120.dp) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "из ${load.limit} дн.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Горизонтальная полоска с подписью слева и числом справа — для строк «по неделям/месяцам». */
@Composable
fun LabeledBar(
    label: String,
    value: Int,
    max: Int,
    valueText: String,
    color: Color,
    modifier: Modifier = Modifier,
    labelWidth: Dp = 84.dp,
    highlight: Boolean = false,
    marker: Float? = null,
    note: String? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.width(labelWidth),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .weight(1f)
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            val f = if (max > 0) value.toFloat() / max else 0f
            if (f > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(f.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(color)
                )
            }
            if (marker != null && marker in 0f..1f) {
                // Тонкая вертикальная черта — порог.
                Row(Modifier.fillMaxSize()) {
                    if (marker > 0f) Spacer(Modifier.weight(marker))
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    )
                    if (marker < 1f) Spacer(Modifier.weight(1f - marker))
                }
            }
        }
        Text(
            valueText,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
        if (note != null) {
            Text(note, modifier = Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall)
        }
    }
}
