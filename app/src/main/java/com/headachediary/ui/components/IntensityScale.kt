package com.headachediary.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.headachediary.ui.DiaryColors

/**
 * Сила боли — кружки от слабого к сильному. 10-балльная шкала — в два ряда по 5,
 * чтобы кружки оставались крупными (не меньше 48 dp).
 */
@Composable
fun IntensityScale(
    scaleMax: Int,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showLabels: Boolean = true,
) {
    val rows = (1..scaleMax).chunked(5)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val diameter = minOf(if (compact) 44.dp else 52.dp, (maxWidth - 16.dp) / 5)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 12.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEach { i ->
                        val fraction = i.toFloat() / scaleMax
                        val color = DiaryColors.forSeverity(fraction)
                        val filled = selected != null && i <= selected
                        Box(
                            modifier = Modifier
                                .size(diameter)
                                .clip(CircleShape)
                                .background(if (filled) color else Color.Transparent)
                                .border(2.dp, if (i == selected) MaterialTheme.colorScheme.onSurface else color, CircleShape)
                                .clickable { onSelect(i) }
                                .semantics {
                                    contentDescription = "Сила $i из $scaleMax, ${DiaryColors.levelName(fraction).lowercase()}"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "$i",
                                color = if (filled) DiaryColors.contentOn(color) else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
            if (showLabels) Row(Modifier.fillMaxWidth()) {
                Text(
                    "Слабая",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    selected?.let { DiaryColors.levelName(it.toFloat() / scaleMax) } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Сильная",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}
