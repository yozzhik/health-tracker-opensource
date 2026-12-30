package com.headachediary.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.headachediary.data.ChartBar
import com.headachediary.data.CountItem
import com.headachediary.ui.DiaryColors

/**
 * Вертикальные столбики. Нажатие выбирает столбик; подпись выбранного
 * показывается над графиком (вместо всплывающей подсказки).
 */
@Composable
fun BarChart(
    bars: List<ChartBar>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    colorBySeverity: Boolean = false,
) {
    val base = MaterialTheme.colorScheme.primary
    val gap = if (bars.size > 20) 1.dp else 2.dp
    Column(modifier.fillMaxWidth()) {
        Text(
            selected?.let { bars.getOrNull(it)?.description } ?: "Нажмите на столбик, чтобы увидеть значение",
            style = MaterialTheme.typography.bodySmall,
            color = if (selected != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEachIndexed { index, bar ->
                val color = when {
                    !colorBySeverity -> base
                    bar.severity != null -> DiaryColors.forSeverity(bar.severity)
                    else -> DiaryColors.Unrated
                }
                val dimmed = selected != null && selected != index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(if (selected == index) null else index) }
                        .semantics { contentDescription = bar.description },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (bar.value > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(bar.value.coerceIn(0.04f, 1f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (dimmed) color.copy(alpha = 0.35f) else color)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        AxisLabels(bars.map { it.shortLabel })
    }
}

/** Подписи оси: для длинных рядов — только часть, чтобы не наезжали. */
@Composable
private fun AxisLabels(labels: List<String>) {
    val step = when {
        labels.size <= 13 -> 1
        else -> (labels.size + 5) / 6
    }
    Row(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, label ->
            Text(
                if (i % step == 0) label else "",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

/** Горизонтальные полосы «название — количество». */
@Composable
fun HorizontalBars(
    items: List<CountItem>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    limit: Int = 8,
) {
    if (items.isEmpty()) {
        Text(
            "Пока нет данных",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val max = items.maxOf { it.count }.coerceAtLeast(1)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.take(limit).forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("${item.count}", style = MaterialTheme.typography.labelLarge)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(item.count.toFloat() / max)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(color)
                    )
                }
                item.note?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
