package com.headachediary.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.headachediary.data.Period
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val chipDate = DateTimeFormatter.ofPattern("dd.MM.yy")

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Выбор периода: готовые варианты или свои даты «с … по …». */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PeriodPicker(
    period: Period,
    custom: Pair<LocalDate, LocalDate>?,
    onChange: (Period, Pair<LocalDate, LocalDate>?) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Period.entries.forEach { p ->
            FilterChip(
                selected = period == p,
                onClick = { if (p == Period.CUSTOM) showPicker = true else onChange(p, custom) },
                label = {
                    Text(
                        if (p == Period.CUSTOM && custom != null) {
                            "${chipDate.format(custom.first)} – ${chipDate.format(custom.second)}"
                        } else {
                            p.title
                        }
                    )
                },
            )
        }
    }

    if (showPicker) {
        val todayMillis = LocalDate.now().utcMillis()
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = custom?.first?.utcMillis(),
            initialSelectedEndDateMillis = custom?.second?.utcMillis(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val start = state.selectedStartDateMillis
                        if (start != null) {
                            val end = state.selectedEndDateMillis ?: start
                            onChange(Period.CUSTOM, start.utcDate() to end.utcDate())
                        }
                        showPicker = false
                    },
                ) { Text("Готово") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Отмена") } },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}
